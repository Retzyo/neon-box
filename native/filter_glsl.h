#pragma once
static const char* FILTER_GLSL = R"GLSL(
// mode 0 smooth, 1 sharp pixels, 2 CRT, 3 LCD grid, 4 Neon Upscale (SGSR 1)
// ---- Snapdragon Game Super Resolution 1, adapted (mode 4) ----
// Copyright (c) 2025, Qualcomm Innovation Center, Inc. All rights reserved.
// SPDX-License-Identifier: BSD-3-Clause  (full text in licenses/snapdragon-gsr.txt)
#ifdef NB_GATHER
float fastLanczos2(float x)
{
	float wA = x-4.0;
	float wB = x*wA-wA;
	wA *= wA;
	return wB*wA;
}
vec2 weightY(float dx, float dy,float c, float std)
{
	float x = ((dx*dx)+(dy* dy))* 0.55 + clamp(abs(c)*std, 0.0, 1.0);
	float w = fastLanczos2(x);
	return vec2(w, w * c);	
}

vec3 upscale(vec2 uv, vec4 src){
  vec4 info = vec4(1.0/src.zw, src.zw); float edgeThreshold = 8.0/255.0, edgeSharpness = 2.0;
  vec4 color = vec4(textureLod(tex, uv, 0.0).rgb, 1.0);
	{
		vec2 imgCoord = ((uv*info.zw)+vec2(-0.5,0.5));
		vec2 imgCoordPixel = floor(imgCoord);
		vec2 coord = (imgCoordPixel*info.xy);
		vec2 pl = (imgCoord+(-imgCoordPixel));
		vec4  left = textureGather(tex,coord, 1);

		float edgeVote = abs(left.z - left.y) + abs(color.y - left.y)  + abs(color.y - left.z) ;
		if(edgeVote > edgeThreshold)
		{
			coord.x += info.x;

			vec4 right = textureGather(tex,coord + vec2(info.x, 0.0), 1);
			vec4 upDown;
			upDown.xy = textureGather(tex,coord + vec2(0.0, -info.y), 1).wz;
			upDown.zw  = textureGather(tex,coord+ vec2(0.0, info.y), 1).yx;

			float mean = (left.y+left.z+right.x+right.w)*0.25;
			left = left - vec4(mean);
			right = right - vec4(mean);
			upDown = upDown - vec4(mean);
			color.w =color.y - mean;

			float sum = (((((abs(left.x)+abs(left.y))+abs(left.z))+abs(left.w))+(((abs(right.x)+abs(right.y))+abs(right.z))+abs(right.w)))+(((abs(upDown.x)+abs(upDown.y))+abs(upDown.z))+abs(upDown.w)));				
			float std = 2.181818/sum;
			
			vec2 aWY = weightY(pl.x, pl.y+1.0, upDown.x,std);				
			aWY += weightY(pl.x-1.0, pl.y+1.0, upDown.y,std);
			aWY += weightY(pl.x-1.0, pl.y-2.0, upDown.z,std);
			aWY += weightY(pl.x, pl.y-2.0, upDown.w,std);			
			aWY += weightY(pl.x+1.0, pl.y-1.0, left.x,std);
			aWY += weightY(pl.x, pl.y-1.0, left.y,std);
			aWY += weightY(pl.x, pl.y, left.z,std);
			aWY += weightY(pl.x+1.0, pl.y, left.w,std);
			aWY += weightY(pl.x-1.0, pl.y-1.0, right.x,std);
			aWY += weightY(pl.x-2.0, pl.y-1.0, right.y,std);
			aWY += weightY(pl.x-2.0, pl.y, right.z,std);
			aWY += weightY(pl.x-1.0, pl.y, right.w,std);

			float finalY = aWY.y/aWY.x;

			float maxY = max(max(left.y,left.z),max(right.x,right.w));
			float minY = min(min(left.y,left.z),min(right.x,right.w));
			finalY = clamp(edgeSharpness*finalY, minY, maxY);
					
			float deltaY = finalY -color.w;	
			
			//smooth high contrast input
			deltaY = clamp(deltaY, -23.0 / 255.0, 23.0 / 255.0);

			color.x = clamp((color.x+deltaY),0.0,1.0);
			color.y = clamp((color.y+deltaY),0.0,1.0);
			color.z = clamp((color.z+deltaY),0.0,1.0);
		}
	
	}
  return color.rgb;
}
#else
vec3 upscale(vec2 uv, vec4 src){ return texture(tex, uv).rgb; }
#endif

vec2 sharpUv(vec2 uv, vec4 src, vec4 dst){
  vec2 texel = uv * src.zw;                       // full texture size
  vec2 scale = max(floor(dst.xy / src.xy), vec2(1.0));
  vec2 f = fract(texel), region = 0.5 - 0.5 / scale;
  vec2 d = f - 0.5;
  vec2 g = (d - clamp(d, -region, region)) * scale + 0.5;
  return (floor(texel) + g) / src.zw;
}
vec3 picture(vec2 uv, vec4 src, vec4 dst, int mode){
  if (mode == 0) return texture(tex, uv).rgb;
  if (mode == 4) return dst.x > src.x * 1.05 ? upscale(uv, src) : texture(tex, uv).rgb;
  vec3 c = texture(tex, sharpUv(uv, src, dst)).rgb;
  if (mode == 1) return c;
  vec2 texel = uv * src.zw;
  float pix = dst.y / src.y;                      // screen pixels per game line
  if (mode == 2) {
    vec3 soft = texture(tex, uv).rgb;
    vec3 col = mix(c, soft, 0.45);
    float luma = dot(col, vec3(0.299, 0.587, 0.114));
    float beam = 0.5 + 0.5 * cos((fract(texel.y) - 0.5) * 6.2831853);
    float depth = clamp((pix - 2.0) / 2.0, 0.0, 1.0) * mix(0.55, 0.22, luma);
    col *= 1.0 - depth * (1.0 - beam);
    float m = mod(gl_FragCoord.x, 3.0);
    vec3 mask = m < 1.0 ? vec3(1.08, 0.92, 0.92) : (m < 2.0 ? vec3(0.92, 1.08, 0.92) : vec3(0.92, 0.92, 1.08));
    return clamp(col * mask * (1.0 + depth * 0.42), 0.0, 1.0);
  }
  vec2 g = abs(fract(texel) - 0.5) * 2.0;
  float edge = smoothstep(0.72, 1.0, max(g.x, g.y)) * clamp((pix - 2.0) / 2.0, 0.0, 1.0);
  return c * (1.0 - 0.30 * edge);
}
)GLSL";

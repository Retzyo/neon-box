#version 450
layout(push_constant) uniform PC { vec4 rect; vec4 uv; vec4 src; vec4 dst; ivec4 mode; } pc;
layout(location=0) out vec2 uv;
void main(){
  vec2 c = vec2(float(gl_VertexIndex & 1), float(gl_VertexIndex >> 1));
  gl_Position = vec4(mix(pc.rect.xy, pc.rect.zw, c), 0.0, 1.0);
  vec2 t = c;
  if (pc.mode.y == 1) t = vec2(1.0 - c.y, c.x);        // rotated content (vertical games)
  else if (pc.mode.y == 2) t = vec2(1.0) - c;
  else if (pc.mode.y == 3) t = vec2(c.y, 1.0 - c.x);
  uv = mix(pc.uv.xy, pc.uv.zw, t);
}

#version 450
#extension GL_GOOGLE_include_directive : require
layout(push_constant) uniform PC { vec4 rect; vec4 uv; vec4 src; vec4 dst; ivec4 mode; } pc;
layout(set=0,binding=0) uniform sampler2D tex;
layout(location=0) in vec2 uv;
layout(location=0) out vec4 outColor;
#define NB_GATHER
#include "filter.glsl"
void main(){ outColor = vec4(picture(uv, pc.src, pc.dst, pc.mode.x), 1.0); }

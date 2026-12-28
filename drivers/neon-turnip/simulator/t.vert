#version 450
layout(push_constant) uniform P { mat4 m; } p; layout(location=0) out vec4 c;
void main(){ vec2 q=vec2(gl_VertexIndex&1,gl_VertexIndex>>1); c=vec4(q,float(gl_VertexIndex),1); gl_Position=p.m*vec4(q,0,1); }

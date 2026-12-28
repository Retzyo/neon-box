#version 450
layout(constant_id=0) const int K=1; layout(push_constant) uniform P { mat4 m; } p; layout(location=0) in vec4 c; layout(location=0) out vec4 o;
void main(){ vec4 a=c; for(int i=0;i<(K%7)+int(p.m[0][0]);i++) a=sin(a*float(K))+a.yzwx*p.m[i&3]; if(a.x<0.1*float(K)) discard; mediump vec3 h=pow(abs(a.xyz),vec3(2.2)); o=vec4(h*dFdx(c.x),a.w); }

"""Builds the shaders for the comparison: Eden's own compute shaders, and made-up ones the size of a big game shader. usage: mkcorpus.py HOST_SHADERS OUT"""
import os, random, re, subprocess, sys
src, out = sys.argv[1:3]; os.makedirs(out, exist_ok=True); lines = []
def add(name, text, path=None, extra=()):
    p = path or f'{out}/{name}.comp'
    if not path: open(p, 'w').write(text)
    spv = f'{out}/{name}.spv'; r = subprocess.run(['glslangValidator', '-V', '--target-env', 'vulkan1.2', '-I' + src, '-o', spv, *extra, p], capture_output=True, text=True)
    if r.returncode: print('skip', name, r.stdout.split('\n')[1][:120]); return
    dis = subprocess.run(['spirv-dis', '--raw-id', spv], capture_output=True, text=True).stdout; b = {}; ty = {}; var = {}; block = set(); push = 0
    for l in dis.split('\n'):
        m = re.match(r'\s*OpDecorate %(\w+) Binding (\d+)', l)
        if m: b[m[1]] = int(m[2])
        m = re.match(r'\s*OpDecorate %(\w+) BufferBlock', l)
        if m: block.add(m[1])
        m = re.match(r'\s*%(\w+) = (OpType\w+)(.*)', l)
        if m: ty[m[1]] = (m[2], m[3].split())
        m = re.match(r'\s*%(\w+) = OpVariable %(\w+) (\w+)', l)
        if m: var[m[1]] = (m[2], m[3])
        if 'PushConstant' in l and 'OpVariable' in l: push = 128
    bind = []; seen = set()
    for v, k in b.items():
        if v not in var: continue
        t = ty[var[v][0]][1][-1].strip('%'); o, a = ty[t]; sc = var[v][1]; n = 1
        if o == 'OpTypeArray': n = 8; o, a = ty[a[0].strip('%')]
        if sc == 'StorageBuffer': d = 7
        elif sc == 'Uniform': d = 6
        elif o == 'OpTypeSampledImage': d = 1 if ty[a[0].strip('%')][1][1] != 'Buffer' else 4
        elif o == 'OpTypeImage': d = (5 if a[1] == 'Buffer' else 3) if a[5] == '2' else 4 if a[1] == 'Buffer' else 2
        else: d = 0
        if k not in seen: seen.add(k); bind.append((k, d, n))
    lines.append(f'{spv} {push} {len(bind)} ' + ' '.join('%d %d %d' % x for x in bind))
for f in sorted(os.listdir(src)):
    if f.endswith('.comp') and not f.startswith('opengl'): add(f[:-5], None, f'{src}/{f}')
HEAD = '#version 460\nlayout(local_size_x=8,local_size_y=8) in;\nlayout(binding=0,std430) buffer B{vec4 o[];};\nlayout(binding=1) uniform U{vec4 u[64]; uvec4 k[64];};\nlayout(binding=2) uniform sampler2D t[8];\n'
# like the shaders a game makes: many textures, many branches, values that live long
for seed in range(24):
    r = random.Random(seed); n = 60 + seed * 25; v = ['a%d' % i for i in range(16)]; L = [HEAD, 'void main(){ vec2 p=vec2(gl_GlobalInvocationID.xy)*u[0].xy;']
    L += ['vec4 %s=u[%d]*p.%s;' % (x, i + 1, 'xyxy' if i & 1 else 'yxyx') for i, x in enumerate(v)]; dep = 0
    for i in range(n):
        a, b, c = r.choice(v), r.choice(v), r.choice(v); q = r.random()
        if q < .25: L.append(f'{a}=texture(t[{r.randrange(8)}],{b}.xy+{c}.zw,{r.randrange(4)}.0);' if 0 else f'{a}+=textureLod(t[{r.randrange(8)}],{b}.xy+{c}.zw,{r.randrange(4)}.0);')
        elif q < .45: L.append(f'{a}=fma({b},{c}.wzyx,u[{r.randrange(64)}]);')
        elif q < .6: L.append(f'{a}=mix({b},{c},clamp({a},0.,1.));')
        elif q < .7: L.append(f'{a}=vec4(sin({b}.x),inversesqrt(abs({c}.y)+.1),exp2({a}.z),1./({b}.w+2.));')
        elif q < .8 and dep < 4: L.append(f'if({b}.x>{c}.y){{'); dep += 1
        elif q < .9 and dep: L.append('}' if r.random() < .6 else f'}} else if ({a}.z<0.) {{ {a}=-{a};'); dep -= L[-1] == '}'
        else: L.append(f'{a}=uintBitsToFloat(floatBitsToUint({b})^k[{r.randrange(64)}]);')
    L.append('}' * dep + 'o[gl_LocalInvocationIndex]=' + '+'.join(v) + ';}'); add('game%02d' % seed, '\n'.join(L))
# a long switch, as in Eden's ubershaders, and loops over whole-number division
for n in (32, 128, 400): add('switch%d' % n, HEAD + 'void main(){ vec4 a=u[0],b=u[1]; for(uint i=0;i<k[0].x;i++){ switch(k[i&63u].y){' + ''.join(f'case {i}u: a=fma(b,a.{"wzyx" if i & 1 else "yxwz"},u[{i & 63}]); b.{"xyzw"[i & 3]}+=sin(a.x*{i}.0); break;' for i in range(n)) + '} } o[gl_LocalInvocationIndex]=a+b;}')
add('divide', HEAD + 'void main(){ uvec4 a=k[0]; ivec4 b=ivec4(k[1]); for(uint i=1;i<k[2].x;i++){ a=a/(k[i&63u]|1u)+a%(k[(i+1)&63u]|1u); b=b/(ivec4(k[(i+2)&63u])|1)+b%(ivec4(k[(i+3)&63u])|1);} o[gl_LocalInvocationIndex]=vec4(a)+vec4(b);}')
open(out + '/list', 'w').write('\n'.join(lines) + '\n'); print(len(lines), 'shaders')

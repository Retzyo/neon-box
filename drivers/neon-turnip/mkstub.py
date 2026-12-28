"""Link-time stubs for Android's public libraries, from their own symbol lists (arm64, API <= 30)."""
import re,sys
mp,so=sys.argv[1:3]; out=[]
for line in open(mp):
    c=line.split('#'); s=c[0].strip(); t=c[1].split() if len(c)>1 else []
    m=re.match(r'^([A-Za-z_]\w*);$',s)
    if not m: continue
    arch=[x for x in t if x in('arm','arm64','x86','x86_64','riscv64')]
    if arch and 'arm64' not in arch: continue
    if 'platform-only' in t or 'apex' in t or 'llndk' in t and not any(x.startswith('introduced') for x in t): continue
    intro=[x for x in t if x.startswith('introduced')]
    v=0
    for x in intro:
        k,val=x.split('=')
        if k=='introduced-arm64' or k=='introduced' : v=max(v,int(val) if val.isdigit() else 99)
    if v>30: continue
    out.append((m[1],'var' in t))
print('.text'); 
for n,var in out:
    if var: print(f'.data\n.globl {n}\n.type {n},%object\n.size {n},8\n{n}: .quad 0\n.text')
    else: print(f'.globl {n}\n.type {n},%function\n{n}: ret')

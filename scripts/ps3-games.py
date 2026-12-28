#!/usr/bin/env python3
"""Writes app/assets/ps3-games.txt: the settings single PlayStation 3 games need, as the ARMSX3 project found them (GPL-2.0).
usage: ps3-games.py ARMSX3_SOURCE OUT      one line a game: its code, then Section@@Key=value, separated by tabs"""
import re, sys
src, out = sys.argv[1:3]; C = src + '/android/armsx3-ui/app/src/main/java/com/armsx2/config/'; games = {}
def clean(t): return re.sub(r'(?m)^\s*//.*$', '', t)
def add(code, path, value): games.setdefault(code, {})[path] = value
d = clean(open(C + 'GameDefaults.kt').read()); d = d[d.index('BY_SERIAL'):d.index('STOCK')]
for code, body in re.findall(r'"([A-Z]{4}\d{5})" to mapOf\((.*?)\),\n', d + '\n', re.S):
    for p, v in re.findall(r'"([^"]+@@[^"]+)" to "((?:\\.|[^"\\])*)"', body): add(code, p, v.replace('\\"', ''))
c = clean(open(C + 'ConfigDatabase.kt').read()); c = c[c.index('LOCAL_OVERRIDES: Map'):]; c = c[:c.index('\n    )\n')]
for code, y in re.findall(r'"([A-Z]{4,7}\d{3,5})" to "((?:\\.|[^"\\])*)"', c):
    at = []
    for l in y.replace('\\n', '\n').splitlines():
        n = (len(l) - len(l.lstrip())) // 2; k, v = l.strip().split(':', 1); at = at[:n] + [k]
        if v.strip(): add(code, '@@'.join(at), v.strip())
# Three entries only hold together with a patch that ARMSX3 brings and Neon Box does not. Without it the games need what RPCS3 itself uses.
for code in ('BCUS98234', 'BCES01007'): games[code] = {'Video@@Write Color Buffers': 'true', 'Core@@Preferred SPU Threads': '0'}
for code in ('BLUS30682', 'BLUS30127', 'NPUB30702'): games[code] = {'Core@@SPU XFloat Accuracy': 'Accurate'}
games['BLUS30903'] = {'Video@@Frame limit': 'PS3 Native'}
# "The same settings as theirs", says the entry of Uncharted 3's American download: here every release gets them.
u3 = dict(games['NPUA80858'])
for code in 'BCUS98233 BCES01175 BCES01176 BCJS37004 BCAS25009 BCUS99086 BCES01670 BCES01692 BCAS25014 NPEA00422'.split(): games[code] = {**u3, **games.get(code, {})}
# Neon Box has no online play
games = {k: {p: v for p, v in g.items() if not p.startswith('Net@@')} for k, g in games.items()}
open(out, 'w').write(''.join(k + ''.join(f'\t{p}={v}' for p, v in sorted(g.items())) + '\n' for k, g in sorted(games.items()) if g))
print(sum(1 for g in games.values() if g), 'games')

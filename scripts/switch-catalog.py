#!/usr/bin/env python3
"""Puts the Switch into the catalogue as a console that runs inside the app, when its engine is there. Without one the file stays as it is.

usage: switch-catalog.py SYSTEMS.json LIB_FOLDER     (LIB_FOLDER: where the engine files are)
"""
import json, os, sys
to, libs = sys.argv[1:3]; EDEN = 'https://eden-emu.dev'
HAVE = [(n, u, so) for n, u, so in (('Lemon', 'https://github.com/Ghael-V/Lemon-Project', 'liblemon-android.so'), ('Eden', EDEN, 'libyuzu-android.so'), ('Hokkaido', 'https://github.com/pavelgajdo/Hokkaido', 'libhokkaido-android.so')) if os.path.exists(f'{libs}/{so}')]
if not HAVE: sys.exit()
d = json.load(open(to)); o = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'switch-engine.json')))
for s in d['systems']:
    if s['id'] in o:
        for k in o[s['id']]['drop']: s.pop(k, None)
        s.update(o[s['id']]['set']); c = s['cores'][0]; c.update(name=' + '.join(n for n, _, _ in HAVE), url=HAVE[0][1], so=HAVE[0][2])
        if HAVE[0][0] == 'Eden': c.pop('also')        # the others are made from it, and say so
json.dump(d, open(to, 'w'), ensure_ascii=False, separators=(',', ':'))

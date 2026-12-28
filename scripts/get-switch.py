#!/usr/bin/env python3
"""Adds the Switch engine to the folder made by get-engines.py: the ones compiled from source, and for a personal build also the one of an APK you already have. Nothing is downloaded.

usage: get-switch.py ENGINES_DIR YOUR.apk|- [ENGINE.so...]     (Eden 0.2.1 Legacy, or an app made from it, or - for none; and the engines made by build-lemon.sh and build-hokkaido.sh, told apart by the name in the file)
The engines are copied as they are, with one change: they can no longer find the two system functions with which
they change the screen's refresh rate every time the speed of a game moves.
"""
import os, re, sys, zipfile
out, apk = sys.argv[1:3]; more = sys.argv[3:]; z = None if apk == '-' else zipfile.ZipFile(apk); here = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
def put(to, b): os.makedirs(os.path.dirname(f'{out}/{to}'), exist_ok=True); open(f'{out}/{to}', 'wb').write(b)
def quiet(name, b):
    for f in (b'ANativeWindow_setFrameRateWithChangeStrategy\0', b'ANativeWindow_setFrameRate\0'):
        x = b'x' + f[1:]
        if (b.count(f), b.count(x)) not in ((1, 0), (0, 1)): sys.exit(f'{name}: expected {f[:-1].decode()} once')
        b = b.replace(f, x)
    put('lib/' + name, b)
if z:
    try: b = z.read('lib/arm64-v8a/libyuzu-android.so')
    except KeyError: sys.exit(f'{apk}: no Switch engine inside')
    quiet('libyuzu-android.so', b)
elif not more: sys.exit('neither an APK nor an engine')
for n in more:
    b = open(n, 'rb').read(); quiet(next((k for k in ('libhokkaido-android.so', 'liblemon-android.so') if k.encode() + b'\0' in b), 'liblemon-android.so'), b)
for n in z.namelist() if z else ():
    if re.fullmatch(r'lib/arm64-v8a/lib\w*hook\w*\.so', n): put('assets/hooks/switch/' + os.path.basename(n), z.read(n))
for n in ('neon-turnip.zip', 'neon-turnip-test.zip'): put('assets/drivers/' + n, open(f'{here}/drivers/neon-turnip/{n}', 'rb').read())

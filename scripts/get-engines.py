#!/usr/bin/env python3
"""Fetches the big engines (PlayStation 2, PlayStation 3, Xbox, Wii U) from their projects' own releases and lays them out for build-apk.sh.

usage: get-engines.py OUT_DIR [CACHE_DIR]     the first run needs github.com
Every download is checked against the SHA-256 below. Matching source code: docs/CREDITS.md.
Set SWITCH_HOKKAIDO to the Switch engine made by build-hokkaido.sh, as the published app has it. For a personal build SWITCH_APK can be an Eden APK, or one made from it, and SWITCH_LEMON the engine made by build-lemon.sh.
OUT_DIR/lib gets the libraries, OUT_DIR/assets what the engines read at run time.
"""
import hashlib, os, re, shutil, subprocess, sys, urllib.request, zipfile
APKS = {
    'ps2':   ('ARMSX2/ARMSX2/releases/download/3.1/ARMSX2-3.1-a13-armv8.2-sdk33.apk', 'a0124b2fa749733d0ae0cadb65b44941f052795413c18d9f7ce31ad2943c3dbb'),
    'ps2old':('ARMSX2/ARMSX2/releases/download/3.1/ARMSX2-3.1-legacy-armv8.0-sdk26.apk', '61276323ec30743905f2d391c415c4a2334091f1186429738c5485c9cc1d848f'),
    'ps3':   ('ARMSX2/ARMSX3/releases/download/1.10.2/ARMSX3-1.10.2-a13-armv8.2-sdk33.apk', 'ad08d7e33365620a4138170bfd7d4f90a4cfb9f737420a4d2bf76bb4128a7708'),
    'xbox':  ('rfandango/hakuX/releases/download/v1.3.0/hakuX-1.3.0.apk', '143f9e602ab20a7143f357d3a5fa8eba145bdd6cde90d80cbcfadfd7919e9176'),
    'wiiu':  ('dfdx047/Fractal/releases/download/v0.3-beta/Fractal-v0.3-beta.apk', 'cfc295c65803de9b051be38255c0000849f835737e2eab08c082b7c29bb58267'),
}
# library inside the APK -> name in Neon Box. The older-processor build of the PS2 engine gets its own name; its shader library works for both.
LIBS = {
    'ps2': {'libemucore.so': 'libemucore.so'},
    'ps2old': {'libemucore.so': 'libemucore80.so', 'liblibrashader_capi.so': 'liblibrashader_capi.so'},
    'ps3': {'libarmsx3-core.so': 'libarmsx3-core.so', 'libarmsx3-jni.so': 'libarmsx3-jni.so'},
    'xbox': {'libhakuxcore.so': 'libhakuxcore.so', 'libSDL3.so': 'libSDL3.so'},
    'wiiu': {'libCemuAndroid.so': 'libCemuAndroid.so', 'libc++_shared.so': 'libc++_shared.so'},
}
ASSETS = {        # the PS2 engine carries its shaders, its list of games and its patches in itself since 3.1
    'ps2': [(r'assets/resources/(?!sounds/|icons/|arcade|cover-placeholder|RedumpDatabase)(.+)', r'ps2/resources/\1')],
    'wiiu': [(r'assets/(gameProfiles/.+)', r'wiiu/\1'), (r'assets/(resources/.+)', r'wiiu/\1')],
}
def fetch(url, sha, to):
    if not (os.path.exists(to) and hashlib.sha256(open(to, 'rb').read()).hexdigest() == sha):
        print('downloading', url); urllib.request.urlretrieve('https://github.com/' + url, to + '.part'); os.replace(to + '.part', to)
    got = hashlib.sha256(open(to, 'rb').read()).hexdigest()
    if got != sha: sys.exit(f'{to}: checksum is {got}, expected {sha}')
out = sys.argv[1]; cache = sys.argv[2] if len(sys.argv) > 2 else out + '/cache'; shutil.rmtree(out + '/lib', True); shutil.rmtree(out + '/assets', True); os.makedirs(out + '/lib'); os.makedirs(cache, exist_ok=True)
for k, (url, sha) in APKS.items():
    apk = f'{cache}/{k}.apk'; fetch(url, sha, apk); z = zipfile.ZipFile(apk); names = z.namelist()
    def put(n, dst): os.makedirs(os.path.dirname(dst), exist_ok=True); open(dst, 'wb').write(z.read(n))
    for a, b in LIBS[k].items(): put('lib/arm64-v8a/' + a, f'{out}/lib/{b}')
    # each engine loads GPU drivers through its own build of these helpers, kept apart because they share file names
    if k != 'ps2old':
        for n in names:
            if re.fullmatch(r'lib/arm64-v8a/lib(\w*hook\w*)\.so', n): put(n, f'{out}/assets/hooks/{k}/{os.path.basename(n)}')
    for pat, to in ASSETS.get(k, []):
        for n in names:
            m = re.fullmatch(pat, n)
            if m: put(n, f'{out}/assets/{m.expand(to)}')
# Two engines carry different SDL versions whose Java halves have the same name. The Xbox one is renamed to a same-length package: org.libsdl.xbx.
p = out + '/lib/libSDL3.so'; b = open(p, 'rb').read(); n = b.count(b'org/libsdl/app/')
if n < 5: sys.exit(f'libSDL3.so: expected at least 5 class names, found {n}')
open(p, 'wb').write(b.replace(b'org/libsdl/app/', b'org/libsdl/xbx/'))
# The Switch engine is never downloaded: it is compiled from its source, or comes from an APK you already have.
mine = os.environ.get('SWITCH_APK') or os.environ.get('NEONBOXX_APK')       # its old name
built = [os.environ[k] for k in ('SWITCH_LEMON', 'SWITCH_HOKKAIDO') if os.environ.get(k)]
if (mine or built) and subprocess.run([sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), 'get-switch.py'), out, mine or '-'] + built).returncode: sys.exit(1)
for d in ('lib', 'assets'): print(d, sum(os.path.getsize(os.path.join(r, f)) for r, _, fs in os.walk(f'{out}/{d}') for f in fs) >> 20, 'MB')

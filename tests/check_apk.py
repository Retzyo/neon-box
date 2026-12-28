#!/usr/bin/env python3
"""Audits a finished APK: Play Protect has no old target to complain about, every native symbol exists on Android 13, 16 KB pages, options really exist in the engines, nothing private inside."""
import json, os, re, subprocess, sys, tempfile, zipfile
apk, ndk = sys.argv[1], sys.argv[2]; B = ndk + '/toolchains/llvm/prebuilt/linux-x86_64/'; bad = []; run = lambda *a: subprocess.run(a, capture_output=True, text=True).stdout
stub = B + 'sysroot/usr/lib/aarch64-linux-android/33/'; syms = {}
def defined(p): return {l.split()[-1].split('@')[0] for l in run(B + 'bin/llvm-nm', '-D', '--defined-only', p).splitlines() if l}
z = zipfile.ZipFile(apk); d = tempfile.mkdtemp(); z.extractall(d); libs = sorted(n for n in z.namelist() if n.endswith('.so'))
for n in libs:
    p = os.path.join(d, n); need = re.findall(r'Shared library: \[(.*?)\]', run(B + 'bin/llvm-readelf', '-d', p)); have = set()
    for l in need:
        s = stub + l; mine = os.path.join(os.path.dirname(p), l)
        if '/hooks/' in n and l == 'libc++_shared.so': mine = os.path.join(d, 'lib/arm64-v8a', l)      # copied next to them on the phone
        if os.path.exists(s): syms.setdefault(l, defined(s)); have |= syms[l]
        elif os.path.exists(mine): have |= defined(mine)
        else: bad.append(f'{n}: needs {l}, not on Android')
    miss = [l.split()[-1].split('@')[0] for l in run(B + 'bin/llvm-nm', '-D', '--undefined-only', p).splitlines() if ' U ' in l]; miss = [m for m in miss if m not in have]
    if miss: bad.append(f'{n}: missing {miss[:6]}')
    al = [int(l.split()[-1], 16) for l in run(B + 'bin/llvm-readelf', '-lW', p).splitlines() if l.strip().startswith('LOAD')]
    if min(al) < 16384: bad.append(f'{n}: page alignment {min(al)}')
    if 'libcore_' in n:
        m = [f for f in ('retro_run', 'retro_load_game', 'retro_serialize', 'retro_get_memory_data') if f not in defined(p)]
        if m: bad.append(f'{n}: {m}')
# No PC emulation, and nothing that installs other apps: Play Protect looks at both
names = z.namelist(); pc = [n for n in names if re.search(r'winlator|wine|box64|dxvk|vkd3d|\.(exe|dll|tzst)$|^classes\d+\.dex$', n, re.I)]
if pc: bad.append(f'left of the PC emulation: {len(pc)} files, {pc[:6]}')
dex = z.read('classes.dex')
for w in (b'com/winlator', b'WinActivity', b'vnd.android.package-archive'):
    if w in dex: bad.append(f'classes.dex mentions {w.decode()}')
# The Switch engine brings its driver helpers and driver, and asks for one class of Kotlin while it loads
if any(f'lib/arm64-v8a/lib{n}-android.so' in names for n in ('yuzu', 'lemon', 'hokkaido')):
    for n in ('libmain_hook.so', 'libfile_redirect_hook.so', 'libhook_impl.so', 'libgsl_alloc_hook.so'):
        if f'assets/hooks/switch/{n}' not in names: bad.append(f'Switch engine: no {n}')
    if 'assets/drivers/neon-turnip.zip' not in names: bad.append('Switch engine: no driver')
    if b'Lkotlin/Pair;' not in dex: bad.append('Switch engine: no kotlin.Pair, it would end while loading')
if any(f'lib/arm64-v8a/lib{n}-android.so' in names for n in ('lemon', 'hokkaido')) and 'lib/arm64-v8a/libc++_shared.so' not in names: bad.append('the newer Switch engine needs libc++_shared.so')
# Play Protect turns away an app made for an Android more than two versions back (INSTALL_FAILED_VERIFICATION_FAILURE), and what comes with a newer target has to be there too
tree = run(os.environ.get('AAPT2', 'aapt2'), 'dump', 'xmltree', '--file', 'AndroidManifest.xml', apk); man = run(os.environ.get('AAPT2', 'aapt2'), 'dump', 'badging', apk); target = int(re.search(r"targetSdkVersion:'(\d+)'", man).group(1))
own = "package: name='com.retsyo.neonbox'" in man        # the published app updates itself; no other build may install anything
if ('REQUEST_INSTALL_PACKAGES' in tree) != own: bad.append('cannot update itself' if own else 'may install other apps')
if target < 35: bad.append(f'target {target}: Play Protect refuses the installation')
if not re.search(r'allowNativeHeapPointerTagging\(0x\w+\)=false', tree): bad.append('the engines were not made for tagged pointers')
if 'dataExtractionRules' not in tree: bad.append('no backup rules for Android 12 and up')
if z.getinfo('resources.arsc').compress_type: bad.append('resources.arsc is compressed')
cat = json.loads(z.read('assets/systems.json')); seen = set(re.findall(r'E: package .*?\n\s+A: .*?name\(0x\w+\)="([^"]+)"', tree)); want = {a['pkg'] for a in cat['apps']} | {p for s in cat['systems'] for p in s.get('app', {}).get('pkgs', [])}
if want - seen: bad.append(f'apps it could not see: {sorted(want - seen)}')
lang = json.loads(z.read('assets/lang.json')); blobs = {}
for s in cat['systems']:
    for c in s.get('cores', []):
        if 'kind' in c:
            if not os.path.exists(os.path.join(d, 'lib/arm64-v8a', c['so'])): bad.append(f'missing engine {c["id"]}')
            continue
        f = os.path.join(d, 'lib/arm64-v8a/libcore_' + c.get('lib', c['id']) + '.so')
        if not os.path.exists(f): bad.append(f'missing engine {c["id"]}'); continue
        b = blobs.setdefault(f, open(f, 'rb').read()); o = [c.get('fixed', {}), *c.get('levels', []), c.get('hle', {}).get('set', {})]
        if 'apiOpt' in c: a = c['apiOpt']; o.append({a['key']: a['vk']}); o.append({a['key']: a['gl']})
        for kv in o:
            for k, v in kv.items():
                if k.encode() not in b and not (k.startswith('citra_') and k[6:].encode() in b): bad.append(f'{c["id"]}: no option {k}')
                if v.encode() not in b: bad.append(f'{c["id"]}: {k} has no value {v}')
for l in lang:
    if set(lang[l]) != set(lang['en']): bad.append('texts differ: ' + l)
leak = [n for n in z.namelist() if re.search(r'\.(jks|keystore|nes|sfc|iso|chd|keys)$|prod\.keys|bios.*\.bin|scph', n, re.I)]
if leak: bad.append(f'should not ship: {leak}')
print(f'{len(libs)} libraries checked'); print('\n'.join(bad) or 'all good'); sys.exit(bool(bad))

"""The Switch engine is taken out of an APK whole, with only the two names that make it change the screen's refresh rate altered."""
import os, subprocess, sys, tempfile, zipfile
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); bad = []
A, B = b'ANativeWindow_setFrameRateWithChangeStrategy\0', b'ANativeWindow_setFrameRate\0'
def run(core, driver=None, newer=None):
    t = tempfile.mkdtemp(); apk = t + '/a.apk'
    with zipfile.ZipFile(apk, 'w') as z:
        if core is not None: z.writestr('lib/arm64-v8a/libyuzu-android.so', core)
        z.writestr('lib/arm64-v8a/libmain_hook.so', b'hook'); z.writestr('lib/arm64-v8a/libother.so', b'no'); z.writestr('classes.dex', b'no')
        if driver: z.writestr('assets/neonbox/neon-turnip.zip', driver)
    if newer: open(t + '/newer.so', 'wb').write(newer)
    r = subprocess.run([sys.executable, root + '/scripts/get-switch.py', t + '/out', apk] + ([t + '/newer.so'] if newer else []), capture_output=True, text=True); f = {os.path.relpath(os.path.join(d, n), t + '/out'): open(os.path.join(d, n), 'rb').read() for d, _, ns in os.walk(t + '/out') for n in ns}; return r.returncode, f
core = b'\x7fELF..' + A + b'..' + B + b'end'; fixed = core.replace(A, b'x' + A[1:]).replace(B, b'x' + B[1:]); mine, test = [open(f'{root}/drivers/neon-turnip/{n}.zip', 'rb').read() for n in ('neon-turnip', 'neon-turnip-test')]
want = {'lib/libyuzu-android.so': fixed, 'assets/hooks/switch/libmain_hook.so': b'hook', 'assets/drivers/neon-turnip.zip': mine, 'assets/drivers/neon-turnip-test.zip': test}
if run(core) != (0, want): bad.append('a plain Eden APK: wrong files')
if run(fixed) != (0, want): bad.append('an engine that was already changed')
if run(core, b'old driver') != (0, want): bad.append('the driver of this folder is the newest one and must win')
if run(core + A)[0] == 0: bad.append('a name found twice must stop the build')
if run(core, newer=core + b'2') != (0, dict(want, **{'lib/liblemon-android.so': fixed + b'2'})): bad.append('the newer engine beside it')
two = b'libhokkaido-android.so\0'
if run(core, newer=core + two) != (0, dict(want, **{'lib/libhokkaido-android.so': fixed + two})): bad.append('Hokkaido beside it')
if run(core, newer=core + A)[0] == 0: bad.append('a name found twice in the newer engine must stop the build')
if run(None)[0] == 0: bad.append('an APK without the engine must stop the build')
print('\n'.join(bad) or 'switch pack good'); sys.exit(bool(bad))

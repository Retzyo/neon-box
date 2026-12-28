#!/usr/bin/env python3
"""The Java side of the big engines must match their libraries exactly; a wrong type would only show as a crash on a phone.
Compares every native function Neon Box declares with the engine's own source, checks that the library exports it, and that every
class and callback the library looks up exists here.      usage: check_bridges.py CLASSES_DIR ENGINES_LIB_DIR SOURCES_DIR"""
import re, subprocess, sys, glob, os
classes, libs, src = sys.argv[1:4]; bad = []; run = lambda *a: subprocess.run(a, capture_output=True, text=True).stdout
def has(s): return os.path.exists(f'{classes}/{s}.class')
def exports(l): return set(re.findall(r' T (Java_\S+)', run('nm', '-D', '--defined-only', f'{libs}/{l}')))
def natives(cls): return {(m[1]): (m[0], m[2].replace(' ', '')) for m in re.findall(r'native (\S+) (\w+)\((.*?)\)', run('javap', '-cp', classes, cls))}
KT = {'Int': 'int', 'Long': 'long', 'Boolean': 'boolean', 'Float': 'float', 'Double': 'double', 'String': 'java.lang.String', 'Surface': 'android.view.Surface', 'IntArray': 'int[]', 'FloatArray': 'float[]', '': 'void', 'Unit': 'void', 'Bitmap': 'x'}
def kt(t): t = t.strip().rstrip('?').split('.')[-1]; return KT.get(t, t)
def kotlin(f):
    r = {}; t = re.sub(r'//.*|/\*.*?\*/', '', open(f).read(), flags=re.S)
    t = re.sub(r'(?m)^\s*//.*$', '', open(f).read()); t = re.sub(r'/\*.*?\*/', '', t, flags=re.S)
    for n, a, ret in re.findall(r'external fun (\w+)\(([^)]*)\)\s*(?::\s*([\w.?]+))?', t): r[n] = (kt(ret), ','.join(kt(x.split(':', 1)[1]) for x in a.split(',') if ':' in x))
    return r
def java(f):
    r = {}; q = {'String': 'java.lang.String', 'Surface': 'android.view.Surface'}
    for ret, n, a in re.findall(r'static native (\S+) (\w+)\(([^)]*)\)', open(f).read()): r[n] = (q.get(ret, ret), ','.join(q.get(x.split()[-2], x.split()[-2]) for x in a.split(',') if x.strip()))
    return r
A = src + '/s_armsx3/android/armsx3-ui/app/src/main/java/com/armsx3/core/'; F = src + '/s_fractal/src/android/app/src/main/java/dev/dfd/fractal/nativeinterface/'
JOBS = [('kr.co.iefriends.pcsx2.NativeApp', ['libemucore.so', 'libemucore80.so'], java(src + '/s_armsx2/platforms/android/app/src/main/java/kr/co/iefriends/pcsx2/NativeApp.java')),
        ('com.armsx3.core.ARMSX3', ['libarmsx3-jni.so'], kotlin(A + 'ARMSX3.kt')), ('com.rfandango.haku_x.NativeCoreActivity', ['libhakuxcore.so'], kotlin(src + '/s_hakux/android/app/src/main/java/com/rfandango/haku_x/NativeCoreActivity.kt'))]
JOBS += [('dev.dfd.fractal.nativeinterface.' + n, ['libCemuAndroid.so'], kotlin(F + n + '.kt')) for n in ('NativeEmulation', 'NativeActiveSettings', 'NativeSettings', 'NativeInput', 'NativeSwkbd')]
total = 0
YZ = src + '/dx.txt'
ENG = next((n for n in ('libyuzu-android.so', 'liblemon-android.so', 'libhokkaido-android.so') if os.path.exists(f'{libs}/{n}')), '')
if os.path.exists(YZ) and ENG:
    P = {'V': 'void', 'I': 'int', 'Z': 'boolean', 'J': 'long', 'F': 'float', 'D': 'double', 'S': 'short', 'B': 'byte'}
    def ty(x):
        k = len(x) - len(x.lstrip('[')); x = x.lstrip('['); return P.get(x, x[1:-1].replace('/', '.')) + '[]' * k
    want = {}
    for c, n, a, r in re.findall(r'(?m)^(\S+); .*native (\w+) \((.*?)\)(\S+)$', open(YZ).read()): want.setdefault(c, {})[n] = (ty(r), ','.join(ty(q) for q in re.findall(r'\[*(?:L[^;]+;|[ZBSCIJFD])', a)))
    JOBS += [('org.yuzu.yuzu_emu.' + c.replace('/', '.'), [ENG], want[c]) for c in ('NativeLibrary', 'features/input/NativeInput', 'utils/NativeConfig', 'utils/GameMetadata', 'utils/NativeFreedrenoConfig')]
for cls, ls, want in JOBS:
    mine = natives(cls); total += len(mine)
    if not mine: bad.append(f'{cls}: no native functions found')
    for l in ls:
        ex = exports(l)
        for n in mine:
            sym = 'Java_' + cls.replace('_', '_1').replace('.', '_') + '_' + n.replace('_', '_1')
            if sym not in ex: bad.append(f'{l}: does not export {n}')
    for n, sig in mine.items():
        w = want.get(n)
        if not w: bad.append(f'{cls}.{n}: not in the engine source')
        elif [x.split('.')[-1].split('$')[-1] for x in (sig[0] + ',' + sig[1]).split(',')] != [x.split('.')[-1] for x in (w[0] + ',' + w[1]).split(',')]: bad.append(f'{cls}.{n}: here {sig}, engine {w}')
# callbacks: class, method, descriptor, as the libraries ask for them
CB = [('kr.co.iefriends.pcsx2.NativeApp', x) for x in ['vmSetPaused (Z)V', 'onPadRumble (III)V', 'playSound (Ljava/lang/String;)V', 'onAutoTuneCommitted (Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V', 'onAutoTuneDisplayScale (I)V', 'onEyeToyCameraWanted ()V', 'onDiscProgramStarted (Ljava/lang/String;)V', 'onStateLoaded ()V', 'openContentUri (Ljava/lang/String;)I', 'createDirectoryPath (Ljava/lang/String;)Z', 'createFilePath (Ljava/lang/String;)Z', 'findSiblingChds (Ljava/lang/String;)[Ljava/lang/String;']]
CB += [('kr.co.iefriends.pcsx2.HttpClient', 'doRequest (Ljava/lang/String;Ljava/lang/String;[BLjava/lang/String;I)Lkr/co/iefriends/pcsx2/HttpClient$Response;'), ('kr.co.iefriends.pcsx2.HttpClient$Response', 'statusCode I'), ('kr.co.iefriends.pcsx2.HttpClient$Response', 'contentType Ljava/lang/String;'), ('kr.co.iefriends.pcsx2.HttpClient$Response', 'data [B'), ('com.armsx2.BiosInfo', '<init> (IILjava/lang/String;Ljava/lang/String;)V'), ('com.armsx2.MenuSfx', 'playFile (Ljava/lang/String;F)V'),
       ('com.armsx3.core.ProgressRepository', 'onProgressEvent (JJJLjava/lang/String;)Z'), ('com.armsx3.core.FirmwareRepository', 'onFirmwareInstalled (Ljava/lang/String;)V'), ('com.armsx3.core.FirmwareRepository', 'onFirmwareCompiled (Ljava/lang/String;)V'), ('com.armsx3.core.GameRepository', 'add ([Lcom/armsx3/core/GameInfo;J)V'), ('com.armsx3.core.GameInfo', '<init> (Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;I)V'),
       ('dev.dfd.fractal.nativeinterface.NativeFiles', 'openContentUri (Ljava/lang/String;)I'), ('dev.dfd.fractal.nativeinterface.NativeFiles', 'listFiles (Ljava/lang/String;)[Ljava/lang/String;'), ('dev.dfd.fractal.nativeinterface.NativeFiles', 'isDirectory (Ljava/lang/String;)Z'), ('dev.dfd.fractal.nativeinterface.NativeFiles', 'isFile (Ljava/lang/String;)Z'), ('dev.dfd.fractal.nativeinterface.NativeFiles', 'exists (Ljava/lang/String;)Z'), ('dev.dfd.fractal.nativeinterface.NativeSwkbd$SwkbdState', 'makeVisible (Ljava/lang/String;I)V'), ('dev.dfd.fractal.nativeinterface.NativeSwkbd$SwkbdState', 'hide ()V'), ('dev.dfd.fractal.nativeinterface.NativeInput$DeviceCallbacks', 'vibrate (JI)V'), ('dev.dfd.fractal.nativeinterface.NativeInput$DeviceCallbacks', 'cancelVibration ()V'), ('dev.dfd.fractal.nativeinterface.NativeException', '<init> (Ljava/lang/String;)V')]
if os.path.exists(YZ):
    cls = None
    for line in open(YZ).read().split('--- class-like')[0].splitlines():
        m = re.match(r'CLASS (\S+)', line)
        if m: cls = m[1].replace('/', '.'); continue
        m = re.match(r'    (public.*?) (\S+) (\(\S+) \*', line)
        if m and cls and not m[2] in ('toString', 'getName') and (cls, m[2], m[3]) != ('org.yuzu.yuzu_emu.model.Game', '<init>', '(Ljava/lang/String;Ljava/lang/String;)V') and 'private' not in m[1]: CB.append((cls, m[2] + ' ' + m[3]))
        m = re.match(r'    F ((?:private|public)\S*(?: final)?) (\w+) (\S+)$', line)
        if m and cls and m[2] != 'type' or m and cls.endswith(('KeyboardConfig', 'Patch')): CB.append((cls, m[2] + ' ' + m[3]))
for c, m in CB:
    n, d = m.split(' ', 1); o = run('javap', '-s', '-p', '-cp', classes, c); short = c.split('.')[-1] if n == '<init>' else n
    if not re.search(re.escape(c if n == '<init>' else ' ' + n) + r'(\(.*?\).*?|;)\s*\n\s*descriptor: ' + re.escape(d) + r'\n', o): bad.append(f'{c}: no {m}')
# every class name a library carries that starts like one of ours has to exist, or be one we know it only asks for in features we do not use
SKIP = re.compile(r'NativeAccount|NativeEmulatedUSB|NativeGraphicPacks|NativeGameTitles|NativeShaderCache|CompressTitle|ControllerInfo|ControllerCount|ControllerSettings|AxisSetting|ControllerCallbacks|NativeFrameGen|NativeLocalization|GameTitle|storage/ContentUri|rtmidi|EmulationActivity|Native\w+\$\w+Callback|InputApi|GameMusic')        # GameMusic: songs of the player's own inside PS3 games; the engine goes on without it
for l in os.listdir(libs):
    for s in sorted(set(re.findall(r'(?m)^((?:kr/co|com/armsx|dev/dfd|com/rfandango|org/libsdl|com/yellowlab|org/yuzu|kotlin)[\w/$]+)$', run('strings', '-a', f'{libs}/{l}')))):
        if not has(s) and not SKIP.search(s): bad.append(f'{l}: looks for class {s}')
print(f'{total} functions, {len(CB)} callbacks compared'); print('\n'.join(bad) or 'all good'); sys.exit(bool(bad))

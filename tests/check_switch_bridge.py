#!/usr/bin/env python3
"""The Switch engine finds our classes by name and never checks what it got: one renamed method is a crash on the phone.
This reads every lookup out of the engine's own machine code (FindClass, GetMethodID, ...), with the class each one belongs to, and compares it with
our compiled classes; then every native function we declare with what the engine exports, and, with its source, the types too.
usage: check_switch_bridge.py OURS ENGINE [EDEN_SOURCE]     OURS: classes folder, .jar, .dex or .apk (several with ':'); ENGINE: libyuzu-android.so or an APK with it
Only the Python library is needed."""
import bisect, io, os, re, struct, sys, zipfile
# The engines differ in this, and Switch.java asks which one it has before it uses them
NEWER, OLDER = {'firmwareNeedsNewerKeys'}, {'use_reactive_flushing', 'rescale_hack'}
# In Lemon's source, but left out of the library: the update checker and the online rooms
UNUSED = {('org/yuzu/yuzu_emu/NativeLibrary$UpdateResult', None)} | {(n, '(Ljava/lang/String;)V') for n in ('addAsset', 'setBody', 'setTag', 'setTitle', 'setUrl')} | {('<init>', '()V'), ('onNativeError', '(I)V'), ('onNativeState', '(I)V'), ('onNativeMembers', '([Ljava/lang/String;)V')}
U4 = lambda b, o: struct.unpack_from('<I', b, o)[0]

# ---- our side: {class: {(kind M/F, name, descriptor): access flags}} ----
def read_class(b, out):
    n, = struct.unpack_from('>H', b, 8); p = 10; cp = [None] * n; i = 1
    while i < n:
        t = b[p]
        if t == 1: l, = struct.unpack_from('>H', b, p + 1); cp[i] = b[p + 3:p + 3 + l].decode('utf-8', 'replace'); p += 3 + l
        elif t in (5, 6): p += 9; i += 1
        elif t in (7, 8, 16, 19, 20): cp[i] = struct.unpack_from('>H', b, p + 1)[0]; p += 3
        elif t == 15: p += 4
        else: p += 5
        i += 1
    me = cp[cp[struct.unpack_from('>H', b, p + 2)[0]]]; p += 6; p += 2 + 2 * struct.unpack_from('>H', b, p)[0]; m = out.setdefault(me, {})
    for kind in 'FM':
        c, = struct.unpack_from('>H', b, p); p += 2
        for _ in range(c):
            a, nm, d, at = struct.unpack_from('>4H', b, p); p += 8; m[kind, cp[nm], cp[d]] = a
            for _ in range(at): p += 6 + struct.unpack_from('>I', b, p + 2)[0]
def read_dex(b, out):
    sn, so, tn, to, pn, po, fn, fo, mn, mo, cn, co = struct.unpack_from('<12I', b, 56)
    def leb(p):
        v = s = 0
        while True:
            x = b[p]; p += 1; v |= (x & 127) << s; s += 7
            if x < 128: return v, p
    def text(i): p = U4(b, so + 4 * i); _, p = leb(p); return b[p:b.index(b'\0', p)].decode('utf-8', 'replace')
    ty = lambda i: text(U4(b, to + 4 * i))
    def proto(i):
        _, r, a = struct.unpack_from('<3I', b, po + 12 * i); return '(' + (''.join(ty(struct.unpack_from('<H', b, a + 4 + 2 * k)[0]) for k in range(U4(b, a))) if a else '') + ')' + ty(r)
    for i in range(cn):
        cls, _, _, _, _, _, data, _ = struct.unpack_from('<8I', b, co + 32 * i); m = out.setdefault(ty(cls)[1:-1], {})
        if not data: continue
        n = []; p = data
        for _ in range(4): v, p = leb(p); n.append(v)
        for g, c in enumerate(n):
            x = 0
            for _ in range(c):
                d, p = leb(p); x += d; a, p = leb(p)
                if g < 2: _, t, nm = struct.unpack_from('<HHI', b, fo + 8 * x); m['F', text(nm), ty(t)] = a
                else: _, p = leb(p); _, t, nm = struct.unpack_from('<HHI', b, mo + 8 * x); m['M', text(nm), proto(t)] = a
def classes(paths):
    out = {}
    def take(name, b):
        if name.endswith('.class'): read_class(b, out)
        elif name.endswith('.dex'): read_dex(b, out)
    for p in paths.split(':'):
        if os.path.isdir(p):
            for d, _, fs in os.walk(p):
                for f in fs: take(f, open(os.path.join(d, f), 'rb').read())
        elif p.endswith('.dex'): take(p, open(p, 'rb').read())
        else:
            with zipfile.ZipFile(p) as z:
                for f in z.namelist(): take(f, z.read(f)) if f.endswith(('.class', '.dex')) else None
    return out

# ---- the engine ----
FIND, REF, METHOD, FIELD, SMETHOD, SFIELD = 0x30, 0xA8, 0x108, 0x2F0, 0x388, 0x480; WHAT = {METHOD: ('M', 0), FIELD: ('F', 0), SMETHOD: ('M', 8), SFIELD: ('F', 8)}
class Engine:
    def __init__(self, b):
        self.b = b; assert b[:5] == b'\x7fELF\x02' and struct.unpack_from('<H', b, 18)[0] == 183, 'not an arm64 library'
        off, = struct.unpack_from('<Q', b, 40); n, si = struct.unpack_from('<HH', b, 60); s = [struct.unpack_from('<IIQQQQIIQQ', b, off + 64 * i) for i in range(n)]; nm = s[si][4]
        self.sec = {b[nm + x[0]:b.index(b'\0', nm + x[0])].decode(): x for x in s}; self.load = [(x[3], x[3] + x[5], x[4]) for x in s if x[2] & 2 and x[1] != 8]
        ds, st = self.sec['.dynsym'], self.sec['.dynstr'][4]; self.sym = [struct.unpack_from('<IBBHQQ', b, ds[4] + 24 * i) for i in range(ds[5] // 24)]
        name = lambda x: b[st + x[0]:b.index(b'\0', st + x[0])].decode(); self.exports = {name(x): x[4] for x in self.sym if x[3]}
        # what the loader writes into the tables the code reads its addresses from
        self.slot = {}
        for r in ('.rela.dyn', '.rela.plt'):
            if r in self.sec:
                for a, i, add in struct.iter_unpack('<QQq', b[self.sec[r][4]:self.sec[r][4] + self.sec[r][5]]):
                    if i & 0xffffffff == 1027: self.slot[a] = add
                    elif i & 0xffffffff in (257, 1025, 1026) and self.sym[i >> 32][3]: self.slot[a] = self.sym[i >> 32][4] + add
        h = self.sec['.eh_frame_hdr']; assert b[h[4]:h[4] + 4] == b'\x01\x1b\x03\x3b'; c = U4(b, h[4] + 8); self.starts = [h[3] + struct.unpack_from('<i', b, h[4] + 12 + 8 * i)[0] for i in range(c)]; self.mem = {}
    def at(self, a):
        for lo, hi, off in self.load:
            if lo <= a < hi: return off + a - lo
    def text(self, a):
        o = self.at(a) if isinstance(a, int) else None
        if o is None: return None
        x = self.b[o:self.b.index(b'\0', o)]; return x.decode('latin-1') if 0 < len(x) < 600 and all(31 < c < 127 for c in x) else None
    def small(self, a, k):
        """The first instructions of a function: a step of the linkage table, or a getter that gives back a kept class."""
        o = self.at(a); r = {}
        for i in range(k):
            w = U4(self.b, o + 4 * i); pc = a + 4 * i
            if w & 0x9F000000 == 0x90000000: r[w & 31] = page(w, pc)
            elif w & 0xFFC00000 == 0xF9400000:
                x = r.get(w >> 5 & 31)
                if isinstance(x, int): x += (w >> 10 & 0xFFF) * 8; r[w & 31] = self.slot.get(x, self.mem.get(x))
                else: return None
            elif w & 0xFF800000 == 0x91000000: r[w & 31] = r.get(w & 31)
            elif w == 0xD65F03C0: return ('gives', r.get(0))
            elif w & 0xFFFFFC1F == 0xD61F0000: x = r.get(w >> 5 & 31); return ('goes', x) if isinstance(x, int) else None
            else: return None
    def follow(self, lo, hi, found):
        """Walks one function from top to bottom, keeping only what matters: fixed addresses, and which class a value is."""
        b = self.b; r = {}; stack = {}; o = self.at(lo)
        for pc in range(lo, hi, 4):
            w = U4(b, o + pc - lo); d = w & 31; n = w >> 5 & 31
            if w & 0x9F000000 == 0x90000000: r[d] = page(w, pc)
            elif w & 0x9F000000 == 0x10000000: v = (w >> 5 & 0x7FFFF) << 2 | w >> 29 & 3; r[d] = pc + (v - (1 << 21) if v >> 20 else v)
            elif w & 0xFF800000 == 0x91000000: x = r.get(n) if n != 31 else None; r[d] = x + ((w >> 10 & 0xFFF) << (12 if w >> 22 & 1 else 0)) if isinstance(x, int) else x if isinstance(x, tuple) and x[0] == 'class' and not w >> 10 & 0xFFF else None
            elif w & 0xFFE0FFE0 == 0xAA0003E0: r[d] = r.get(w >> 16 & 31)
            elif w & 0xFFC00000 == 0xF9400000:
                k = (w >> 10 & 0xFFF) * 8; x = r.get(n) if n != 31 else None
                r[d] = stack.get(k) if n == 31 else self.mem[x + k] if isinstance(x, int) and x + k in self.mem else self.slot[x + k] if isinstance(x, int) and x + k in self.slot else ('at', k)
            elif w & 0xFFC00000 == 0xF9000000:
                k = (w >> 10 & 0xFFF) * 8; x = r.get(n) if n != 31 else None; v = r.get(d) if d != 31 else None
                if n == 31: stack[k] = v
                elif isinstance(x, int) and isinstance(v, tuple) and v[0] == 'class': self.mem[x + k] = v
            elif w & 0xFFC00000 in (0xA9000000, 0xA9400000) and n == 31:
                k = w >> 15 & 127; k = (k - 128 if k > 63 else k) * 8
                for i, t in enumerate((d, w >> 10 & 31)):
                    if w >> 22 & 1: r[t] = stack.get(k + 8 * i)
                    else: stack[k + 8 * i] = r.get(t)
            elif w & 0xFFFFFC1F in (0xD63F0000, 0xD61F0000) or w & 0xFC000000 == 0x94000000:
                back = None
                if w >> 26 == 0x25:
                    v = w & 0x3FFFFFF; t = pc + (v - (1 << 26) if v >> 25 else v) * 4; g = self.small(t, 4)
                    if g and g[0] == 'goes': g = self.small(g[1], 4)
                    if g and g[0] == 'gives': back = g[1]
                else:
                    f = r.get(n); f = f[1] if isinstance(f, tuple) and f[0] == 'at' else None
                    if f == FIND and self.text(r.get(1)): back = ('class', self.text(r[1])); found.add((back[1], None, None, 0)) if re.fullmatch(r'[\w/$]+', back[1]) else None
                    elif f == REF: back = r.get(1)
                    elif f in WHAT:
                        nm, sig = self.text(r.get(2)), self.text(r.get(3)); c = r.get(1); kind, st = WHAT[f]
                        if nm and sig and re.fullmatch(r'\(\S*\)\S+' if kind == 'M' else r'\[*(L[^;]+;|[ZBSCIJFD])', sig) and re.fullmatch(r'[\w<>$]+', nm): found.add((c[1] if isinstance(c, tuple) and c[0] == 'class' else '?', kind + nm, sig, st))
                for i in range(19): r.pop(i, None)
                r[0] = back
            elif w >> 26 & 7 != 5 and not (w >> 27 & 1 and not w >> 25 & 1 and (w >> 26 & 1 or not w >> 22 & 3)): r.pop(d, None)        # anything else that writes a register; not jumps, not stores
    def lookups(self):
        t = self.sec['.text']; body = self.b[t[4]:t[4] + t[5]]; hit = set(); ends = self.starts + [t[3] + t[5]]
        for off in (FIND,) + tuple(WHAT):
            v = off // 8 << 10; pat = b'[\\x00-\\xff]' + b'[' + b''.join(b'\\x%02x' % (v >> 8 & 255 | i) for i in range(4)) + b']' + re.escape(bytes([0x40 | v >> 16 & 255])) + b'\xf9'
            for m in re.finditer(b'(?s)' + pat, body):
                if m.start() % 4 == 0: hit.add(bisect.bisect_right(self.starts, t[3] + m.start()) - 1)
        # a class kept by one function is used by another, so everything is walked twice. Only functions that name something Java-like can matter.
        want = [i for i in sorted(hit) if i >= 0]; found = set()
        for i in want: self.follow(ends[i], ends[i + 1], found)
        found = set()
        for i in want: self.follow(ends[i], ends[i + 1], found)
        return found
def page(w, pc): v = (w >> 5 & 0x7FFFF) << 2 | w >> 29 & 3; return (pc & ~0xFFF) + ((v - (1 << 21) if v >> 20 else v) << 12)

# ---- its source ----
CT = {'void': 'V', 'int': 'I', 'jboolean': 'Z', 'jint': 'I', 'jlong': 'J', 'jfloat': 'F', 'jdouble': 'D', 'jshort': 'S', 'jbyte': 'B', 'jstring': 'Ljava/lang/String;', 'jbooleanArray': '[Z', 'jintArray': '[I', 'jdoubleArray': '[D', 'jfloatArray': '[F', 'jbyteArray': '[B', 'jlongArray': '[J', 'jobject': 'L', 'jobjectArray': '[L', 'jclass': 'Ljava/lang/Class;'}
def source_natives(src):
    out = {}; d = src + '/src/android/app/src/main/jni'
    for p, _, fs in os.walk(d):
        for f in fs:
            if f.endswith('.cpp'):
                t = re.sub(r'//[^\n]*|/\*.*?\*/|\[\[\w+\]\]', '', open(os.path.join(p, f), encoding='utf-8', errors='replace').read(), flags=re.S)
                for r, n, a in re.findall(r'(\w+)\s+(?:JNICALL\s+)?(Java_\w+)\s*\(([^)]*)\)\s*\{', t): out[n] = [CT.get(x.replace('const ', '').split()[0], '?') for x in a.split(',')[2:] if x.strip()] + [CT.get(r, '?')]
    return out
def source_lookups(src):
    n = set(); s = r'"((?:[^"\\]|\\.)*)"'
    for top in ('src/common', 'src/android/app/src/main/jni'):
        for p, _, fs in os.walk(src + '/' + top):
            for f in fs:
                if f.endswith(('.cpp', '.h')): 
                    t = open(os.path.join(p, f), encoding='utf-8', errors='replace').read(); n |= {(x, None) for x in re.findall(r'FindClass\(\s*' + s, t)}; n |= {(a, re.sub(r'"\s*"', '', b)) for a, b in re.findall(r'Get(?:Static)?(?:Method|Field)ID\(\s*[^",]+,\s*' + s + r',\s*"((?:[^"]|"\s*")*)"\s*\)', t)}
    return n
def source_settings(src):
    out = {}
    for f in ('src/common/settings.h', 'src/android/app/src/main/jni/android_settings.h'):
        for t, body in re.findall(r'(?:Switchable)?Setting<([\w:]+)[^>]*>\s+\w+\s*\{(.*?)\};', open(src + '/' + f, encoding='utf-8').read(), re.S):
            k = re.findall(r'"(\w+)"', body)
            if t == 'std::string' and len(k) > 1: k = k[-1:]
            if k: out[k[0]] = {'bool': 'Boolean', 'u8': 'Byte', 's8': 'Byte', 'u16': 'Short', 's16': 'Short', 's64': 'Long', 'float': 'Float', 'std::string': 'String'}.get(t, 'Int')
    return out
def parts(d): a, r = d[1:].split(')'); return re.findall(r'\[*(?:L[^;]+;|[ZBSCIJFD])', a) + [r]
def same(ours, c): return ours == c or c in ('L', '[L') and ours.startswith(c)

def misses(ours, want):
    bad = []
    for c, n, sig, st in sorted(want, key=str):
        if c == '?' and st: c = 'org/yuzu/yuzu_emu/NativeLibrary'        # the file functions get the class handed in; it is always this one
        if c == '?' or c.startswith(('java/', 'android/')): continue
        if c not in ours: bad.append(f'no class {c}' + (f' ({n[1:]} {sig})' if n else '')); continue
        if n and ((n[0], n[1:], sig) not in ours[c] or ours[c][n[0], n[1:], sig] & 8 != st): bad.append(f'{c}: no {"static " if st else ""}{n[1:]} {sig}')
    return bad

if __name__ == '__main__':
    ours = classes(sys.argv[1]); e = sys.argv[2]; lemon, two = [x in os.path.basename(e) for x in ('lemon', 'hokkaido')]; src = sys.argv[3] if len(sys.argv) > 3 else None; bad = []
    en = Engine(zipfile.ZipFile(e).read('lib/arm64-v8a/libyuzu-android.so') if zipfile.is_zipfile(e) else open(e, 'rb').read()); want = en.lookups(); loose = {x for x in want if x[0] == '?' and not x[3]}
    mine = [('org/yuzu/yuzu_emu/NativeLibrary',) + x[1:] if x[0] == '?' else x for x in want if x[3] and x[0] == '?' or x[0] != '?' and not x[0].startswith(('java/', 'android/'))]
    if len(mine) < 80: bad.append(f'only {len(mine)} lookups found in the engine: this check no longer understands it')
    bad += misses(ours, want)
    # The check checks itself: take every member away once, and it must be missed.
    blind = 0
    for x in mine:
        o = {c: dict(m) for c, m in ours.items() if c == x[0]}
        if x[1]: o.get(x[0], {}).pop((x[1][0], x[1][1:], x[2]), None)
        else: o.pop(x[0], None)
        if not misses(o, [x]): blind += 1
    if blind: bad.append(f'{blind} lookups would not be missed')
    nat = [(c, n, d) for c, m in ours.items() if c.startswith('org/yuzu/') for (k, n, d), a in m.items() if k == 'M' and a & 0x100]; sn = source_natives(src) if src else {}
    if not nat: bad.append('no native functions declared')
    for c, n, d in nat:
        s = 'Java_' + c.replace('_', '_1').replace('/', '_') + '_' + n.replace('_', '_1')
        if s not in en.exports and n in NEWER and not lemon: continue
        if s not in en.exports: bad.append(f'the engine does not export {n} of {c}')
        elif src and (s not in sn or len(parts(d)) != len(sn[s]) or not all(same(a, b) for a, b in zip(parts(d), sn[s]))): bad.append(f'{c}.{n}: here {d}, engine {sn.get(s)}')
    if src:
        seen = {(x[1][1:], x[2]) for x in want if x[1]} | {(x[0], None) for x in want if not x[1]}
        for n, sig in sorted(source_lookups(src) - seen, key=str): (n, sig) in UNUSED or bad.append(f'the source looks up {n} {sig or ""}, not seen in the library')
        # A setting of the wrong type is written over whatever lies next to it: the engine does not check that either.
        st = source_settings(src); here = os.path.dirname(os.path.dirname(os.path.abspath(__file__))) + '/app/java/com/retsyo/neonbox/'; t = open(here + 'Switch.java', encoding='utf-8').read(); q = open(here + 'SwitchRecipe.java', encoding='utf-8').read(); used = {(k, ty) for ty, k in re.findall(r'NativeConfig\.set(\w+)\("(\w+)"', t)} | {(k, 'Boolean' if '?' not in v and re.search(r'\b(true|false)\b|equals\(', v) else 'Int') for k, v in re.findall(r'[^\w.]set\("(\w+)", ([^;]*);', t)} | {(k, 'Boolean' if v in ('true', 'false') else 'Int') for k, v in re.findall(r'r\.put\("(\w+)", (\w+)', q)}
        for k, ty in sorted(used):
            if k in OLDER and (lemon or two) and k not in st: continue
            if st.get(k) != ty: bad.append(f'setting {k}: set as {ty}, the engine has {st.get(k)}')
        print(f'{len(used)} settings compared')
    print(f'{len(mine)} lookups in {len({x[0] for x in mine})} classes read out of the engine, {len(nat)} native functions compared' + (' with the source' if src else '') + (f'; asked of objects handed in: {", ".join(sorted(x[1][1:] + " " + x[2] for x in loose))}' if loose else '')); print('\n'.join(bad) or 'switch bridge good'); sys.exit(bool(bad))

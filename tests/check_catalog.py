#!/usr/bin/env python3
"""What 1.6A took out must stay out, and nothing may be left lying about: texts, styles or bridge calls without use. Every engine's BIOS list must name files the console knows, and files for different regions must never all be required. Every language of the app must be known everywhere, with every text."""
import json, os, re
app = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app'); rd = lambda *p: open(os.path.join(app, *p), encoding='utf-8').read()
d = json.loads(rd('assets', 'systems.json')); lang = json.loads(rd('assets', 'lang.json')); en = lang['en']; bad = []
hole = lambda t: sorted(re.findall(r'\{\d\}', t))
for l, t in lang.items():
    bad += [f'{l}: no text for {k}' for k in en if not t.get(k, '').strip()] + [f'{l}: {k} is not an English text' for k in t if k not in en] + [f'{l}: {k} has other blanks than the English text' for k in en if k in t and any(hole(x) != hole(en[k]) for x in t[k].split('|'))] + [f'{l}: {k} has several forms, only n_games may (one, few, many)' for k in t if '|' in t[k] and (k != 'n_games' or t[k].count('|') != 2)]
for f in sorted(os.listdir(os.path.join(app, '..', 'scripts', 'lang'))):
    if json.loads(rd('..', 'scripts', 'lang', f)) != lang.get(f[:-5]): bad.append(f'lang.json is older than scripts/lang/{f}: run make-lang.py')
for name, had in (('the engines (Lang.java)', set(re.findall(r'\{"([\w-]+)", "\d', rd('java', 'com', 'retsyo', 'neonbox', 'Lang.java')))), ('the language list (app.js)', set(re.findall(r"\['([a-z]\w(?:-\w+)?)','", rd('assets', 'www', 'app.js').split("const TONGUES=")[-1].split(']]')[0])))):
    bad += [f'{l} is missing in {name}' for l in lang if l not in had] + [f'{l} is in {name} but has no texts' for l in had if l not in lang]
used = set(re.findall(r'''\btr\('(\w+)'[,)]''', rd('assets', 'www', 'app.js'))) | {k for m in re.findall(r"\bsw\('\w+','(\w+)','(\w*)'", rd('assets', 'www', 'app.js')) for k in m if k}; home = os.path.join(app, 'java', 'com', 'retsyo', 'neonbox')
for f in os.listdir(home): used |= set(re.findall(r'\bT\.s\("(\w+)"[,)]', open(os.path.join(home, f), encoding='utf-8').read()))
bad += [f'{k} is used in the app but has no text' for k in sorted(used) if k not in en]
for s in d['systems']:
    known = {b['f']: b.get('for') for b in s.get('bios', [])}
    for c in s.get('cores', []):
        need = c.get('bios', []); every = need + c.get('biosAny', []) + list(c.get('biosRegion', {}).values())
        bad += [f"{s['id']}/{c['id']}: {b} is not in the console's list" for b in every if b not in known]
        if len({known.get(b) for b in need}) > 1: bad.append(f"{s['id']}/{c['id']}: asks for files of several regions at once")
        bad += [f"{s['id']}/{c['id']}: speaks {l}, which the app does not" for l in c.get('lang', {}) if l != 'key' and l not in lang]
for i, keys in {'n3ds': 'pt-BR es it ru ja ko zh-CN', 'dc': 'es it ja', 'saturn': 'es it ja', 'saturnfast': 'es it ja'}.items():
    c = next(c for s in d['systems'] for c in s.get('cores', []) if c['id'] == i); bad += [f'{i}: its console could speak {l}' for l in keys.split() if l not in c.get('lang', {})]
# both Saturn engines refuse to start without a BIOS (libretro.c of YabaSanshiro: "Real bios is REQUIRED"), so neither may look ready without one
for c in next(s for s in d['systems'] if s['id'] == 'saturn')['cores']:
    if not c.get('biosAny') or 'hle' in c: bad.append(f"saturn/{c['id']}: needs a BIOS and does not say so")
# the Switch page of personal builds is written apart, so its texts are looked up here
own = json.loads(rd('..', 'scripts', 'personal-switch.json'))['switch']['set']
for l, t in lang.items(): bad += [f'{l}: no text {k}' for k in ['note_' + own['note']] + [b['label'] for b in own['bios'] if 'label' in b] if k not in t]
# PC games are gone, and no engine is fetched from the net
every = d['systems'] + d['apps']; bad += [f'{i} is back in the catalogue' for i in ('windows', 'gamenative', 'winnative') if any(s['id'] == i for s in every)] + [f"{s['id']}: has a repo to download from" for s in every if 'repo' in s or 'repo' in s.get('app', {})]
bad += [f'{l}: {k} speaks of the PC part' for l, t in lang.items() for k, v in t.items() if re.search(r'windows|winlator|\bwine\b|box64|dxvk|vkd3d|directx|\.exe\b', v, re.I)]
if not {'nsp', 'xci', 'nro'} <= set(next(s for s in d['systems'] if s['id'] == 'switch')['ext']): bad.append('switch: a kind of file is missing in ext')
# every text has someone who shows it. Some are put together from a beginning and a name, and those are matched by their beginning
js = rd('assets', 'www', 'app.js'); css = re.sub(r'/\*.*?\*/', '', rd('assets', 'www', 'app.css'), flags=re.S); page = rd('assets', 'www', 'index.html'); java = ''.join(open(os.path.join(home, f), encoding='utf-8').read() for f in os.listdir(home))
words = set(re.findall(r'\w+', js + java + rd('assets', 'systems.json') + rd('..', 'scripts', 'personal-switch.json'))); made = re.compile(r'(err|note|needs|tab|app|crash|menu)_\w+|class\d|q\d|p_\w+_n|p_(cool|balanced|turbo)|o_\w+_[td]')
bad += [f'{k}: a text that nothing shows' for k in en if k not in words and not made.fullmatch(k)] + [f'{k}: a text of a page or app that is gone' for k in en if k.startswith('tab_') and k[4:] not in words or k.startswith('app_') and k[4:] not in {'open'} | {a['kind'] for a in d['apps']}]
# every class in the styles is on something, and what the menu calls is there to be called
bad += [f'.{c}: a style that nothing wears' for c in sorted(set(re.findall(r'\.([a-zA-Z][\w-]*)', re.sub(r'url\([^)]*\)|"[^"]*"', '', css)))) if not re.search(rf'(?<![\w-]){c}(?![\w-])', js + page)]
bridge = set(re.findall(r'@JavascriptInterface\s+public\s+[\w<>\[\]]+\s+(\w+)', java)); calls = set(re.findall(r'\bNB\.(\w+)\(', js)) | set(re.findall(r"\b(?:ask|began)\('(\w+)'", js)); bad += [f'NB.{c}: the menu calls it, MainActivity.java has no such thing' for c in sorted(calls - bridge)] + [f'NB.{c}: nothing calls it any more' for c in sorted(bridge - calls)]
print('\n'.join(bad) or 'catalogue good'); raise SystemExit(bool(bad))

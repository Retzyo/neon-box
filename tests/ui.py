"""The menu in a browser, with a made-up app behind it. flow.py checks it. Run by itself this takes pictures:  ui.py FOLDER [part of a name ...]"""
import asyncio,json,sys,os,re
from urllib.parse import unquote
from playwright.async_api import async_playwright
H=os.path.dirname(os.path.abspath(__file__)); W=os.path.join(H,'..','app','assets','')
base=json.load(open(W+'systems.json')); cat=base['systems']
# what build-apk.sh makes of the catalogue when the Switch engine goes in
def personal():
    o=json.load(open(os.path.join(H,'..','scripts','personal-switch.json'))); c=json.loads(json.dumps(base))
    for s in c['systems']:
        if s['id'] in o:
            for k in o[s['id']]['drop']: s.pop(k,None)
            s.update(o[s['id']]['set'])
    return c
names={'switch':['Lantern Bay','Cloud Tram Conductor','Moss & Marble: The Quiet Garden of Stone','Tide Chart'],'psx':['Harbor Lights','Iron Lotus Tactics','Moonrail Express'],'snes':['Chronicle of the Tide','Sugar Comet','Vale of Lanterns'],'nes':['Pixel Diver','Brick Alley'],'n64':['Paper Glider 64'],'gba':['Little Orchard','Tiny Tactics Advance','Kite Runner DX'],'dc':['Neon Courier','Rooftop Racers'],'saturn':['Azure Falcon'],'ps2':['Shadow Harbor Chronicles: The Long Night of the Paper Lanterns'],'md':['Turbo Hedge','Star Forge'],'n3ds':['Cloud Garden 3D']}
# invented numbers and versions; the last one is homebrew, which brings neither, nor a picture
SWITCH=[dict(id='0500a11ce0000000',v='1.2.0',up=1,dl=2,a='/covers/lantern'),dict(id='0500a11ce0010000',v='1.0.4',up=1,dl=0,a='/covers/tram'),dict(id='0500a11ce0020000',v='1.0.0',up=0,dl=0,a='/covers/moss'),dict(id='',v='',up=0,dl=0)]
lib=[dict(p=f'/storage/emulated/0/Games/{s}/{n}'+('.x' if s!='switch' else '.nro' if n=='Tide Chart' else '.nsp'),n=n,s=s,z=1) for s,l in names.items() for n in l]
for g,x in zip(lib,SWITCH): g.update(x)
next(g for g in lib if g['n']=='Sugar Comet')['a']='/pictures/comet'
def state(first=False,pads=True,mali=False,lang='en',crash=None,flavor='mine',own=True,keys=True,fw='19.0.1',add=4,left=0,old=0,busy=(),near=None):
    sy={}
    for s in cat:
        if 'cores' in s: sy[s['id']]=dict(core=s['cores'][-1 if s['id'] in('psx','saturn') else 0]['id'],ready=s['id'] not in('saturn','ps3'),cores={c['id']:not c.get('biosAny') for c in s['cores']},bios={b['f']:False for b in s.get('bios',[])})
        else: sy[s['id']]=dict(ready=True,pkg='app.neonboxx',label='Eden',ver='2.0')
    if own: sy['switch']=dict(core='switch',ready=keys,cores={'switch':keys},bios={'prod.keys':keys,'firmware':fw is not None,'title.keys':False})
    st=dict(near=near,device=dict(model='samsung SM-G988U',soc='QTI SM8250',gpu='Mali-G57 MC2' if mali else 'Adreno (TM) 650',ram=11264,tier=1 if mali else 3,android='13',sdk=33,turnip=not mali),settings={} if first else dict(folders=['/storage/emulated/0/Games'],favs=[lib[4]['p']],seen=True,driver='' if mali else '00aa00aa00aa00aa'),access=not first,lang=lang,version='1.6A',pads=[dict(id='abc',name='GameSir-G8 Galileo',brand='GameSir',battery=84,rumble=True,map='',swap=False)] if pads else [],drivers=[dict(id='00aa00aa00aa00aa',name='Turnip T31v2',version='27.0.0-devel',by='Mr. Purple',lib='x.so')] if not mali else [],library=[] if first else lib,systems=sy,old=old,sw=dict(fw=fw or '',add=add,left=left),apps=['moonlight'],busy=list(busy),clash=0,battery=dict(p=76,on=False,h24=True),flavor=dict(id=flavor,name='Neon Box'))
    st['recent']=[] if first else [dict(lib[i],resume=k==0,shot='a/b/auto.png' if k==0 else '',t=int(__import__("time").time()*1000)-(k+1)*90000000) for k,i in enumerate((4,1,9,12,15,2,18))]
    if crash: st['crash']=dict(name='Harbor Lights',sys='psx',core='psxhd',why='crash',trial=True,driver='00aa00aa00aa00aa',vulkan=True)
    return st
# a game's own settings as the app sends them; @ marks one of the app's texts, so that every language shows with its own length. The last one is a setting the menu has never heard of
ONOFF=[['1','@on'],['0','@off']]
AUTO=[['','@o_auto']]; ROWS=[dict(k='docked',n='@o_docked_t',v='0',o=[['0','@o_handheld'],['1','@o_tv']],d='@o_docked_d'),dict(k='accuracy',n='@o_accuracy',v='-1',o=[['-1','@o_auto'],['0','@o_fast'],['1','@o_medium'],['2','@o_high']],d='@o_accuracy_d'),dict(k='async',n='@o_shaders',v='',o=AUTO+[['1','@o_sh_smooth'],['0','@o_sh_exact']],d='@o_async_d'),dict(k='stable',n='@o_stable',v='',o=AUTO+ONOFF[::-1],d='@o_stable_d'),dict(k='motion',n='@o_motion_t',v='1',o=ONOFF,d='@o_motion_d'),dict(k='pin',n='@o_cores',v='1',o=ONOFF,d='@o_pin_d'),dict(k='compat',n='@o_compat_t',v='0',o=ONOFF,d='@o_compat_d'),dict(k='engine',n='@o_engine_t',v='1',o=[['1','@o_eng_new'],['0','@o_eng_old']],d='@o_engine_d'),dict(k='driver',n='@drv',v='',o=[['','@o_auto'],['phone','@drv_phone'],['own','Neon Turnip 26.3.2 r2'],['test','Test Neon Turnip 26.3.3 r3']],d='@o_driver_d'),dict(k='brand_new',n='@o_vsync',v='1',o=ONOFF,d='')]
E='/storage/emulated/0'; DIRS={'':dict(path='',dirs=[dict(n='Phone storage',p=E),dict(n='Memory card 1A2B-3C4D',p='/storage/1A2B-3C4D')]),E:dict(path=E,up='',dirs=[dict(n='Download',p=E+'/Download'),dict(n='emuladores',p=E+'/emuladores')]),E+'/emuladores':dict(path=E+'/emuladores',up=E,dirs=[dict(n=n,p=E+'/emuladores/'+n) for n in('Ps1','Ps2','Saves')])}
MOCK='''window.CALLS=[];window.OPTS={};const _s=window._s=%s,_r=window._r=%s,_d=%s,_t=x=>Array.isArray(x)?x.map(_t):typeof x==='string'&&x[0]==='@'?tr(x.slice(1)):x;const _f={insets:()=>JSON.stringify(window.BARS),state:()=>JSON.stringify(_s),folders:()=>JSON.stringify({list:(S.settings.folders||[]).map((p,i)=>({p,n:12+i,ok:i<1}))}),battery:()=>JSON.stringify(_s.battery||{}),game:(p,s)=>{const o=OPTS[p]||{};return JSON.stringify(Object.assign({secs:4260,quality:-1,opts:o,exists:true},sys(s).cores&&_s.rows!==false&&(s==='switch'||s===_s.rows)?{rows:_r.map(r=>({k:r.k,n:_t(r.n),o:_t(r.o),d:_t(r.d),v:o[r.k]??r.v}))}:{}))},setGame:(p,k,j)=>{if(k==='opts')delete OPTS[p];else if(k.startsWith('opts.'))(OPTS[p]=OPTS[p]||{})[k.slice(5)]=JSON.parse(j)},nearby:()=>{setTimeout(()=>nbEvent('near',_s.near||{keys:'',title:'',fw:''}),0)},dropOld:()=>{_s.busy=['old']},takeNearby:()=>{_s.busy=['files']},exportSaves:()=>{_s.busy=['export']},browse:p=>JSON.stringify(_d[p]||{path:p,up:'',dirs:[]})};window.NB=new Proxy({},{get:(t,k)=>(...a)=>{CALLS.push([k,...a]);return _f[k]?_f[k](...a):undefined}});'''
# pictures as they come: square from a Switch game, tall next to a game, wide from a saved place. All drawn here
def svg(w,h,s): return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}">{s}</svg>'
def sky(*c): return '<defs><linearGradient id="a" x2="0" y2="1">'+''.join(f'<stop offset="{i/(len(c)-1)}" stop-color="{x}"/>' for i,x in enumerate(c))+'</linearGradient></defs><rect width="100%" height="100%" fill="url(#a)"/>'
def word(t,y,size,fill,font='sans-serif'): return f'<text x="50%" y="{y}" text-anchor="middle" font-family="{font}" font-weight="900" font-size="{size}" fill="{fill}">{t}</text>'
PICS={'/covers/lantern':('image/svg+xml',svg(256,256,sky('#24185a','#c2486f','#ffb35c')+'<path d="M0 190h256v66H0z" fill="#1a1238"/>'+''.join(f'<circle cx="{x}" cy="{y}" r="{r}" fill="#ffe9ad"/><path d="M{x} {y+60}v{r*2}" stroke="#ffcf7a" stroke-width="{r/2}" opacity=".5"/>' for x,y,r in((34,150,9),(80,132,13),(131,158,10),(178,128,15),(226,152,9)))+word('LANTERN',58,43,'#fff6dd')+word('BAY',98,43,'#fff6dd'))),
 '/covers/tram':('image/svg+xml',svg(256,256,sky('#5fc3ff','#e8fbff')+''.join(f'<ellipse cx="{x}" cy="{y}" rx="{r}" ry="{r*.45}" fill="#fff"/>' for x,y,r in((40,206,60),(120,226,80),(214,210,64),(196,96,34)))+'<path d="M0 118L256 92" stroke="#1d3c66" stroke-width="3"/><rect x="62" y="122" width="132" height="66" rx="14" fill="#e6392f"/><path d="M76 134h28v24H76zM114 134h28v24h-28zM152 134h28v24h-28z" fill="#fff3d1"/><path d="M128 106v18" stroke="#1d3c66" stroke-width="6"/>'+word('CLOUD TRAM',58,37,'#1d3c66'))),
 '/covers/moss':('image/svg+xml',svg(256,256,sky('#f3ead2','#dfe6c0')+'<ellipse cx="60" cy="262" rx="130" ry="80" fill="#4f7d4b"/><ellipse cx="214" cy="272" rx="120" ry="92" fill="#335b3b"/><circle cx="128" cy="150" r="34" fill="#faf7ee" stroke="#c9c2ae" stroke-width="3"/><path d="M104 184h48l12 40H92z" fill="#faf7ee" stroke="#c9c2ae" stroke-width="3"/>'+word('Moss',50,40,'#2d4a31','serif')+word('&amp; Marble',88,34,'#2d4a31','serif'))),
 '/pictures/comet':('image/svg+xml',svg(400,600,sky('#ff7ac6','#4a2a8c')+'<path d="M60 420L300 130" stroke="#fff" stroke-width="18" opacity=".55"/><circle cx="306" cy="124" r="56" fill="#ffe7f5"/>'+word('SUGAR',500,84,'#fff')+word('COMET',572,84,'#fff'))),
 '/shot/':('image/svg+xml',svg(320,240,sky('#101b3a','#3c4f86')+'<path d="M0 170l60-50 50 40 70-70 60 60 80-44v134H0z" fill="#0c1430"/><path d="M0 206h320v34H0z" fill="#22356b"/><path d="M150 196h18v14h-18z" fill="#ffcf5e"/>'))}
def serving(c):
    async def serve(route):
        u,_,q=route.request.url.split('neonbox.local')[1].partition('?'); a=PICS.get('/shot/' if u.startswith('/shot/') else unquote(q)[2:] if u=='/art' else '')
        if a: return await route.fulfill(content_type=a[0],body=a[1])
        if u=='/systems.json': return await route.fulfill(content_type='application/json',body=c)
        p=W+u[1:] if u=='/lang.json' else W+'www'+u
        await (route.fulfill(path=p) if os.path.isfile(p) else route.fulfill(status=404,body=''))
    return serve
# The phone gives the size of its bars once, as soon as there is a window. That is before the menu has loaded, so nobody hears it.
EARLY='''window.BARS=%s;window.nbEvent&&nbEvent('insets',BARS);'''
async def page(b,w,h,st,scale=2,bars=None):
    c=await b.new_context(viewport=dict(width=w,height=h),device_scale_factor=scale,has_touch=True); g=await c.new_page(); g.errs=[]; g.on('pageerror',lambda e:g.errs.append(str(e))); g.on('console',lambda m:g.errs.append(m.text) if m.type=='error' and '404' not in m.text else None)
    own='cores' in st['systems']['switch']; await g.add_init_script(MOCK%(json.dumps(st),json.dumps(ROWS),json.dumps(DIRS))+EARLY%json.dumps(bars or([0,0,16,32] if w>h else [32,0,16,0]))); await g.route('**/*',serving(json.dumps(personal() if own else base))); await g.goto('https://neonbox.local/index.html'); await g.wait_for_timeout(500); return g

NEAR=dict(keys='/storage/emulated/0/Download/prod.keys',title='',fw='/storage/emulated/0/Download/Firmware.zip')
async def shoot(out,only):
    G="S.library.find(x=>x.s==='switch').p"; down="main.scrollTop=99999"
    # name, what the app says, what to do there
    SHOTS=[('home',{},''),('home-end',{},down),('home-switch',{},"cur(main.querySelectorAll('.recent .cap')[1])"),('home-pad',{},"nbPad('down');nbPad('right')"),('home-first',dict(first=True),''),('menu',{},"openSide('menu')"),('menu-public',dict(own=False),"openSide('menu')"),
     ('switch',{},"go('switch')"),('switch-end',{},"go('switch');"+down),('switch-nokeys',dict(keys=False,fw=None,left=4),"go('switch')"),('switch-near',dict(keys=False,fw=None,near=NEAR),"go('switch')"),('switch-nofw',dict(fw=None,left=3),"go('switch')"),('switch-coming',dict(keys=False,fw=None),"go('switch');nbEvent('progress',{tag:'files',p:42})"),('switch-nogames',dict(add=0),"S.library=S.library.filter(g=>g.s!=='switch');go('switch')"),('switch-open',{},"go('switch');document.querySelectorAll('[data-act=fold]').forEach((e,i)=>i==0&&e.click())"),('switch-tip',{},"go('switch');[...document.querySelectorAll('[data-act=fold]')].at(-1).click();"+down),('switch-pad',{},"document.body.classList.add('pad');go('switch')"),
     ('game',{},f"go('game',{G})"),('game-end',{},f"go('game',{G});"+down),('game-nokeys',dict(keys=False,fw=None),f"go('game',{G})"),('game-other',{},"go('game',S.library.find(x=>x.s==='psx').p)"),('library',{},"A.lib('switch')"),('library-all',{},"A.lib('all')"),
     ('left',dict(old=1234),''),('settings',dict(old=1234),"sheets0();go('about');$('#old').scrollIntoView({block:'center'})"),('settings-busy',dict(old=1234,busy=['old']),"sheets0();go('about');$('#old').scrollIntoView({block:'center'})"),('consoles',{},"go('consoles')"),('phone-end',{},"go('phone');"+down),('switch-public',dict(own=False),"A.console('switch')")]
    os.makedirs(out,exist_ok=True)
    async with async_playwright() as p:
        b=await p.chromium.launch()
        # a real cover has 256 by 256 pixels, and it shows: draw these that way too
        q=await b.new_page(viewport=dict(width=256,height=256))
        for k in list(PICS):
            if k.startswith('/covers/'): await q.set_content('<style>body{margin:0}</style>'+PICS[k][1]); PICS[k]=('image/png',await q.screenshot())
        await q.close()
        for w,h in((360,800),(412,915),(915,412),(1280,800)):
            for n,kw,js in SHOTS:
                if only and not any(o in f'{w}-{n}' for o in only): continue
                g=await page(b,w,h,state(**kw),1.5,[0,48,0,28] if 700<w<1000 else [28,0,48,0]); await g.evaluate(js or '0'); await g.wait_for_timeout(450); await g.screenshot(path=f'{out}/{w}-{n}.png')
                if g.errs: print(w,n,g.errs[:2])
                await g.context.close()
        await b.close()
if __name__=='__main__': asyncio.run(shoot(sys.argv[1],sys.argv[2:]))

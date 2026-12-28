# The purple icon of the test builds. Drawn from scratch: a neon game box over a synthwave floor. No console logos.
# Needs the Michroma font installed (app/assets/www/fonts, converted to ttf).
# To use another picture: python3 make-icon-alpha.py picture.png (square, at least 512 px)
import cairocffi as c, math, os, random, sys
V=(.72,.36,1);P=(1,.30,.83);B=(.36,.78,1)
def tube(x,path,col,wd):
    x.set_line_cap(c.LINE_CAP_ROUND);x.set_line_join(c.LINE_JOIN_ROUND)
    for k,al in((7,.05),(5.2,.08),(3.6,.13),(2.3,.24),(1.0,1.0)): path();x.set_line_width(wd*k);x.set_source_rgba(*col,al);x.stroke()
    path();x.set_line_width(wd*.42);x.set_source_rgba(1,1,1,.94);x.stroke()
def back(x):
    g=c.LinearGradient(0,0,0,66)
    for o,r in((0,(.045,.015,.12)),(.55,(.17,.04,.33)),(1,(.52,.10,.52))): g.add_color_stop_rgb(o,*r)
    x.set_source(g);x.paint();g=c.RadialGradient(50,60,1,50,60,46);g.add_color_stop_rgba(0,1,.45,.85,.55);g.add_color_stop_rgba(1,.6,.1,.8,0);x.set_source(g);x.paint();random.seed(3)
    for i in range(46): x.set_source_rgba(1,.9,1,random.uniform(.2,.85));x.arc(random.uniform(0,100),random.uniform(0,48),random.uniform(.12,.42),0,7);x.fill()
    g=c.LinearGradient(0,64,0,100);g.add_color_stop_rgb(0,.20,.03,.30);g.add_color_stop_rgb(1,.03,.01,.08);x.set_source(g);x.rectangle(0,64,100,36);x.fill()
    for i in range(-16,17): x.move_to(50+i*3.1,64);x.line_to(50+i*19,100);x.set_line_width(.42);x.set_source_rgba(1,.36,.9,.62);x.stroke()
    y=0
    for i in range(9): y=64+i*i*.62;x.move_to(0,y);x.line_to(100,y);x.set_line_width(.3+i*.05);x.set_source_rgba(1,.40,.92,min(.95,.45+i*.08));x.stroke()
def cube(x,cx,cy,k):
    x.save();x.translate(cx,cy);x.scale(k,k);w=22
    F=[(-w,-6),(0,6),(0,31),(-w,19)];R=[(0,6),(w,-6),(w,19),(0,31)];T=[(-w,-6),(0,-18.5),(w,-6),(0,6)]
    def poly(p): x.move_to(*p[0]);[x.line_to(*q) for q in p[1:]];x.close_path()
    for p,a in((F,(.13,.04,.25)),(R,(.09,.025,.19)),(T,(.20,.07,.36))): poly(p);x.set_source_rgba(*a,.95);x.fill()
    L=lambda u,v:(-w+u*w,-6+u*12+v*25);Q=lambda u,v:(u*w,6-u*12+v*25);U=lambda u,v:(-w+u*w+v*w,-6-u*12.5+v*12)
    tube(x,lambda:(poly(T),poly(F),poly(R)),V,1.75)
    def dp():
        a,b,m=.34,.66,.15;pts=[(a,m),(b,m),(b,a),(1-m,a),(1-m,b),(b,b),(b,1-m),(a,1-m),(a,b),(m,b),(m,a),(a,a)];x.move_to(*L(*pts[0]));[x.line_to(*L(*p)) for p in pts[1:]];x.close_path()
    tube(x,dp,P,1.3)
    def bt():
        for a,b in((.31,.66),(.69,.34)):
            for i in range(25): t=i*math.pi/12;q=Q(a+.165*math.cos(t),b+.165*math.sin(t));(x.move_to if i==0 else x.line_to)(*q)
            x.close_path()
    tube(x,bt,B,1.3);x.restore()
def title(x,y,size,mid=50):
    x.select_font_face('Michroma');x.set_font_size(size);t='NEON BOX';e=x.text_extents(t);X=mid-e[2]/2-e[0]
    for d,a in((2.6,.10),(1.7,.16),(.9,.30)): x.move_to(X,y);x.text_path(t);x.set_line_width(d);x.set_source_rgba(1,.35,.95,a);x.stroke()
    x.move_to(X,y);x.text_path(t);g=c.LinearGradient(0,y-size*.75,0,y)
    for o,r in((0,(.86,.95,1)),(.46,(.55,.62,.95)),(.5,(.20,.08,.38)),(.62,(.75,.35,.95)),(1,(1,.93,1))): g.add_color_stop_rgb(o,*r)
    x.set_source(g);x.fill_preserve();x.set_line_width(.28);x.set_source_rgba(1,1,1,.85);x.stroke()
def new(S): s=c.ImageSurface(c.FORMAT_ARGB32,S,S);x=c.Context(s);x.scale(S/100,S/100);return s,x
ROOT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..');F=os.path.join(ROOT,'app/flavors/alpha');M=os.path.join(F,'res/mipmap-xxxhdpi');os.makedirs(M,exist_ok=True)
if len(sys.argv)>1:
    from PIL import Image
    im=Image.open(sys.argv[1]).convert('RGB');n=min(im.size);im=im.crop(((im.width-n)//2,(im.height-n)//2,(im.width+n)//2,(im.height+n)//2))
    im.resize((384,384),Image.LANCZOS).save(F+'/icon.png');im.resize((192,192),Image.LANCZOS).save(M+'/ic_launcher.png');Image.new('RGB',(432,432),im.resize((1,1)).getpixel((0,0))).save(M+'/ic_bg.png');fg=Image.new('RGBA',(432,432));fg.paste(im.resize((300,300),Image.LANCZOS),(66,66));fg.save(M+'/ic_fg.png');sys.exit()
s,x=new(384);back(x);cube(x,50,40,1.18);title(x,92.5,9.6);s.write_to_png(F+'/icon.png')
s,x=new(192);back(x);cube(x,50,44,1.4);s.write_to_png(M+'/ic_launcher.png')
s,x=new(432);back(x);s.write_to_png(M+'/ic_bg.png')
s,x=new(432);cube(x,50,44.6,.98);s.write_to_png(M+'/ic_fg.png')
b=c.ImageSurface(c.FORMAT_ARGB32,640,360);x=c.Context(b);x.scale(6.4,6.4);x.translate(0,-22);back(x);cube(x,21,47,.70);title(x,53,6.9,68.5);b.write_to_png(M+'/banner.png')

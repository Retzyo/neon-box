# Original icon: a small neon box sign in the rain. No console logos.
import cairocffi as c, math, random
def draw(S,safe=1.0,bg=True):
    s=c.ImageSurface(c.FORMAT_ARGB32,S,S);x=c.Context(s);x.scale(S/100,S/100)
    if bg:
        g=c.LinearGradient(0,0,0,100);g.add_color_stop_rgb(0,.02,.09,.11);g.add_color_stop_rgb(.5,.10,.17,.18);g.add_color_stop_rgb(.72,.55,.26,.09);g.add_color_stop_rgb(.735,.05,.09,.10);g.add_color_stop_rgb(1,.015,.05,.06);x.set_source(g);x.paint()
        g=c.RadialGradient(50,72,2,50,72,60);g.add_color_stop_rgba(0,1,.62,.24,.55);g.add_color_stop_rgba(1,1,.5,.1,0);x.set_source(g);x.paint()
        random.seed(7)
        for col,h0 in((.13,34),(.055,24)):
            px=-4
            while px<104:
                w=random.uniform(8,17);h=random.uniform(h0*.4,h0);x.set_source_rgb(col*.7,col*1.15,col*1.25);x.rectangle(px,73.5-h,w,h);x.fill();px+=w+random.uniform(-1,3)
        g=c.LinearGradient(0,73.5,0,100);g.add_color_stop_rgb(0,.05,.10,.11);g.add_color_stop_rgb(1,.01,.04,.05);x.set_source(g);x.rectangle(0,73.5,100,27);x.fill()
        x.set_line_width(.5)
        for i in range(46):
            a,b=random.uniform(0,104),random.uniform(-4,100);l=random.uniform(4,9);x.set_source_rgba(.8,1,.97,random.uniform(.06,.22));x.move_to(a,b);x.line_to(a-l*.16,b+l);x.stroke()
    x.translate(50,48);x.scale(safe,safe)
    w=22;d=12.5
    F=[(-w,-6),(0,6),(0,31),(-w,19)];R=[(0,6),(w,-6),(w,19),(0,31)];T=[(-w,-6),(0,-18.5),(w,-6),(0,6)]
    def poly(p):
        x.move_to(*p[0]);[x.line_to(*q) for q in p[1:]];x.close_path()
    for p,a in((F,(.03,.13,.16)),(R,(.02,.10,.12)),(T,(.05,.17,.20))):
        poly(p);x.set_source_rgba(*a,.96);x.fill()
    def tube(path,col,wd=2.0):
        x.set_line_cap(c.LINE_CAP_ROUND);x.set_line_join(c.LINE_JOIN_ROUND)
        for k,al in((5.2,.07),(3.6,.12),(2.3,.22),(1.0,1.0)):
            path();x.set_line_width(wd*k);x.set_source_rgba(*col,al);x.stroke()
        path();x.set_line_width(wd*.42);x.set_source_rgba(1,1,1,.92);x.stroke()
    ice=(.35,.90,.87);rose=(1,.31,.48);am=(1,.64,.24)
    def outline():
        poly(T);poly(F);poly(R)
    tube(outline,ice,1.7)
    # d-pad on the left face, two buttons on the right face, following the perspective
    def L(u,v):return(-w+u*w, -6+u*12+v*25)
    def Rr(u,v):return(u*w, 6-u*12+v*25)
    def dp():
        a,b=.34,.66;m=.14;pts=[(a,m),(b,m),(b,a),(1-m,a),(1-m,b),(b,b),(b,1-m),(a,1-m),(a,b),(m,b),(m,a),(a,a)]
        x.move_to(*L(*pts[0]));[x.line_to(*L(*p)) for p in pts[1:]];x.close_path()
    tube(dp,rose,1.35)
    def bt():
        for cu,cv in((.31,.66),(.69,.34)):
            for i in range(25):
                t=i*math.pi/12;q=Rr(cu+.17*math.cos(t),cv+.17*math.sin(t));(x.move_to if i==0 else x.line_to)(*q)
            x.close_path()
    tube(bt,am,1.35)
    return s
import os
ROOT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'..','');B=ROOT+'app/';os.makedirs(B+'res/mipmap-xxxhdpi',exist_ok=True);os.makedirs(B+'res/mipmap-anydpi-v26',exist_ok=True)
draw(512,1.32).write_to_png(ROOT+'docs-icon.png');draw(384,1.32).write_to_png(B+'assets/www/icon.png')
draw(192,1.32).write_to_png(B+'res/mipmap-xxxhdpi/ic_launcher.png')
draw(432,.98,False).write_to_png(B+'res/mipmap-xxxhdpi/ic_fg.png')
def only():
    import cairocffi as c
    s=draw(432,.0001,True);s.write_to_png(B+'res/mipmap-xxxhdpi/ic_bg.png')
only()
open(B+'res/mipmap-anydpi-v26/ic_launcher.xml','w').write('<?xml version="1.0" encoding="utf-8"?><adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android"><background android:drawable="@mipmap/ic_bg"/><foreground android:drawable="@mipmap/ic_fg"/><monochrome android:drawable="@mipmap/ic_fg"/></adaptive-icon>')
b=c.ImageSurface(c.FORMAT_ARGB32,640,360);x=c.Context(b);x.set_source_rgb(.027,.086,.10);x.paint();x.set_source_surface(draw(360,1.2),140,0);x.paint();b.write_to_png(B+'res/mipmap-xxxhdpi/banner.png')

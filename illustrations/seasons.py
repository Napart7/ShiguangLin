"""Four original backgrounds. The ground in all four has the same planting coordinates."""
from pathlib import Path
from math import sin,cos,pi
from random import Random
from PIL import Image,ImageDraw,ImageColor
import numpy as np

OUT=Path(__file__).resolve().parents[1]/'res/drawable-nodpi'
W,H,S=1260,840,2
# sky, mist, mountain ridges, tree lines, meadow, ground details, foliage, blossoms
PALETTES={
'spring':('84d6df f7e5d3 fff1da','b7d8c7 86bdb0 5b9e8e 457f77','9acc84 badf8b 77b269',
          '98c66d cfeb8d e1ed95 6fa764','b96078 d97a8a f494a3 ffb7b8 ffdfcf','f97f99 ffa6b7 fff2e5 fffcef ffc858'),
'summer':('456ea4 c08b9c ffd498','987f91 656e87 3d6778 225760','327869 519667 2e745d',
          '5da268 347a62 7eb05d 98c36f','14474c 176055 21795e 4c9757 91bf61','f8cb6c e2ef93 fecbb4 ffe6a1'),
'autumn':('8ab8c5 f8d79c ffe3a9','d3a06d b97959 985646 654541','d7994e f2c469 d99248',
          'be7843 ffd374 e7a443 ffe7a6','993e31 be4c2c e4662b f89e37 ffd269','b85330 fdbd48 f9db86 a7653e'),
'winter':('688dc0 c6dff6 fbe0d3','a0b6d4 7594b3 517797 35577c','9fbed7 e6f2fa c1d9eb',
          'bad4eb fffbfa d3e6f3 c6deed','28506b 336782 578ca2 abccdd ebf7fc','fafcfa fffcf2 c7deec a3c3de')}
def rgb(h):return ImageColor.getrgb('#'+h)
def paint(which):
    spring,summer,autumn,winter=(which==k for k in PALETTES)
    sky,hills,field,grass,leaf,petals=[[rgb(c) for c in s.split()] for s in PALETTES[which]]
    rng=Random(929+list(PALETTES).index(which))
    U=rng.uniform;pick=rng.choice
    sunx,suny=[(817,124),(408,167),(966,126),(332,109)][list(PALETTES).index(which)]
    yy,xx=np.ogrid[:H*S,:W*S];yy=yy/S;xx=xx/S
    def gradient(colors,levels):
        return np.stack([np.interp(yy,levels,[a[j] for a in colors]) for j in range(3)],axis=-1)
    light=np.exp(-((xx-sunx)**2+(yy-suny)**2)/42500)
    arr=gradient(sky,[0,206,303])+light[:,:,None]*[62,36,8]
    im=Image.fromarray(np.clip(arr,0,255).astype('uint8'))
    d=ImageDraw.Draw(im,'RGBA')
    def pt(x,y):return round(x*S),round(y*S)
    def oval(x,y,w,h,c):d.ellipse([pt(x-w,y-h),pt(x+w,y+h)],c)
    def poly(c,*points):d.polygon([pt(*p) for p in points],c)
    def line(c,w,*points):d.line([pt(*p) for p in points],c,max(1,round(w*S)),joint='curve')
    for r,a in [(119,22),(91,42),(72,75),(59,245)]:
        oval(sunx,suny,r,r,(255,250,216,a))
    if summer:
        for _ in range(50):
            x=U(0,W);y=U(0,115)
            oval(x,y,1.4,1.4,(255,243,199,rng.randint(30,185)))
    for x,y,r in [(126,111,.95),(607,66,.72),(1150,147,1.3),(334,186,1.1),(800,150,.64)]:
        if abs(sunx-x)<168:continue
        tone=(255,237,211,142) if summer else (255,253,244,195)
        for a,b,k,h in [(-73,4,38,14),(-36,-8,40,24),(5,-20,36,33),(45,-6,27,19),(72,2,37,11),(0,9,90,13)]:
            oval(x+a*r,y+b*r,k*r,h*r,tone)
        oval(x+108*r,y+24*r,40*r,2.4*r,tone)
    # Behind the meadow are successively closer ridges with a narrow lake in between.
    def ridge(i,x):
        return 205+38*i+(39-4*i)*sin(x/158+1.3*i+2)+19*sin(x/88+i*2.27)+5*sin(x/36+i*4)
    def fir(x,y,r,tone,snow):
        line(tone,.055*r,(x,y),(x,y-r*.7))
        for j in range(3):
            w=r*(.24-.033*j);a=y-r*(.07+j*.24)
            poly(tone,(x-w,a),(x,a-r*.48),(x+w,a),(x,a+r*.025))
            if snow:
                poly((227,243,255,221),(x-.72*w,a-r*.11),(x,a-r*.48),(x+.72*w,a-r*.11),(x+.15*w,a-r*.2),(x-.25*w,a-r*.13))
    for i,c in enumerate(hills):
        points=[(x,ridge(i,x)) for x in range(-6,W+9,4)]
        poly(c,*points,(W,450),(0,450))
        if winter and i==0:
            poly((240,248,255,176),*points,*[(x,y+U(4,14)) for x,y in reversed(points)])
        if i:
            for x,y in points[::2]:
                r=U(10,22)*i
                fir(x,y+10,r,c,winter and i==3)
    lake=(156,209,218) if spring else (211,161,137) if summer else (235,187,127) if autumn else (184,211,229)
    d.rectangle([pt(0,331),pt(W,447)],lake)
    for j in range(99):
        x,y=U(0,W),U(334,417)
        oval(x,y,U(5,32),U(.4,1.8),(255,248,206,161 if abs(x-sunx)<70 else 69))
    for x,y,k in [(479,119,.93),(539,93,.76),(568,131,.55)]:
        if winter:break
        line((*hills[-1],203),3*k,(x-18*k,y-8*k),(x-7*k,y-6*k),(x,y),(x+7*k,y-6*k),(x+18*k,y-8*k))
    for bank,side in [(0,1),(1,-1)]:
        pts=[(x,356+bank*23+28*side*sin((x-120)/236)+9*sin(x/64)) for x in range(-8,W+9,6)]
        poly(field[0 if not bank else 1],*pts,(W,H),(0,H))
    # Broad shallow bands allow each row of planted trees to remain readable.
    base=gradient([field[1],field[2],field[1]],[356,660,920])
    buff=np.asarray(im).copy()
    # Feather the near bank into the meadow below its highest contour.
    band=slice(416*S,485*S)
    weight=np.clip((yy[band]-416)/69,0,1)[:,:,None]
    weight=weight*weight*(3-2*weight)
    buff[band]=buff[band]*(1-weight)+base[band]*weight
    buff[485*S:]=base[485*S:]
    im=Image.fromarray(buff);d=ImageDraw.Draw(im,'RGBA')
    for i in range(8):
        lst=[(x,446+i*57+21*sin(x/197+i*1.32)+7*cos(x/107)) for x in range(-5,W+8,9)]
        poly((*field[i%3],31),*lst,(W,H),(0,H))
    def crown(x,y,r,colors):
        for i in range(4):
            for j in range(13):
                a=j*pi*2/13
                size=U(.24,.48)*r
                rx=(.76-i*.095)*r
                oval(x+sin(a)*rx-i*.045*r,y+cos(a)*rx*.8-i*.137*r,size,size*.92,colors[i])
            oval(x-.035*i*r,y-i*.13*r,r*(.78-.096*i),r*(.67-.085*i),colors[i])
        for j in range(52):
            a=U(0,pi*2);rad=U(.18,.92)*r
            oval(x+cos(a)*rad,y+sin(a)*rad*.79-.23*r,U(.045,.14)*r,U(.03,.086)*r,pick(colors[2:]))
    def tree(x,y,size):
        if winter:
            fir(x,y,size,pick(leaf[:2]),True)
            oval(x,y,size*.21,size*.023,(229,247,255))
            return
        bark=rgb('634347' if spring else '4c4146')
        line(bark,size*.064,(x,y),(x-size*.05,y-size*.38),(x,y-size*.75))
        for j in (-1,1):
            line(bark,size*.024,(x-size*.04,y-size*.26),(x+j*.22*size,y-size*.56))
        crown(x,y-size*.71,size*.32,leaf)
        for j in (-1,1):
            crown(x+j*size*.18,y-.57*size,.211*size,leaf)
    for side in [1,-1]:
        def edge(u):return u if side==1 else W-u
        for off,sz in [(257,78),(195,117),(132,158),(65,202),(-10,259)]:
            tree(edge(off),366+U(-21,5),sz*U(.84,1.24))
    for i in range(1360):
        x=U(-10,W+10);y=U(398,H+15)
        z=(y-300)/500
        tone=pick(grass)
        oval(x,y,U(6,27)*z,U(.85,3.1)*z,(*tone,rng.randint(66,175)))
        if winter:
            if i%5==0:oval(x,y-3,2*z,1.8*z,(255,255,255))
            continue
        if i%2:
            for a in [-1,0,1]:
                poly(tone,(x-2*z,y),(x+(a*9+2)*z,y-U(5,18)*z),(x+2*z,y))
        if autumn and i%4==0:
            angle=U(0,pi);dx=cos(angle)*9*z;dy=sin(angle)*5*z
            poly(pick(petals),(x-dx,y-dy),(x-.6*dy,y+.5*dx),(x+dx,y+dy),(x+.6*dy,y-.5*dx))
        if not autumn and i%7==0:
            c=pick(petals)
            for j in range(5):
                a=pi*j*.4
                oval(x+4*z*sin(a),y+4*z*cos(a),3.4*z,3.4*z,c)
            oval(x,y,2.5*z,2.5*z,(246,170,56))
    # Foreground foliage and framing twigs leave the fifteen tap targets free.
    for side in (1,-1):
        def edge(u):return u if side>0 else W-u
        for x,y,r in [(-4,773,74),(54,799,53),(106,835,49),(162,843,34),(218,861,41)]:
            crown(edge(x),y,r,leaf)
            if winter:oval(edge(x-3),y-.72*r,r*.95,r*.34,(236,248,255))
        if not winter:
            for i in range(38):
                x=U(-15,240);y=H-92+93*x/242+U(-32,22)
                X=edge(x)
                a=U(-2.1,-.91)
                if autumn:
                    q=U(5,13)
                    poly(pick(petals),(X,y),(X-1.25*q,y-1.62*q),(X-.26*q,y-1.31*q),(X+.32*q,y-2.3*q),(X+.67*q,y-1.27*q),(X+1.6*q,y-1.48*q))
                else:
                    line(grass[1],2,(X,y),(X-cos(a)*22,y+28))
                    size=U(3.4,6.2)
                    c=pick(petals)
                    for k in range(5):oval(X+sin(1.257*k)*size,y+cos(1.257*k)*size,size*.74,size*.74,c)
                    oval(X,y,size*.53,size*.55,(255,182,54))
        else:
            for j in range(23):
                X=edge(U(-3,140));y=U(775,832)
                line((121,82,85),2,(X,y+15),(X-4,y-6))
                oval(X-4,y-5,5,6,pick([(212,60,48),(228,93,62)]))
                oval(X-5,y-8,2,2,(255,212,178))
    if spring or autumn:
        for j in range(2):
            path=[(-30,182-j*35),(53,93-j*21),(131,62-j*25),(210,37-j*39),(285,-4-j*64)]
            line((99,64,61),13-4*j,*path)
            for x,y in path:
                crown(x+U(-16,14),y-39,U(46,87),leaf)
    pic=np.asarray(im.resize((W,H),Image.Resampling.LANCZOS))
    grain=np.random.default_rng(38).normal(0,1.97,(H,W,1))
    Image.fromarray(np.clip(pic+grain,0,255).astype('uint8')).save(OUT/('grove_'+which+'.webp'),quality=91,method=6)

if __name__=='__main__':
    for season in PALETTES:paint(season)

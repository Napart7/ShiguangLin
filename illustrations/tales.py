"""Three original trees for the ShiguangLin illustration library. Run with Pillow and NumPy."""
from PIL import Image,ImageDraw,ImageColor,ImageFilter
from math import sin,cos,pi,sqrt,hypot,atan2
from random import Random
from pathlib import Path
import numpy as np
from functools import lru_cache

ROOT=Path(__file__).resolve().parents[1]/'build/illustrations'
S=2; W,H=960,1050
rng=Random(24)
U=rng.uniform; pick=rng.choice
def begin(seed):
    global im,d
    rng.seed(9204+seed)
    im=Image.new('RGBA',(W*S,H*S))
    d=ImageDraw.Draw(im)
@lru_cache(maxsize=10000)
def col(hex):
    if not isinstance(hex,str):return hex
    return ImageColor.getrgb('#'+hex.strip('#'))
def pal(string):return [col(c) for c in string.split()]
def mix(a,b,t):
    return tuple(round(x+(y-x)*t) for x,y in zip(col(a),col(b)))
def p(a):return (round(a[0]*S),round(a[1]*S))
def poly(pts,c):d.polygon([p(a) for a in pts],col(c))
def dot(x,y,r,c,h=None):
    h=h if h!=None else r
    d.ellipse([p((x-r,y-h)),p((x+r,y+h))],col(c))
def line(pts,c,w):
    d.line([p(a) for a in pts],col(c),max(1,round(w*S)),joint='curve')
def box(x,y,w,h,r,c):
    d.rounded_rectangle([p((x,y)),p((x+w,y+h))],r*S,fill=col(c))
def curve(first,*rest,n=21):
    ps=[first]
    for row in rest:
        if len(row)==2:ps.append(row);continue
        a,b=ps[-1]
        l,m,h,k,u,v=row
        for j in range(1,n+1):
            t=j/n;z=1-t
            ps.append((z*z*z*a+3*t*z*z*l+3*t*t*z*h+t**3*u,z*z*z*b+3*t*z*z*m+3*t*t*z*k+t**3*v))
    return ps
def shape(c,*pts):poly(curve(*pts),c)
def ink(c,w,*pts):line(curve(*pts),c,w)
def glow(x,y,r,c,a):
    # Soft light, compactly supported so individual sprites have no rectangular bleed.
    z=int(S*r)
    yy,xx=np.ogrid[-z:z,-z:z]
    aa=np.uint8(np.maximum(0,1-(xx*xx+yy*yy)**.5/z)**2.7*(a*255))
    buf=Image.new('RGBA',(2*z,2*z),col(c));buf.putalpha(Image.fromarray(aa))
    im.alpha_composite(buf,p((x-r,y-r)))
def drop(x,y,l,w,a,c,light=None,bend=0):
    co,si=cos(a),sin(a)
    def pt(u,v):return x+co*l*u-si*w*v,y+si*l*u+co*w*v
    orig=pt(0,0);tip=pt(1,bend)
    pts=curve(orig,(*pt(.18,-1.36),*pt(.69,-1+bend),*tip),(*pt(.67,1.1+bend),*pt(.28,1.30),*orig),n=7)
    poly(pts,c)
    if light:poly(pts[:8]+[pt(.54,bend*.35)],light)
def taper(points,r1,r2,c):
    side=[];side2=[]
    for i,(x,y) in enumerate(points):
        x1,y1=points[max(0,i-1)]
        x2,y2=points[min(len(points)-1,i+1)]
        a=atan2(y2-y1,x2-x1)
        r=r1+(r2-r1)*i/(len(points)-1)
        co,si=cos(a)*r,sin(a)*r
        side.append((x-si,y+co));side2.append((x+si,y-co))
    poly(side+side2[::-1],c)
def wood(colors,start,end,*pts):
    path=curve(*pts);n=len(path)
    def stripe(left,right,c,wobble=0,phase=0):
        sides=[[],[]]
        for i,(x,y) in enumerate(path):
            ax,ay=path[max(i-1,0)];bx,by=path[min(i+1,n-1)]
            a=atan2(by-ay,bx-ax)
            t=i/(n-1);size=(start+(end-start)*t)*(1+.03*sin(t*10))
            for dst,off in zip(sides,[left,right]):
                r=(off+wobble*sin(t*14+phase))*size
                dst.append((x-sin(a)*r,y+cos(a)*r))
        poly(sides[0]+sides[1][::-1],c)
    stripe(-1,1,colors[0])
    stripe(-.98,.49,colors[1],.015)
    stripe(-.95,-.19,colors[2],.028)
    stripe(-.89,-.68,colors[3],.045)
    if start>12:
        stripe(.26,.35,colors[0],.12)
        stripe(-.57,-.48,colors[1],.07,.7)
def flake(x,y,r,c,rot=0,h=1,tips=4,q=.26):
    coords=[]
    for i in range(tips*2):
        a=rot+i*pi/tips
        l=r*(q if i%2 else 1)
        coords.append((x+l*sin(a),y-l*cos(a)*h))
    poly(coords,c)
def glitter(x,y,r,bright='fffbd6',base='f4b560'):
    glow(x,y,r*2.35,base,.52);flake(x,y,r,base,0,1.35)
    flake(x,y,r*.73,bright,0,1.35)
    dot(x,y,r*.12,'ffffff')
def cloud(x,y,w,h,colors,level=0,leafy=True,tag=''):
    # Small overlapping lobes, top-lit, with softly stippled facets.
    def tone(t):return colors[max(0,min(len(colors)-1,t+level))]
    for s,dx,dy,e in [(1,0,0,0),(.91,-.055,-.115,1),(.8,-.105,-.265,2),(.62,-.18,-.405,3)]:
        X=x+dx*w;Y=y+h*dy;ww=w*s;hh=h*s
        dot(X,Y,.98*ww,tone(e),.94*hh)
        for i in range(17):
            a=2*pi*i/17+U(-.15,.15)
            rad=U(.20,.38)
            ox=sin(a)*ww*(1-rad*.57);oy=cos(a)*hh*(1-rad*.47)
            dot(X+ox,Y+oy,rad*ww,tone(e),rad*hh)
    for i in range(43):
        a=U(0,2*pi);rr=sqrt(U(.02,.9));u=sin(a)*rr;v=cos(a)*rr
        X=x+u*w;Y=y+v*h
        n=round(2.6-2*v-.86*u+U(-.75,.63))
        sz=U(.03,.13)*min(w,h)
        if i<13:dot(X,Y,sz*1.84,tone(n),sz*1.17)
        elif i<31 and leafy:
            right=1 if u>0 else -1
            drop(X,Y,sz*2.65,sz*.7,(-.65 if right==1 else -2.55)+U(-.43,.43),tone(n),tone(n+1),-.2)
        else:dot(X,Y,sz*.85,tone(n+1),sz*.72)
    if leafy:
        for i in range(9):
            a=U(-3.05,-.1)
            X=x+cos(a)*w*.87;Y=y+sin(a)*h*.92
            sz=U(.10,.25)*min(w,h)
            j=round(2-cos(a)*1.3-sin(a)*.8)
            drop(X,Y,sz*1.8,sz*.48,a+U(-.65,.65),tone(j),tone(j+1),.2)

def roots(colors,x=480):
    for k in (-1,1):
        for j in range(2):
            taper(curve((x+28*k,912+j*15),(x+35*k,956,x+k*(72+j*4),974,x+(116-j*39)*k,987+j*11)),23,2,colors[0])
            taper(curve((x+20*k,926+j*6),(x+30*k,953,x+k*78,976,x+(107-j*33)*k,985+j*9)),12,1,colors[2])

def grass(colors,flower,center=480,back=False):
    if back:dot(center,987,142,colors[0],19)
    for i in range(50):
        u=U(-139,139)
        if not back and abs(u)<58:continue
        x=center+u;y=U(984,998)+(1-(u/138)**2)*8
        f=U(11,36)*(1.72 if back else 1)
        a=-pi/2+u*.006+U(-.68,.68)
        k=pick([0,1,2] if back else [1,2,3])
        drop(x,y,f,.22*f,a,colors[k],colors[k+1],.18)
    if back:return
    for i in range(12):
        x=center+pick([U(-126,-58),U(58,122)])
        y=U(950,988)
        r=U(3,6.5)
        line([(x,y),(x-2,990)],colors[1],1.7)
        for j in range(5):
            a=j*2*pi/5
            dot(x+r*cos(a),y+r*sin(a),r*.8,flower)
        dot(x,y,r*.72,'f6b042')

def finish(num):
    global im
    im=im.resize((W,H),Image.Resampling.LANCZOS)
    arr=np.array(im)
    arr[:,:,:3]=np.clip(arr[:,:,:3]+np.random.default_rng(num).normal(0,2.7,(H,W,1)),0,255).astype(np.uint8)
    arr[arr[:,:,3]<3]=0
    im=Image.fromarray(arr);print(num,im.getbbox())
    im.save(ROOT/'trees'/f'{num:02}.png',optimize=True)

# Store independent transparent drawings in constant design coordinates. Each new
# layer starts with the same brush and RNG state as the original composition.
layered = False
def cut(name=None, rect=(0,0,960,1050)):
    global im,d
    if not layered:return
    if name:
        x,y,X,Y=rect
        layer=im.crop((x*S,y*S,X*S,Y*S))
        layer=layer.resize((round((X-x)*.5625),round((Y-y)*.5625)),Image.Resampling.LANCZOS)
        layer.save(ROOT.parents[1]/'res/drawable-nodpi'/('dream_'+name+'.webp'),quality=94,method=6)
    im=Image.new('RGBA',(W*S,H*S))
    d=ImageDraw.Draw(im)

def starlaurel():
    begin(10)
    bark=pal("2a2140 443153 6c4565 c18085")
    night=pal("181d47 22275c 2e3875 354f8a 4673a2 64a7b6 9cd9ce efe9ac")
    sky=pal("151e46 202757 303c78 455491 6267a2 8384be a7badd efebcb")
    sea=pal("13213e 193459 21506c 276e86 32969a 67b7ab 92e6c5 e0f6b4")
    gold=pal('bd6e4a e49c55 fac568 ffe694 fff6cd')
    grass(sea[1:],'fff5c9',back=True)
    # Raised crescent in the opening of the boughs.
    glow(614,232,222,'ffcf60',.58)
    shape('ea9243',(674,88),(517,51,409,197,460,342),(508,475,721,495,791,324),(725,385,600,351,570,259),(548,188,595,118,674,88))
    shape('ffce63',(674,88),(523,54,413,195,461,327),(519,474,718,469,791,324),(718,388,583,345,565,244),(555,181,599,118,674,88))
    shape('fff0a2',(665,90),(527,62,428,188,466,303),(499,391,597,415,667,361),(520,301,531,145,665,90))
    ink('fffdda',6,(636,90),(554,90,468,158,464,239))
    for x,y,r in [(530,175,6),(493,254,11),(515,232,5),(545,314,18),(571,338,8),(584,313,4),(619,381,9)]:
        dot(x,y,r,'f7c45c',r*.93)
        dot(x-2,y+1,r*.8,'fbd77d',r*.64)
    for x,y,r in [(709,134,19),(654,216,39),(743,246,13),(785,185,9),(586,242,6),(812,291,16),(671,305,8),(383,84,13),(856,395,12),(104,325,14)]:
        glitter(x,y,r,'fffbea','ffbc42')
    # Shadow canopy behind branches
    for x,y,w,h in [(489,547,231,124),(264,421,140,168),(675,526,130,101),(188,544,100,87)]:
        cloud(x,y,w,h,night,0)
    roots(bark)
    wood(bark,65,17,(477,995),(513,872,405,819,469,726),(553,603,467,583,403,539),(329,489,310,425,328,315))
    for thick,pts in [
        (32,[(451,824),(396,720,276,731,252,586),(242,532,155,505,135,449)]),
        (16,[(349,725),(299,672,201,710,164,580)]),
        (30,[(451,788),(517,737,666,788,726,586),(752,491,830,547,852,445)]),
        (17,[(626,714),(690,672,609,616,673,549)]),
        (14,[(483,690),(502,642,557,685,559,584)]),
        (17,[(362,508),(244,450,234,336,285,217)]),
        (21,[(295,640),(292,553,378,571,370,495)])]:
        wood(bark,thick,3,*pts)
    for pts in [
        [(481,952),(483,866,425,825,485,735),(560,627,488,574,410,544)],
        [(531,755),(624,726,680,731,708,630)],
        [(406,786),(341,721,292,721,269,654)],
        [(475,801),(479,756,541,741,563,721)]]:
        ink('e2a469',3,*pts)
    for dx,dy,r in [(486,951,8),(449,834,13),(482,763,10),(391,767,6),(578,744,9)]:flake(dx,dy,r,'fdd479',.13,1.6)
    cut('moon_back')
    # Stars hanging on fine strands
    for x,y,bottom,r in [(125,523,701,18),(212,529,793,24),(337,547,634,15),(384,577,849,11),(583,481,837,16),(768,449,735,24),(835,410,608,14)]:
        ink('b78357',3,(x,y),(x-8,y+45,x+6,bottom-39,x,bottom))
        ink('ffdf87',1.5,(x-1,y),(x-9,y+45,x+5,bottom-39,x-1,bottom))
        for offset in [32,53,91]:dot(x+1,bottom-offset,4 if offset==53 else 3,'f6c567')
        glow(x,bottom,r*3,'ffbb3b',.55)
        flake(x,bottom,r*1.33,'d9873b',.1,1,5,.53)
        flake(x-1,bottom-2,r*1.14,'ffdc65',.1,1,5,.53)
        flake(x-1,bottom-4,r*.79,'fff6af',.1,1,5,.44)
    cut()
    # Curving sweep of cool foliage
    groups=[(159,486,88,84,night,0),(411,259,76,77,sky,0),(246,302,82,79,night,0),
        (320,189,98,89,sky,0),(434,139,87,75,night,1),(334,248,101,82,sea,0),(239,350,104,84,night,1),
        (190,438,77,84,sky,0),(316,400,119,101,night,0),(365,367,82,87,sea,0),
        (500,541,162,106,night,0),(230,554,107,88,night,0),(137,562,65,60,sea,0),
        (307,507,92,90,sky,0),(383,571,79,72,night,1),
        (720,518,97,102,sea,0),(805,428,89,80,sky,0),(736,458,80,61,night,1),
        (810,493,61,65,night,0),(638,530,98,85,sky,0),(559,574,76,48,sea,0),
        (509,459,116,73,night,1),(397,449,70,71,sky,1),
        (311,542,53,42,sea,1),(681,474,54,51,sea,1)]
    for x,y,w,h,c,k in groups:cloud(x,y,w,h,c,k)
    for x,y,a in [(412,170,-1.9),(196,371,-2.3),(203,550,-2.5),(357,484,-1.2),(655,576,-.47),(772,469,-.6),(437,588,-.74),(506,135,-.8),(306,286,-2.3),(535,527,-1.44),(843,439,-1.8)]:
        for k in [-1,0,1]:
            drop(x,y,U(23,43),U(7,12),a+.57*k,gold[1],gold[3 if k else 4],.26)
    for x,y,w,h,c,k in groups:
        for j in range(12):
            rad=sqrt(U(.02,.89));a=U(0,2*pi)
            X=x+w*rad*sin(a);Y=y+h*rad*cos(a)
            dot(X,Y,U(1.3,3.6),pick(['ffc865','fcebae','cde9ed','ffffff']))
    for x,y,r in [(153,527,11),(237,544,21),(295,481,8),(326,354,14),(405,124,20),(289,182,7),
             (439,466,13),(513,504,8),(635,485,19),(813,411,19),(599,571,11),(363,538,8),(296,575,7),(243,295,11),(357,248,8),
             (694,648,8),(322,797,15),(535,854,10),(167,688,9),(749,312,7),(346,905,8)]:
        glitter(x,y,r)
    grass(sea[1:],'fff2bf')
    for x,y,r in [(362,946,10),(595,914,14),(638,965,6),(553,972,5),(419,918,7)]:glitter(x,y,r)
    if layered:cut('moon_front')
    else:finish(10)

def lantern(x,y,w,top):
    ink('63392e',4,(x,top),(x+3,y-w*.82,x-3,y-w*.76,x,y-w))
    for dy in (1.2,1.45,1.68):
        dot(x,y-w*dy,4,'f9c449')
    glow(x,y,w*2.3,'ffd53c',.82)
    # Fine silk tassel under a banded lantern.
    line([(x,y+w*.8),(x,y+w*1.42)],'9d3420',4)
    for k in range(-3,4):
        ink(pick(['c3331c','d03024','f35420']),3,(x+k*1.2,y+w*1.37),(x+4,y+w*1.77,x+4+k*2,y+w*1.93,x+7+k*2,y+w*2.07))
    dot(x,y+w*1.34,w*.14,'ffbd39')
    box(x-w*.44,y-w*1.14,w*.88,w*.29,4,'773122')
    box(x-w*.43,y+w*.84,w*.86,w*.28,4,'773122')
    for k,c in enumerate(['951e29','e4321e','ff6121','ff9928','ffd354']):
        dot(x-w*.032*k,y-w*.027*k,w*(1-.151*k),c,w*(1.06-.056*k))
    for i in (-.76,-.4,.25,.65):
        ink('e1471f',w*.049,(x+i*w*.46,y-w*.97),(x+i*w*1.69,y-w*.72,x+i*w*1.86,y+w*.55,x+i*w*.46,y+w*.98))
    for j in [-1,1]:
        Y=y+j*w*.961
        box(x-w*.49,Y-w*.066,w*.98,w*.132,2,'fdd055')
    dot(x-w*.27,y-w*.42,w*.089,'fff6a9',w*.20)
    glow(x-w*.08,y,w*1.2,'ffe788',.35)

def window(x,y,r):
    for size,color in [(1.18,'502a2a'),(1.09,'b46530'),(1,'733623'),(.87,'fc9835'),(.70,'ffcf5b'),(.56,'fff09a')]:
        dot(x,y,r*size,color)
    for k in (-1,1):line([(x+k*r*.25,y-r*.82),(x+k*r*.25,y+r*.83)],'8a4023',r*.102)
    line([(x-r*.89,y),(x+r*.89,y)],'8a4023',r*.124)
    glow(x,y,r*1.46,'ffd149',.38)
    box(x-1.21*r,y+r*.84,r*2.42,r*.21,3,'703824')
    box(x-1.18*r,y+r*.81,r*2.35,r*.09,3,'f49d3f')

def treelodge():
    begin(11)
    shade=pal('123838 1c5141 266541 3b7b3e 68993b 93b449 bcd156 e0e880')
    bush=pal('103534 15503e 1f6b45 2b8550 45a153 74bc60 aed55f e0ea79')
    teal=pal('10353a 105145 146651 297d58 4f9960 83b95a b9d951 e7ef86')
    bark=pal('553132 763e2a 9c5d35 c7813d')
    grass(shade[1:],'ffcd64',back=True)
    for item in [(435,461,166,152),(296,351,140,156),(520,333,167,187),(672,374,138,165),(797,473,87,65),(234,489,119,117)]:
        cloud(*item,teal,0)
    # An ancient hollow trunk with buttress roots.
    shape('4e292a',(292,990),(394,941,342,761,366,673),(388,594,410,494,333,366),
          (626,358),(522,603,639,638,603,815),(578,939,657,948,675,984),(572,993),(498,978),(405,993))
    shape('79402d',(333,980),(398,936,343,727,413,609),(446,562,443,497,411,440),(555,512),
          (513,638,605,649,587,818),(577,909,611,957,643,979),(447,970))
    wood(bark,38,20,(529,911),(632,837,525,708,672,648),(792,607,746,482,805,405))
    wood(bark,34,5,(647,663),(748,616,829,672,846,487))
    wood(bark,42,14,(401,786),(399,673,300,721,249,601),(213,514,120,586,115,459))
    wood(bark,26,4,(269,625),(196,607,249,515,214,439))
    wood(bark,21,5,(390,695),(318,597,343,598,323,446))
    wood(bark,16,5,(608,720),(579,605,624,610,612,490))
    wood(bark,47,23,(327,972),(431,921,320,742,437,609),(517,514,441,477,436,356))
    wood(bark,28,10,(596,939),(535,857,659,775,516,626),(461,569,622,439,616,338))
    ink('d99447',5,(374,949),(408,825,363,819,447,726))
    ink('c77537',6,(631,970),(537,907,658,847,557,717))
    for j in range(2):
        wood(bark,28-j*9,2,(391,895),(406,963,315+j*83,981,285+j*74,994+j*8))
        wood(bark,26-j*8,2,(568,884),(574,939,609-j*45,969,678-j*103,988+9*j))
    for x,y,w,top in [(152,549,36,356),(239,701,45,446),(332,518,37,387),(633,575,37,381),(728,676,46,435),(828,551,34,393)]:
        if layered:
            # Preserve the brush sequence without painting the moving lamps.
            for k in range(7):pick([0,1,2])
        else:lantern(x,y,w,top)
    # Arched cedar door with inset luminous sunburst.
    for w,dy,c in [(89,0,'502e25'),(81,-1,'c27b3e'),(72,0,'582b27'),(62,1,'264f43')]:
        x=479;y=870+dy
        dot(x,y,w,c,w*1.18)
        box(x-w,y-1,2*w,970-y,0,c)
    for k in range(-3,4):
        X=x+k*16
        y0=870-sqrt(max(0,62**2-(k*16)**2))*1.10
        box(X-6,y0+3,13,958-y0,4,pick(['336d57','3d7c64','387763','326950']))
        ink('6e9c67',1.55,(X-5,y0+7),(X-3,y0+32,X-7,888,X-4,953))
    window(479,855,29)
    window(481,681,43)
    dot(517,921,9,'50282a')
    dot(516,919,7,'f4b941');dot(514,916,3,'ffef95')
    for j in (0,1,2):
        w=77+18*j
        box(479-w,957+j*16,w*2,18,8,'705142')
        box(479-w,957+j*16,w*2,8,4,'c6945e')
    cut('house_back')
    for x,y,w,h,c,k in [
        (247,299,98,91,bush,0),(595,268,119,117,teal,1),(428,277,160,106,shade,0),
        (255,391,110,103,shade,0),(166,382,99,97,teal,0),(337,393,102,104,bush,0),
        (590,419,163,113,bush,0),(783,386,110,79,bush,0),(500,486,113,101,teal,0),
        (587,456,84,64,shade,1),(415,439,76,75,bush,1),(118,420,53,44,shade,1),
        (769,343,68,73,shade,1),(700,438,88,71,teal,0),(710,254,103,94,bush,1),
        (562,186,136,102,shade,1),(322,232,120,92,shade,2),(414,165,106,85,bush,1),
        (473,275,96,96,bush,1),(217,336,64,63,shade,2),(614,327,85,66,shade,2),
        (300,335,85,69,teal,1),(483,400,89,65,shade,2),(685,305,56,48,bush,2)]:
        cloud(x,y,w,h,c,k)
        for _ in range(7):
            X=x+U(-.52,.52)*w;Y=y+U(-.48,.32)*h
            drop(X,Y,U(9,19),5,U(-2.7,-.55),'f6be54','ffe581')
    for x,y,w,top in [(370,338,30,249),(514,524,40,361),(683,390,31,260),(227,415,24,356)]:
        if layered:
            for k in range(7):pick([0,1,2])
        else:lantern(x,y,w,top)
        for dx in (-1,1):
            drop(x,top+3,32,8,(-.12 if dx>0 else 3.01),bush[1],bush[4])
    for x,y,u in [(173,383,-1),(477,485,-1),(383,403,1),(801,361,1),(572,456,1),(213,332,1),(317,426,-1)]:
        length=U(69,160)
        pts=curve((x,y),(x-u*40,y+40,x+u*53,y+length-64,x+u*24,y+length))
        line(pts,'52783d',3)
        for i,(X,Y) in enumerate(pts[2::2]):
            side=(-1)**i
            drop(X,Y,32-i*2,10-.64*i,(.45 if side>0 else 2.69),pick([bush[3],bush[4]]),pick([bush[6],shade[5]]),.31)
    for x,y in [(162,685),(325,769),(655,778),(572,749),(766,549),(139,596),(372,565),(606,477),(482,598),(787,734),(279,846),(652,850),(303,706)]:
        glow(x,y,28,'ffd74a',.66);dot(x,y,U(3,6),'ffe57a')
    grass(shade[1:],'ffd764')
    for x,y in [(316,974),(342,951),(606,978),(621,943)]:
        box(x-4,y,8,31,3,'efc983')
        dot(x,y,19,'ae3d28',12);dot(x-1,y-3,18,'ec682d',11)
        dot(x-6,y-7,4,'ffe49b');dot(x+7,y-3,3,'ffe49b')
    if layered:
        cut('house_front')
        lantern(480,460,60,460-60)
        cut('lamp',(336,316,624,604))
    else:finish(11)

def cloudwhale():
    begin(12)
    bark=pal('282c56 3e4978 5869a2 91b1d0')
    foam=pal('216394 3292b4 49b5c5 86d9d3 b2efe1 d9f7e9 f8ffed fffffa')
    surf=pal('255188 346fa4 4b9ccc 72c4df abe5ed cdf8ef e5fff9 fffff4')
    ice=pal('325898 4d7bbb 7ea5d9 a6cde7 d3ebf0 e6fff8 fffef1 ffffff')
    reef=pal('173d61 195778 1e8295 2cb2a9 68dbc2 a3f7c9 e1fff2')
    def bubble(x,y,r):
        dot(x,y,r,'53bbc9')
        dot(x-.02*r,y-.06*r,r*.91,'b3edf0')
        dot(x-.03*r,y-.14*r,r*.8,'d7fff9')
        dot(x-.31*r,y-.41*r,r*.21,'fffdf5')
        ink('fffff2',max(.95,.096*r),(x+.2*r,y+.76*r),(x+.55*r,y+.66*r,x+.71*r,y+.51*r,x+.72*r,y+.21*r))
    def gem(x,y,s):
        for w,h,dz,c in [(1.09,1.2,0,'4577ae'),(1,1.12,0,'3ec2d9'),(.8,.98,-.03,'75eee5'),(.52,.79,-.16,'cdfaf6')]:
            drop(x,y-1.76*s*h,3.22*s*h,s*w,pi/2,c,None)
        dot(x-.25*s,y+.48*s,s*.17,'ffffff',s*.35)
    def waterleaf(x,y,a,size):
        drop(x,y,size,size*.26,a,'2386a1','65e8d6',.3)
        drop(x,y,size*.82,size*.18,a+.5,'33aaa5','b2f1c0',.26)
        drop(x,y,size*.77,size*.20,a-.53,'237f9f','45c5ca',-.25)
    grass(reef[1:],'fffedf',back=True)
    for item in [(387,517,190,138),(593,513,201,125),(211,522,119,128),(785,506,115,102)]:
        cloud(*item,surf,0)
    roots(bark)
    wood(bark,63,10,(481,993),(419,849,582,811,489,708),(363,579,580,551,446,424))
    for a,pts in [
        (35,[(468,898),(488,776,309,781,267,654),(233,556,199,650,140,508)]),
        (19,[(354,737),(252,683,381,632,316,552)]),
        (34,[(477,853),(541,768,740,784,730,547)]),
        (20,[(632,748),(731,680,642,671,632,564)]),
        (22,[(707,649),(751,580,806,653,837,479)]),
        (20,[(484,714),(528,703,616,703,563,552)])]:
        wood(bark,a,3,*pts)
    for pts in [[(450,963),(434,849,565,813,480,719)],[(426,815),(387,768,294,756,269,676)],
                [(494,842),(555,768,710,760,722,603)]]:
        ink('81ddd8',4,*pts)
    for x,y,r in [(464,897,9),(495,803,12),(335,757,7),(615,761,7),(456,946,4)]:flake(x,y,r,'c4ffeb',.1,1.57)
    for x,y,b,r in [(132,503,666,12),(207,519,782,20),(337,513,711,10),(361,601,863,11),(565,570,872,13),(609,452,696,16),(757,524,798,17),(829,433,660,13)]:
        ink('388eb8',2.8,(x,y),(x+5,y+80,x-3,b-57,x,b))
        for offset in [37,52,75]:dot(x,b-offset,4 if offset==52 else 3,'75d2dc')
        gem(x,b,r)
    for x,y,w,h,c,k in [
            (181,465,100,104,foam,0),(758,452,116,120,ice,1),(593,409,153,109,foam,0),
            (366,401,165,98,ice,0),(222,428,105,115,surf,1),(685,429,134,91,surf,1)]:
        cloud(x,y,w,h,c,k,False)
    cut('sea_back',(0,224,960,1050))
    # A little humpback leaping above a sea of clouds. Far flipper, flukes, back and throat.
    shape('24548e',(346,350),(333,415,264,430,253,455),(314,471,401,432,421,378))
    cut('far_fin',(238,326,446,478))
    shape('26518d',(675,288),(703,225,636,190,670,113),(725,138,742,167,749,213),
            (778,180,833,188,871,221),(827,252,770,231,735,265),(718,280,710,306,705,315))
    shape('398ed1',(691,259),(702,205,644,183,670,113),(701,165,733,163,740,224),
            (786,199,796,180,871,221),(818,224,758,220,718,259),(697,273))
    shape('77ddee',(669,117),(671,178,726,165,733,218),(726,170,702,158,669,117))
    shape('7cdbf7',(757,212),(790,186,839,201,863,219),(803,194,792,220,757,212))
    cut('flukes',(624,96,888,332))
    shape('28579a',(503,213),(538,208,574,177,604,210),(569,215,583,248,603,263))
    shape('234485',(186,272),(196,164,360,97,487,167),(563,208,619,296,695,242),
          (704,236,726,245,718,270),(681,403,515,454,363,430),(248,412,173,344,186,272))
    shape('2f76bf',(189,269),(199,164,369,104,488,173),(553,212,616,301,698,241),
          (676,305,580,339,506,356),(382,384,219,372,189,296))
    shape('419ed9',(194,269),(220,165,355,118,465,167),(536,199,603,286,668,259),
          (566,318,511,217,420,221),(333,217,246,314,194,269))
    shape('61c7e4',(210,226),(254,157,371,124,458,167),(361,142,266,226,210,226))
    ink('b8eced',5,(246,197),(278,174,338,153,384,158))
    # Pale jaw with individually curved ventral pleats.
    shape('a5d6e8',(186,288),(213,323,271,332,317,294),(351,371,501,403,629,343),
          (568,406,457,450,342,417),(263,402,185,352,186,288))
    shape('fff9da',(187,289),(224,325,273,323,316,293),(353,380,482,391,563,371),
          (390,451,193,373,187,289))
    for x1,y1,x2,y2,x3,y3,x4,y4 in [(206,310,218,345,244,368,268,380),(229,317,235,351,278,388,300,393),
        (251,318,273,365,313,395,355,408),(277,313,320,383,370,406,421,410),
        (300,304,340,384,428,407,473,399),(316,298,360,383,468,400,510,390)]:
        ink('82b6d1',2.8,(x1,y1),(x2,y2,x3,y3,x4,y4))
    ink('223f76',5,(187,284),(212,322,278,330,318,291))
    dot(317,292,4,'173566')
    if not layered:
        dot(347,273,15,'163467',17)
        dot(346,271,11.7,'0c274c',14)
        dot(342,266,5.5,'ffffff');dot(351,277,2.7,'94e4fa')
    ink('254779',4,(331,244),(341,234,352,236,359,241))
    dot(381,302,18,'fa9c96',8);dot(377,300,10,'ffc4ac',4)
    for x,y,r in [(390,249,4),(399,233,6),(412,245,3),(432,207,7),(451,219,4),(478,223,6),(469,244,3),(538,269,4),(552,257,6),(564,269,3),(629,287,4),(659,285,3)]:
        dot(x,y,r,'a4ecf7',r*.76)
    cut('whale',(168,128,736,448))
    # Near pectoral fin.
    shape('203f7b',(412,337),(444,414,494,457,591,443),(549,411,532,327,461,320))
    shape('2b65b3',(408,322),(442,376,490,444,583,439),(542,410,532,321,449,316))
    shape('388bce',(407,316),(477,352,511,428,570,429),(525,385,523,316,462,313))
    shape('6ccde7',(456,318),(492,326,541,395,558,408),(542,374,501,317,456,318))
    cut('fin',(392,300,608,468))
    # A twin spray above the blowhole.
    shape('36a7d4',(354,141),(342,93,302,72,278,81),(255,91,248,60,272,54),
          (310,45,349,80,357,114),(358,55,416,27,439,62),(455,90,425,99,414,81),
          (401,59,373,99,361,141))
    shape('78dceb',(355,132),(342,84,298,64,276,76),(257,84,255,56,279,54),
          (312,51,348,87,355,132))
    shape('86e1eb',(360,124),(362,76,417,29,438,63),(448,77,433,91,421,78),
          (405,54,373,83,360,124))
    ink('dcfcf9',4,(266,66),(276,55,293,58,302,62))
    ink('dcfcf9',4,(394,63),(415,47,430,58,433,65))
    drop(347,78,45,10,-1.7,'4fbed9','93edf0',.01)
    cut('spray',(236,12,464,152))
    for x,y,r in [(248,100,9),(220,116,5),(426,112,8),(385,41,5),(304,102,5),(497,77,19),(572,116,9),
            (159,173,25),(121,240,10),(96,310,17),(838,301,17),(880,258,8),(767,298,7)]:
        if not layered:bubble(x,y,r)
    for x,y,w,h,c,k in [
        (137,522,78,78,surf,1),(253,554,114,80,surf,0),(372,561,113,94,foam,0),
        (492,535,116,85,ice,0),(698,537,124,84,foam,0),(803,462,94,87,surf,1),
        (707,416,81,69,ice,1),(644,484,113,74,surf,1),(438,565,85,80,surf,0),
        (566,583,84,67,foam,1),(241,466,105,75,foam,1),(141,464,65,61,ice,1),
        (315,502,94,66,ice,1),(384,482,78,52,surf,2),(779,510,80,58,foam,1),
        (511,509,92,61,foam,1),(228,500,64,52,surf,1)]:
        cloud(x,y,w,h,c,k,False)
    for x,y,a,l in [(146,498,-2.5,51),(185,541,-1.4,38),(267,541,-.97,58),(344,597,-2.26,48),(385,570,-.73,51),
                (457,594,-2.2,52),(541,570,-.93,47),(626,544,-1.83,52),(728,526,-.84,49),(810,487,-1.14,49)]:
        waterleaf(x,y,a,l)
    for x,y,r in [(184,412,11),(297,577,18),(384,533,16),(463,625,9),(663,457,11),(769,406,17),(817,487,9),
              (590,189,12),(97,725,12),(269,825,7),(700,755,14),(557,910,8)]:
        glitter(x,y,r,'fffce0','ffbd63')
    for x,y,r in [(252,670,10),(161,744,16),(269,858,14),(346,831,6),(838,727,18),(654,850,10),(684,810,21),(603,905,6)]:bubble(x,y,r)
    grass(reef[1:],'ffebcb')
    for x,y,r in [(360,944,16),(582,970,19),(619,943,11)]:
        flake(x,y,r*1.25,'d46049',.21,1,5,.55)
        flake(x,y-2,r*1.16,'ff9860',.21,1,5,.5)
        dot(x,y-3,r*.24,'ffe498')
    if layered:cut('sea_front',(0,300,960,1050))
    else:finish(12)

if __name__=='__main__':
    (ROOT/'trees').mkdir(parents=True,exist_ok=True)
    starlaurel()
    treelodge()
    cloudwhale()
    layered=True
    starlaurel()
    treelodge()
    cloudwhale()

"""Three summer tree illustrations for ShiguangLin. Original gouache-style sprites."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageColor
from math import sin, cos, pi, hypot, atan2, sqrt, radians
from random import Random
from functools import lru_cache
import numpy as np
import sys

DEST = Path(__file__).resolve().parents[1]/'build/illustrations' / 'trees'
S = 3
R = Random(206)
U, pick = R.uniform, R.choice
tau=2*pi

def begin(seed):
    global im, d
    R.seed(seed)
    im = Image.new("RGBA", (960*S, 1050*S))
    d = ImageDraw.Draw(im)

def finish(n):
    img = im.resize((960,1050), Image.Resampling.LANCZOS)
    px = np.asarray(img).copy()
    # A slight, nonuniform tooth like pressed cotton paper.
    rng = np.random.default_rng(624+n)
    grain=rng.normal(0,1.85,(1050,960))
    paper=Image.fromarray(rng.normal(125,5.2,(105,96)).astype('uint8')).resize(img.size,Image.Resampling.BICUBIC)
    grain+=(np.asarray(paper).astype('float64')-125)*.37
    px[:,:,:3]=np.clip(px[:,:,:3]+grain[:,:,None],0,255).astype('uint8')
    px[px[:,:,3]==0,:3]=0
    img=Image.fromarray(px)
    print(n, img.getbbox())
    img.save(DEST/f"{n:02}.png")

def line(pts,c,w=2):
    d.line([(round(x*S),round(y*S)) for x,y in pts],fill=c,width=max(1,round(w*S)),joint='curve')

def polygon(pts,c):
    d.polygon([(round(x*S),round(y*S)) for x,y in pts],fill=c)

def oval(x,y,w,h,c):
    d.ellipse(((x-w)*S,(y-h)*S,(x+w)*S,(y+h)*S),fill=c)

def disk(x,y,r,c):
    oval(x,y,r,r,c)

def offset(pos,angle,length):
    return pos[0]+cos(angle)*length, pos[1]+sin(angle)*length

def blend(a,b,t):
    return tuple(v+(w-v)*t for v,w in zip(a,b))

def quad(a,b,c,t):
    return blend(blend(a,b,t),blend(b,c,t),t)

def arc(a,b,c,count=8):
    return [quad(a,b,c,i/count) for i in range(count+1)]

def bez(a,b,c,d,t):
    return blend(quad(a,b,c,t),quad(b,c,d,t),t)

def bezier(a,b,c,d,n=18):
    return [bez(a,b,c,d,i/n) for i in range(n+1)]

def interpolate(points, n=8):
    pp=[points[0]]+list(points)+[points[-1]]
    out=[]
    for i in range(1,len(pp)-2):
        a,b,c,e=pp[i-1:i+3]
        for j in range(n):
            t=j/n
            out.append(tuple(y+.5*t*((z-x)+t*((2*x-5*y+4*z-w)+t*(3*(y-z)+w-x))) for x,y,z,w in zip(a,b,c,e)))
    return out+[points[-1]]

def ribbon(pts,r1,r2,left=1,right=-1,center=0):
    edgeA=[];edgeB=[]
    n=len(pts)-1
    for i,(x,y) in enumerate(pts):
        x0,y0=pts[max(0,i-1)]; x1,y1=pts[min(n,i+1)]
        dx=x1-x0;dy=y1-y0;k=hypot(dx,dy) or 1
        rad=blend((r1,),(r2,),i/n)[0]
        f=left(i/n) if callable(left) else left
        b=right(i/n) if callable(right) else right
        edgeA.append((x+dy/k*rad*f,y-dx/k*rad*f))
        edgeB.append((x+dy/k*rad*b,y-dx/k*rad*b))
    return edgeA+edgeB[::-1]

def taper(pts,r1,r2,c):
    polygon(ribbon(pts,r1,r2),c)

def pointy(p,q,w,c,hi=None,bend=0,vein=None):
    x,y=p;u,v=q;ang=atan2(v-y,u-x)+pi/2
    mid=offset(blend(p,q,.49),ang,bend)
    a,b=offset(mid,ang,w),offset(mid,ang,-w)
    edge=arc(p,a,q,5)
    polygon(edge+arc(q,b,p,5),c)
    if hi:
        polygon(edge+arc(q,mid,p,4),hi)
    if vein: line(arc(p,mid,q,5)[:5],vein,1.8)

def leaf(x,y,a,L,w,c,hi=None,bend=0,vein=None):
    p=offset((x,y),a,-L*.5);q=offset((x,y),a,L*.5)
    pointy(p,q,w,c,hi,bend,vein)

def twig(points,r,c,end=1):
    pts=interpolate(points)
    taper(pts,r,end,c)
    return pts

BARK=['#503327','#77422a','#a65e35','#d48b4b','#ecad66']
def woody(points,r,end=3,colors=BARK,rugged=True):
    pts=interpolate(points,11)
    taper(pts,r,end,colors[0])
    polygon(ribbon(pts,r,end,1,lambda t:-.53+.15*sin(6*t)),colors[1])
    polygon(ribbon(pts,r,end,.94,lambda t:.02+.16*sin(10*t)),colors[2])
    polygon(ribbon(pts,r,end,.93,lambda t:.63+.12*sin(10*t+2)),colors[3])
    if rugged:
        for _ in range(int(1.5*r)):
            t=U(0,.91)
            e=min(t+U(.015,.16),.999)
            n=len(pts)
            sub=pts[int(t*n):int(e*n)+1]
            if len(sub)<2:continue
            j=U(-.85,.88)
            rad=r*(1-t)+t*end
            col=pick(colors[:2]) if j<0 else pick(colors[1:4])
            polygon(ribbon(sub,rad,r*(1-e)+e*end,j,lambda v:j+.12*sin(v*pi)),col)
    return pts

def flower(x,y,r,petal,light,mid='#ffc747',n=5,anther=False):
    a=U(0,tau)
    for i in range(n):
        j=a+tau*i/n
        cen=offset((x,y),j,.56*r)
        disk(*cen,.5*r,petal)
        disk(cen[0]-.06*r,cen[1]-.13*r,.39*r,light)
        line([(x,y),offset((x,y),j,.57*r)],petal,max(.6,.07*r))
    disk(x,y,r*.31,mid)
    if anther:
        for i in range(6):
            p=offset((x,y),a+i*pi/3,r*.36)
            disk(*p,r*.075,'#ce713d')
    disk(x-r*.09,y-r*.12,r*.13,'#ffeb95')

def ground(kind):
    palette=['#356148','#508244','#87b54d','#bcd75a','#e2e88d']
    if kind==4:palette=['#14684f','#408753','#76b34b','#a9d659','#e3e87c']
    oval(480,990,122,14,palette[0])
    oval(470,987,111,12,palette[2])
    for j in range(4):
        for _ in range(20):
            x=480+U(-119,119); y=981+5*j+U(-3,3)
            k=(abs(x-480)/140)
            l=U(13,36)*(1.22-j*.15)*(.55+k)
            a=-pi/2+U(-.5,.5)+(x-480)/184
            color=pick([0,1,1,2,2,3])
            pointy((x,y),offset((x,y),a,l),l*U(.22,.46),palette[color],palette[color+1],l*U(-.4,.42))
    for x,y,rad in [(400,980,11),(421,984,7),(571,972,10),(552,990,6),(585,983,8)]:
        if kind==4:
            flower(x,y,rad*1.18,'#ea5447','#ff8567')
        elif kind==5:
            flower(x,y,rad,'#f6cc72','#fffce0')
        else:
            leaf(x,y,U(-.8,.7),rad*1.8,rad*.82,'#dc5430','#ff8845')
    for _ in range(19):
        x=480+U(-113,120);y=U(986,1003)
        oval(x,y,U(1,4),U(1,2),pick(palette[2:]))

def frond(points,side,level,width,count):
    hues = ['#0f4e49','#13634f','#247d55','#36954a','#6db448','#9dc949','#c4d856','#e7e782']
    a,b,c,e=points
    ang=atan2(e[1]-a[1],e[0]-a[0])
    pts=bezier(a,b,c,e,35)
    for sign in [-1,1]:
        tlist=np.linspace(.07,.94,count)
        for t in tlist[::-1]:
            t+=U(-.009,.009)
            p=bez(a,b,c,e,t)
            u,v=bez(a,b,c,e,min(1,t+.015))
            slope=atan2(v-p[1],u-p[0])
            factor=(.12+.96*sin(t*pi)**.73)*(1.17-.43*t)
            delta=side*sign*(1.10-.44*t)
            orient=slope+delta
            length=width*(1.09-.09*t)*factor*U(.7,1.1)
            if sign==-1:length*=.76
            q=offset(p,orient,length)
            q=q[0],q[1]+length*(.28 if sign==1 else .09)
            j=level+(1 if sign==-1 else 0)
            if R.random()<.26:j+=1
            if t>.74 and R.random()<.5:j+=1
            j=min(j,5)
            w=(.28*width+.04*length)*(.6+.5*factor)
            bend=-side*sign*length*.32
            pointy(offset(p,slope+side*sign*pi/2,-5),q,w,hues[j],hues[j+1],bend)
            if R.random()<.6:
                pointy(p,blend(p,q,U(.37,.82)),w*.09,hues[j+2],None,bend*.8)
    pointy(pts[-5],offset(e,slope,13),width*.18,hues[level],hues[level+1],4)
    taper(pts,9,1.4,hues[level])
    taper(pts[:-3],4,.5,hues[level+3])

def coconut(x,y,r,rot):
    disk(x,y,r,'#573c2a')
    disk(x-1.8,y-3.6,r*.95,'#854c2d')
    disk(x-r*.18,y-r*.26,r*.69,'#ab6a33')
    start=offset((x,y),rot,r*.87)
    end=offset((x,y),rot+pi,r*.92)
    for j,shade in [(-1,'#663d2a'),(.24,'#df9043'),(1,'#c67f3d')]:
        control=offset((x,y),rot+pi/2,r*j*1.4)
        line(arc(start,control,end,12),shade,2.4)
    for da,dr in [(-.19,.76),(.11,.54),(.37,.78)]:
        p=offset((x,y),rot+da,dr*r)
        disk(*p,.115*r,'#503626')

def palm():
    begin(1964)
    # Bent, annulated trunk
    pts=bezier((482,968),(311,722),(326,492),(448,328),77)
    wood=['#68392d','#89492d','#ac6333','#c88345','#eea454','#ffc977']
    polygon(ribbon(pts,55,24),wood[0])
    for i in range(18):
        t=i/18;s=(i+1)/18
        j=round(t*77);k=round(s*77)
        ps=pts[j:k+1]
        r1=(1-t)*55+t*24;r2=(1-s)*55+s*24
        def pt(ii,side,rad):
            u,v=pts[ii]
            dx=pts[min(77,ii+1)][0]-pts[max(0,ii-1)][0]
            dy=pts[min(77,ii+1)][1]-pts[max(0,ii-1)][1]
            n=hypot(dx,dy)
            return u+side*rad*dy/n,v-side*rad*dx/n
        def top(x):return pt(k,x,r2*1.07)
        def bot(x):return pt(j,x,r1*.91)
        for l,h,c in [(-1,1,0),(-.73,1,1),(-.17,1,2),(.21,1,3),(.7,.96,4)]:
            edge1=arc(top(l),(pts[k][0]-(l+h)*r2*.5,pts[k][1]+11),top(h))
            edge2=arc(bot(h),(pts[j][0]-(l+h)*r1*.5,pts[j][1]+16),bot(l))
            polygon(edge1+edge2,wood[c])
        shoulder=arc(top(-1),(pts[k][0],pts[k][1]+21),top(1),12)
        line(shoulder,wood[0],3.8)
        line([(x,y+4) for x,y in shoulder[7:]],wood[5],2.1)
        for _ in range(4):
            a=U(-.8,.9)
            p=blend(bot(a),top(a),U(.3,.65))
            leaf(*p,-1.4,U(4,10),2.6,wood[pick([0,2,3])])
    polygon([(432,949),(515,949),(548,990),(447,995)],wood[0])
    polygon([(433,949),(502,948),(521,987),(448,994)],wood[2])
    polygon([(433,949),(465,953),(485,992),(448,994)],wood[3])
    for pos in [(473,950),(455,959),(502,967)]:
        pointy(pos,(pos[0]+U(-50,50),995),30,wood[1],wood[2],5)
    origin=(446,326)
    # Far fronds project behind the crown.
    for p,q,e,side,lev,w,n in [
        ((318,272),(103,362),(114,612),-1,0,93,18),
        ((598,309),(724,424),(741,636),1,0,95,19),
        ((398,380),(313,556),(423,683),-1,0,79,15),
        ((552,144),(727,123),(857,210),1,2,74,18),
        ((343,158),(161,123),(96,263),-1,2,79,16),
        ((402,186),(427,95),(537,61),1,3,58,15),
        ((589,265),(819,262),(886,488),1,1,99,18),
        ((321,229),(115,257),(64,474),-1,2,94,18),
        ((405,208),(285,76),(188,104),-1,3,83,15),
    ]:frond((origin,p,q,e),side,lev,w,n)
    # Rich fruit beneath the fronds
    for a in [1.05,1.95,.82,2.35]:
        tj=offset(origin,a,90)
        line([origin,tj],'#b78f44',6)
    for x,y,r,t in [(416,377,37,.81),(473,399,36,1.6),(529,385,32,2.4),(455,350,40,.88),(503,344,29,1),(421,419,31,2.3)]:
        coconut(x,y,r,t)
    for p,q,e,side,lev,w,n in [
        ((319,274),(201,429),(227,653),-1,1,98,20),
        ((555,294),(670,398),(588,619),1,2,90,19),
        ((525,171),(681,220),(808,324),1,3,80,16),
        ((352,194),(222,226),(133,346),-1,3,77,16),
        ((456,193),(532,102),(646,97),1,4,67,17),
    ]:frond((origin,p,q,e),side,lev,w,n)
    for i in range(8):
        a=U(-2.55,-.72)
        pointy((449,332),offset((449,332),a,U(50,97)),U(16,33),'#409741','#90bf3f',U(-24,24))
    ground(4)
    finish(4)

CITRUS=['#103e37','#125343','#186849','#25824c','#49974b','#70ad45','#93bf49','#b7d857','#d6e978']
def cluster(x,y,w,h,level,palette=CITRUS,density=1):
    lev=level
    def hull(cx,cy,ww,hh,color,n):
        oval(cx,cy,ww*.88,hh*.88,color)
        for i in range(n):
            a=tau*i/n
            s=U(.17,.32)
            u,v=cx+ww*.77*cos(a),cy+hh*.77*sin(a)
            oval(u,v,s*ww,s*hh,color)
    hull(x,y,w,h,palette[lev],27)
    hull(x-w*.07,y-h*.16,w*.9,h*.8,palette[lev+1],21)
    hull(x-w*.18,y-h*.37,w*.67,h*.52,palette[lev+2],18)
    for i in range(42):
        a=U(pi*1.02,pi*1.84);k=U(.59,.92)
        c=lev+pick([2,2,3,3,4])
        oval(x+w*k*cos(a),y+h*k*sin(a),U(4,13),U(3,8),palette[c])
    for i in range(int((w+h)*.31*density)):
        a=U(0,tau);k=sqrt(U(.21,1.08))
        u=x+w*k*cos(a);v=y+h*k*sin(a)
        m=max(0,min(4,1+int(-1.4*sin(a)-.72*cos(a))+pick([0,0,1])))
        c=lev+m
        orient=a+U(-.9,.9)
        L=U(19,51)
        leaf(u,v,orient,L,L*U(.42,.7),palette[max(0,c-1)],palette[c],L*U(-.42,.42))
    for i in range(int(w*.14)):
        a=U(0,tau);k=sqrt(U(.03,.91))
        u=x+w*k*cos(a);v=y+h*k*sin(a)
        m=max(0,min(4,1+int(-1.4*sin(a)-.82*cos(a))+pick([1,2])))
        disk(u,v,U(1.6,4.2),palette[lev+m])

def orange(x,y,r):
    disk(x+3,y+5,r*1.08,"#285836")
    oval(x,y,r,r*.98,"#ce521d")
    oval(x-r*.04,y-r*.08,r*.96,r*.88,"#ed7620")
    oval(x-r*.127,y-r*.172,r*.846,r*.786,"#ff9d1e")
    oval(x-r*.22,y-r*.33,r*.645,r*.56,"#ffbb2c")
    oval(x-r*.37,y-r*.43,r*.373,r*.334,"#ffd056")
    oval(x-r*.46,y-r*.54,r*.16,r*.115,"#ffec93")
    for _ in range(20):
        a=U(0,tau);k=U(.39,.86)
        px=x+cos(a)*k*r;py=y+sin(a)*k*r
        disk(px,py,U(.8,1.6),pick(["#f5801c","#ffdc70","#f98a20"]))
    cap=x+U(-.18,.18)*r,y-r*.91
    for j in range(5):
        pointy(cap,offset(cap,tau*j/5,.26*r),r*.15,"#567426")
    tip=cap[0]+U(-.36,.36)*r,cap[1]-.48*r
    line([cap,tip],"#535528",max(3,.105*r))
    for sign in [1,-1]:
        if sign==-1 and R.random()<.58:break
        sign=pick([-1,1]) if sign==1 else -sign0
        sign0=sign
        q=(cap[0]+sign*r*U(.86,1.48),cap[1]+r*U(-.74,.24))
        pointy(cap,q,.72*r,"#206839","#629339",sign*r*U(.18,.52),'#9abc46')

def sprig(x,y,a,length,level):
    b=offset((x,y),a,length)
    line([(x,y),b],CITRUS[level+1],2.7)
    for i in range(4):
        q=blend((x,y),b,i/4)
        A=a+(-.88 if i%2 else .88)
        end=offset(q,A,36)
        pointy(q,end,23,CITRUS[level],CITRUS[level+1],U(-11,11),CITRUS[level+2])
    pointy(b,offset(b,a,28),14,CITRUS[level+1],CITRUS[level+2],6)

def citrus():
    begin(2305)
    # Cool leaves behind the open forks
    for x,y,w,h in [(472,435,308,279),(261,532,151,138),(727,468,129,141),(608,579,184,112),(424,593,175,121)]:
        cluster(x,y,w,h,0,density=.65)
    # Three crooked offshoots and warm stippled bark
    for pts,r in [
        ([(476,817),(397,743),(273,680),(202,581),(176,482)],27),
        ([(341,728),(349,602),(316,527),(283,423)],17),
        ([(479,794),(588,715),(716,671),(790,593),(812,498)],29),
        ([(594,719),(641,644),(642,581),(708,506)],20),
        ([(470,689),(550,579),(566,420),(664,289)],19),
        ([(474,580),(366,420),(237,360)],21),
    ]:woody(pts,r)
    woody([(478,994),(465,894),(474,792),(462,689),(481,562),(425,418),(456,290)],53,11)
    woody([(476,908),(503,958),(552,993)],19,10)
    woody([(467,904),(445,951),(391,990)],19,8)
    for x,y,k in [(257,674,1.15),(682,700,.93),(506,784,.68),(375,738,.76)]:
        sprig(x,y,-.16 if x>460 else -3,39*k,3)
    # Layered, intentionally irregular cloud of foliage
    groups=[
        (217,530,122,110,1),(727,520,127,115,1),(487,548,120,104,1),
        (176,417,91,101,2),(367,482,149,119,2),(640,446,158,139,1),
        (773,408,110,112,2),(299,333,149,126,2),(639,293,169,143,2),
        (501,335,143,125,3),(249,259,98,91,3),(435,192,152,118,3),
        (540,199,115,107,3),(708,283,94,84,3),(167,422,76,67,2),
        (202,538,75,61,2),(530,479,91,74,2),(798,415,68,65,2),
    ]
    for group in groups:cluster(*group)
    fruits = [
        (171,466,31),(240,542,37),(300,588,27),
        (230,303,34),(349,392,40),(398,326,27),(403,189,32),
        (481,512,41),(525,582,30),(503,291,34),(590,202,27),
        (655,368,42),(718,330,29),(768,535,34),(658,574,28),(809,444,29)
    ]
    for x,y,r in fruits:orange(x,y,r)
    for x,y,a in [(140,400,-2.2),(332,266,-1.28),(494,175,-.79),(450,436,-2.4),
                  (586,471,-.27),(725,516,-2.14),(349,533,2.84),(682,248,-1.98),
                  (776,406,-.94),(557,351,-.36),(197,527,.09)]:
        sprig(x,y,a,36,pick([3,4,4]))
    for x,y,r in [(156,366,14),(272,393,12),(308,241,15),(632,241,9),(498,159,12),
                  (552,391,16),(402,478,13),(339,529,12),(695,486,16),(788,364,14),
                  (619,552,12),(213,580,8),(565,264,10),(458,228,12),(266,283,8),
                  (255,475,8),(594,445,11),(368,240,9),(584,154,10)]:
        flower(x,y,r,'#ffe4af','#fffbe3',anther=True)
        if R.random()<.55:flower(x+r*1.4,y+r*.92,r*.62,'#ffe4af','#fffbe3')
    ground(5)
    finish(5)

FERN=['#0f4142','#12534a','#18614a','#237c4f','#4a9143','#76a935','#a5bf41','#cfde52','#e3e578']
RED=['#702535','#a02430','#c02a25','#e33521','#f34b1c','#ff6120','#ff852c','#ffa936','#ffd665']
RUST=['#402633','#6b342c','#994431','#c86d42','#eea965']

def plume(x,y,a,L,c):
    p=(x,y);q=offset(p,a,L)
    if q[1] < 55: q=(q[0],55)
    ctrl=offset(blend(p,q,.5),a+pi/2,U(-.14,.14)*L)
    taper(arc(p,ctrl,q),2.5,.7,FERN[c+1])
    for j in range(1,9):
        t=.102*j
        b=quad(p,ctrl,q,t)
        w=L*(.08+.23*sin(t*pi))
        for side in [1,-1]:
            dest=offset(b,a+side*(1.22-.47*t),w*U(.88,1.12))
            k=min(7,c+pick([0,0,1])+(j>6))
            pointy(b,dest,w*.47,FERN[k],FERN[k+1],w*side*.21)
    pointy(quad(p,ctrl,q,.84),offset(q,a,5),.11*L,FERN[c+1],FERN[c+2],4)

def blossom(x,y,r,lev):
    a=U(-2.2,-.67)
    for i in range(1,6):
        j=a+tau*i/5
        pos=offset((x,y),j,r*.72)
        k=lev+(i==5)
        disk(*offset((x,y),j,r*.73),r*.5,RED[2])
        leaf(*pos,j,r*1.14,r*.94,RED[k],RED[k+1],U(-.24,.24)*r)
        disk(*offset((x,y),j-.16,r*.72),.37*r,RED[k+1])
        disk(*offset((x,y),j+.16,r*.72),.33*r,RED[k+1])
        if i==5:
            pointy((x,y),offset((x,y),j,r*1.11),r*.46,'#ffbe48','#ffe98d')
    disk(x,y,r*.2,RED[1])
    for i in range(4):
        j=a-.75+i*.47
        p=offset((x,y),j,U(.41,.84)*r)
        line([(x,y),p],RED[1],1.1)
        disk(*p,r*.09,'#ffda5c')

def flame_cloud(x,y,w,h,c):
    for i in range(4):
        col=RED[min(c+i,7)]
        cx,cy=x-i*.072*w,y-i*.178*h
        ww,hh=w*(1-i*.16),h*(1-i*.2)
        oval(cx,cy,ww*.91,hh*.87,col)
        for j in range(23):
            a=tau*j/23
            u,v=cx+ww*.79*cos(a),cy+hh*.77*sin(a)
            k=U(.13,.34)
            oval(u,v,k*ww,k*hh,col)
            for _ in range(6):
                dx,dy=U(-1,1),U(-1,1)
                disk(u+dx*k*ww,v+dy*k*hh,U(2,9),col)
    for _ in range(int((w+h)*.42)):
        a,t=U(0,tau),sqrt(U(.1,1.08))
        u=x+w*t*cos(a);v=y+h*t*sin(a)
        k=min(7,c+pick([0,1,1,2,2])+int(max(0,-sin(a)*2.7-cos(a))))
        z=U(3,10)
        for j in range(4):
            disk(*offset((u,v),j*tau/4,z*.45),z*.57,RED[k])
        if R.random()<.27:disk(u,v,z*.28,RED[k+1])

def flame():
    begin(2017)
    # Foliage shaded by the upper bloom.
    for x,y,w,h in [(483,343,285,178),(666,412,190,100),(338,439,189,113),(795,470,96,83),(184,463,103,74),(547,490,152,90)]:
        cluster(x,y,w,h,0,FERN,.57)
    for x,y,a,l in [(206,430,2.41,116),(248,494,1.8,78),(573,487,.92,90),(837,469,.87,86),(662,467,.33,135)]:
        plume(x,y,a,l,2)
    # The twisting forks of a mature royal poinciana.
    for pts,r in [
        ([(440,768),(412,677),(343,597),(274,579),(191,547),(128,447)],37),
        ([(277,579),(239,531),(247,473),(217,375)],15),
        ([(208,558),(136,546),(101,498)],8),
        ([(366,620),(336,544),(295,519),(280,418)],14),
        ([(456,713),(514,666),(581,657),(668,604),(774,580),(824,496)],33),
        ([(628,633),(675,567),(666,506),(754,406)],14),
        ([(752,587),(773,531),(752,460)],14),
        ([(790,556),(848,532),(862,462)],10),
        ([(486,624),(545,560),(631,535),(742,440)],22),
        ([(481,619),(410,516),(306,464),(260,349)],23),
        ([(527,461),(608,371),(673,309)],19),
        ([(461,585),(447,498),(384,448),(359,346)],16),
    ]:woody(pts,r,3,RUST)
    woody([(482,994),(497,897),(450,783),(439,721),(482,607),(508,485),(490,350),(413,237)],61,12,RUST)
    for pts,r in [
        ([(498,837),(498,914),(520,964),(571,993)],16),
        ([(478,895),(451,954),(413,985),(389,991)],23),
        ([(499,962),(480,993),(453,997)],11),
    ]:woody(pts,r,6,RUST)
    for pts,r,col in [
        ([(479,921),(470,853),(431,771),(420,692),(374,624)],6,1),
        ([(481,991),(492,932),(489,870),(452,758),(451,693),(497,556)],11,1),
        ([(407,763),(422,803),(454,879),(445,958)],5,4),
        ([(508,870),(500,820),(476,754),(486,693),(559,659)],8,2),
        ([(479,720),(499,686),(535,668),(619,640)],6,3)
    ]:twig(pts,r,RUST[col],1.2)
    for x,y,a,l in [(663,613,.24,81),(666,603,-.34,73),(375,623,2.93,86),(358,621,2.27,49),(493,707,-.03,58),(170,549,2.85,52)]:
        plume(x,y,a,l,2)
    # A scalloped silhouette, with open gaps between branches.
    for x,y,w,h,c in [(231,329,126,75,1),(363,193,148,97,2),(604,194,159,84,1),(780,324,108,70,1),(680,285,162,86,1)]:
        cluster(x,y,w,h,c,FERN,.6)
    for x,y,a,l in [(751,315,-.86,114),(392,197,-2.23,123),(188,388,3.64,93),(181,413,2.31,113),(556,495,1.76,108),(784,444,.65,106),(650,332,-.14,104),(531,171,-.74,115)]:
        plume(x,y,a,l,3)
    groups=[
        (537,199,156,88,1),(397,146,138,85,2),(574,124,111,65,2),
        (234,253,122,68,2),(641,267,140,84,1),(715,203,91,68,2),
        (386,277,140,85,1),(285,189,88,57,3),
        (147,411,87,70,1),(293,403,114,88,0),(503,370,133,86,0),
        (734,385,125,78,1),(824,401,78,53,2),
        (196,355,112,59,2),(360,353,91,56,2),(482,281,115,84,2),
        (585,422,123,70,1),(653,366,99,65,2),
    ]
    for x,y,w,h,c in groups:
        for _ in range(3):
            a=U(0,tau)
            u,v=x+.57*w*cos(a),y+.55*h*sin(a)
            if 175<u<781:plume(u,v,a,U(49,92),pick([2,3,4]))
        flame_cloud(x,y,w,h,c)
    for x,y,a,l in [(248,334,3.1,87),(240,295,-.81,70),(398,260,-2.15,85),(759,357,-.55,106),
                    (315,438,2.7,104),(305,455,1.8,76),(119,434,1.81,100),(323,355,-.36,66),
                    (488,403,1.7,103),(711,442,.82,92),(657,282,-.11,99),(539,168,-.94,70),
                    (572,313,.87,72),(206,188,-.18,58),(180,423,2.11,75)]:
        plume(x,y,a,l,pick([3,4]))
    for x,y,r in [
        (188,371,23),(119,389,18),(264,418,16),(304,387,13),(314,192,19),(216,257,19),
        (493,239,20),(463,278,14),(385,151,21),(478,109,14),(610,116,17),
        (723,197,17),(658,346,24),(635,371,13),(802,384,17),(843,404,12),
        (599,416,17),(554,439,17),(419,392,22),(389,364,12),(347,328,14),
    ]:blossom(x,y,r,pick([4,5]))
    for x,y,a in [(152,631,2.6),(213,718,.97),(280,757,2.82),(649,752,2.23),(711,703,.68),(758,821,2.75),(316,871,1.06)]:
        leaf(x,y,a,U(15,24),13,RED[3],RED[6],7)
    ground(6)
    finish(6)

if __name__=='__main__':
    palm()
    citrus()
    flame()

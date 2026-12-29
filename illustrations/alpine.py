"""Three mountain trees for the Grove field guide. Draw in world coordinates,
supersample the brush strokes, then apply a whisper of paper grain."""
import math, random, numpy as np
from PIL import Image, ImageDraw, ImageColor, ImageFilter
from pathlib import Path
from math import sin, cos, atan2, pi
from functools import lru_cache

ROOT=Path(__file__).resolve().parents[1]/'build/illustrations'
(ROOT/'trees').mkdir(parents=True,exist_ok=True)
S=3; W,H=960,1050
@lru_cache(None)
def col(c):
    if isinstance(c,str): return ImageColor.getrgb('#'+c if c[0]!='#' else c)
    return c
def tint(c,t):
    return tuple(max(0,min(255,i+int(t))) for i in col(c)[:3])
def start(seed):
    global img,d,rand,U,R
    img=Image.new('RGBA',(W*S,H*S));d=ImageDraw.Draw(img)
    rand=random.Random(seed); U=rand.uniform; R=rand.choice
def pt(x,y): return round(x*S),round(y*S)
def oval(x,y,rx,ry,c):
    d.ellipse([*pt(x-rx,y-ry), *pt(x+rx,y+ry)],col(c))
def poly(P,c):
    d.polygon([pt(x,y) for x,y in P],col(c))
def line(P,c,w):
    d.line([pt(x,y) for x,y in P],col(c),width=max(1,round(S*w)),joint="curve")
def beam(x,y,X,Y,w,c,bend=0):
    a=atan2(Y-y,X-x)
    u,v=-sin(a),cos(a)
    p,q=x*.58+X*.42,y*.58+Y*.42
    poly([(x,y),(p+u*(w+bend),q+v*(w+bend)),(X,Y),(p+u*(bend-w),q+v*(bend-w))],c)
def curve(points,N=12):
    A=[points[0]]+points+[points[-1]]
    B=[]
    for j in range(len(points)-1):
        a,b,c,e=A[j:j+4]
        for k in range(N):
            t=k/N
            B.append(tuple(q+0.5*((r-p)*t+(2*p-5*q+4*r-s)*t*t+(3*(q-r)+s-p)*t*t*t) for p,q,r,s in zip(a,b,c,e)))
    return B+[points[-1]]
def bend(x,y,X,Y,b):
    return [(x,y),((x+X)*.5,(y+Y)*.5+b),(X,Y)]
def ink(P,c,w=1.8): line(curve(P),c,w)
def save(idx):
    im=img.resize((W,H),Image.Resampling.LANCZOS)
    A=np.asarray(im).copy()
    r=np.random.default_rng(194*idx)
    grain=r.normal(0,1.9,(H,W))
    for n,s in [(44,1.55),(140,1.1),(420,1.25)]:
        grain+=np.asarray(Image.fromarray(r.normal(0,s,(n,n)).astype('float32')).resize((W,H),Image.Resampling.BICUBIC))
    A[:,:,:3]=np.clip(A[:,:,:3].astype('float32')+grain[:,:,None],0,255).astype('uint8')
    A[A[:,:,3]==0,:]=0
    print(idx,im.getbbox())
    Image.fromarray(A).save(ROOT/'trees'/('%02d.png'%idx))
def tapered(P,c,s=1.0,of=0):
    p=curve(P)
    q=[];r=[]
    for i,(x,y,w) in enumerate(p):
        a,b,*_=p[max(0,i-1)];A,B,*_=p[min(len(p)-1,i+1)]
        ang=atan2(B-b,A-a)
        u,v=-sin(ang)*w,cos(ang)*w
        q.append((x+u*(s+of),y+v*(s+of)));r.append((x+u*(of-s),y+v*(of-s)))
    poly(q+r[::-1],c)
BARK=['432f32','614037','85513b','ad6944','db9351']
def wood(P,detail=1,b=BARK):
    # New growth faces the sun, the old heart of each branch stays cool.
    tapered(P,b[0])
    tapered(P,b[1],.85,-.13)
    tapered(P,b[2],.66,-.28)
    if detail:
        tapered(P,b[3],.24,-.63)
        Q=curve(P)
        def on(p,side):
            i=max(1,min(len(Q)-2,int((len(Q)-1)*p)))
            x,y,w=Q[i];a,h,_=Q[i-1];A,H,_=Q[i+1]
            ang=atan2(H-h,A-a)
            return x-side*w*sin(ang),y+side*w*cos(ang)
        for i in range(int(detail*12)):
            t=U(.01,.90);L=U(.05,.27)
            side=U(-.92,.8)
            strength=U(.6,1.75)*detail
            tone=R([b[2],b[4],b[4],b[2]]) if side<-.4 else R([b[3],b[1],b[1],b[0]])
            q=[(*on(t+v*L,side+sin(v*pi*2)*.12),w*strength) for v,w in [(0,.1),(.34,1),(.69,.75),(1,.02)]]
            tapered(q,tone)
def stone(x,y,w,h):
    pts=[(-.54,-.15),(-.37,-.72),(-.11,-1),(.25,-.89),(.53,-.26),(.46,0),(-.4,0)]
    P=[(x+i*w,y+j*h) for i,j in pts]
    poly(P,'5b696a')
    poly([P[0],P[1],P[2],P[3],(x+.01*w,y-.33*h),(x-.18*w,y-.15*h)],'92a199')
    poly([P[1],P[2],P[3],(x+.10*w,y-.68*h)],'bec5ac')
    poly([P[5],P[4],P[3],(x+.12*w,y-.4*h)],'455662')
def base(fall=False):
    moss=['585238','927030','b48d27','e5ad37','ffd257'] if fall else ['384d37','587534','7e9e40','a6bc4a','ced867']
    for i in range(30):
        x=U(358,602);y=U(974,996)
        if abs(x-480)<52 and y<988: continue
        oval(x,y,U(9,25),U(5,11),R(moss[:3]))
    for x,y,w,h in [(410,994,72,58),(376,999,53,27),(555,993,44,28)]:stone(x,y,w,h)
    for i in range(51):
        x=U(341,619);y=U(986,1006)
        if abs(x-480)<38 and y<995: continue
        for j in range(4):
            dx=U(-22,22)
            v=U(10,43)*(0.53+0.54*abs(x-480)/146)
            beam(x,y,x+dx,y-v,U(1.7,4.7),R(moss[1:]),U(-3,3))
        if i%4==0:
            beam(x-9,y,x+14,y-7,U(3,6),moss[4])
    for x,y,sc in [(364,961,.85),(386,971,.58),(563,975,.66),(596,949,1),(615,968,.60)]:
        X=x+U(-9,8);ink([(x,y),((x+X)*.5-3,(y+984)*.5),(X,987)],moss[1],2.8)
        for j in range(5):
            a=j*.4*pi
            oval(x+cos(a)*6*sc,y+sin(a)*5*sc,4.6*sc,4.7*sc,'fff2c6' if not fall else 'df6531')
        oval(x,y,4*sc,4*sc,'ffb840')
def fan(x,y,w,h,a,c,density=10):
    u=sin(a);v=-cos(a)
    # Densely textured fan of curled pine needles.
    for k in range(density):
        t=U(-1,1);l=U(.72,1.1)
        dx=w*t;dy=h*l*(1-.36*t*t)
        X=x+dx*cos(a)+dy*u;Y=y+dx*sin(a)+dy*v
        beam(x+dx*.2,y,X,Y,max(1.1,w*U(.065,.16)),tint(c,U(-5,6)),w*t*.09)
PINE=['103b39','14544b','14695c','23806a','389469','60ac65','95c860','c2d873']
def pad(x,y,w,h,lv,tilt=0):
    # low, broad banks with scalloped ridges.
    shadow=PINE[lv]
    a=tilt
    def spot(p,q):return (x+p*w,y+q*h+p*a)
    poly([spot(p,q) for p,q in [(-.96,.19),(-.70,-.52),(-.34,-.73),(.24,-.8),(.7,-.41),(1,.12),(.55,.51),(-.36,.64)]],shadow)
    for i in range(78):
        t=U(-.9,.9)
        X,Y=spot(t,U(.07,.45)*math.sqrt(1-t*t))
        oval(X,Y,U(.07,.16)*w,U(.12,.29)*h,shadow)
    for n in range(int(w*.42)):
        t=U(-.94,.94);X,Y=spot(t,U(.12,.54)*(1-t*t)**.5)
        fan(X,Y,h*U(.12,.26),h*U(.27,.48),t*1.45+U(-.24,.24),PINE[R([lv,lv+1])])
    for p,q,sz,l in [(-.72,-.07,.23,1),(-.17,.09,.45,1),(.50,-.05,.37,1),(.78,.08,.20,1),(.27,-.32,.42,2),(-.46,-.24,.37,2),(-.07,-.59,.36,3)]:
        X,Y=spot(p,q)
        w0=w*sz;h0=h*U(.41,.58)
        oval(X,Y,w0,h0,PINE[lv+l])
        for i in range(int(w0*.58)):
            t=U(-.95,.95)
            ty=U(-.56,.56)*(1-t*t)**.5
            v=lv+l+(1 if ty<-.15 else 0)
            twigX=X+t*w0;twigY=Y+ty*h0
            fan(twigX,twigY,min(w0*.45,h*.26)*U(.68,1.19),h0*U(.40,.76),t*.98+U(-.24,.24),PINE[v],9)
        for i in range(int(w0*.23)):
            t=U(-.83,.86);ty=U(-.36,.72)*math.sqrt(1-t*t)
            fan(X+t*w0,Y+ty*h0,h0*.18,h0*.29,t-.25,PINE[lv+l+1],6)
        for i in range(int(w0*.13)):
            t=U(-.72,.45)
            X0=X+t*w0; Y0=Y-h0*U(.32,.78)
            fan(X0,Y0,h0*.28,h0*.45,t-.25,PINE[lv+l+2],5)
def pine():
    start(699)
    pad(523,443,153,67,0,3)
    pad(335,314,143,73,0,-3)
    pad(635,617,157,63,0,0)
    pad(205,614,141,68,0,-6)
    wood([(414,793,24),(331,701,20),(278,665,16),(166,647,11),(110,596,2)])
    wood([(291,668,11),(227,609,9),(214,536,4)])
    wood([(469,529,16),(396,475,18),(326,419,15),(244,392,10),(193,341,1)])
    wood([(337,427,10),(316,379,9),(327,315,1)])
    wood([(491,530,21),(546,476,14),(674,432,8),(753,356,2)])
    wood([(510,507,9),(578,424,7),(583,386,2)])
    wood([(464,243,14),(558,263,16),(672,231,9),(736,165,3)])
    wood([(400,372,17),(383,298,13),(313,227,9),(234,196,6),(216,188,1)])
    wood([(477,988,64),(458,875,49),(363,728,47),(402,639,46),(489,545,35),(419,420,26),(397,347,21),(474,232,19),(451,176,10),(412,114,4)],4)
    for a in [[(435,945,23),(402,967,13),(335,986,1)],[(503,948,28),(527,972,18),(600,991,1)],[(447,945,28),(429,974,19),(375,993,2)]]:wood(a,1)
    wood([(477,911,16),(492,842,9),(483,812,2)])
    wood([(364,707,33),(412,648,32),(463,604,27),(566,566,22),(654,577,18),(772,517,12),(859,503,6),(895,437,1)],2)
    wood([(716,543,6),(750,480,9),(713,434,1)])
    wood([(589,570,16),(636,507,12),(641,423,2)])
    wood([(515,590,11),(563,637,8),(620,650,7),(691,574,2)])
    wood([(437,417,12),(429,378,9),(480,305,5),(557,276,2)])
    for x,y,k in [(452,848,1.2),(401,690,.9),(469,520,.67),(429,283,.58)]:
        for j,c in [(1,'422f32'),(.82,'cf8251'),(.57,'785042'),(.34,'4a3433')]:
            oval(x+k*j*3,y,11*j*k,18*j*k,c)
    pad(182,587,127,59,1,-16)
    pad(269,554,102,64,0,9)
    pad(228,342,118,57,1,13)
    pad(381,301,128,68,1,-8)
    pad(643,336,173,62,1,-11)
    pad(327,200,158,70,1,2)
    pad(617,175,155,57,1,11)
    pad(459,152,163,82,2,-4)
    pad(817,459,93,50,1,-9)
    pad(602,489,130,63,0,6)
    pad(729,442,131,63,1,-6)
    pad(563,443,110,67,1,8)
    base();save(7)

LARCH=['95412b','b24c23','c86322','df7823','ee9022','ffa91f','ffc527','ffdc4f','ffe989','fff4ba']
def tuft(x,y,sz,lev,ang):
    # arch upward like a small fountain of light
    for k in range(13):
        a=U(-1.16,1.16)+ang
        h=sz*U(.62,1.29)
        X=x+sin(a)*h*.82;Y=y-cos(a)*h
        c=LARCH[min(9,lev+R([0,0,0,1]))]
        beam(x,y,X,Y,h*U(.053,.16),tint(c,U(-4,4)),U(-.09,.09)*h)
def tufted_bough(x,y,w,delta,sz,lev,sgn,top=False):
    p=curve([(x,y,sz*.15),(x+sgn*w*.25,y+delta*.54,sz*.106),(x+sgn*w*.68,y+delta*.94,sz*.07),(x+sgn*w,y+delta-sz*.38,.6)],13)
    tapered(p[::3],LARCH[max(0,lev-2)])
    # quiet shade behind the fine twigs
    edge=[];under=[]
    for k,(X,Y,_) in enumerate(p):
        q=k/len(p)
        z=sz*(.68+.23*sin(q*pi)-.55*q**4)
        edge.append((X,Y-z*U(.34,.91)))
        under.append((X,Y+z*U(.27,.64)))
    poly(edge+under[::-1],LARCH[lev])
    for i in range(max(5,int(w/sz*4.4))):
        k=R(range(3,len(p)))
        X,Y,_=p[k];q=k/len(p)
        z=sz*(1-.57*q**3)*U(.75,1.12)
        dx=z*U(.14,.53)*sgn
        Q=[(X-sgn*2,Y-z*.13),(X+dx,Y+z*.5),(X+dx*1.36,Y+z*1.18)]
        ink(Q,LARCH[lev],3)
        for j in range(4):
            t=.25*j
            tuft(X+dx*1.27*t,Y+z*1.15*t,z*U(.37,.71),lev+R([0,0,1]),sgn*U(1.23,2.11))
    for k in range(26):
        X,Y,_=p[int(k/26*len(p))]
        q=k/26;v=lev+1
        z=sz*U(.47,.72)*(1-.33*q**4)
        tuft(X,Y+z*U(-.64,.48),z,v,sgn*U(.18,1.19))
    for k in range(0,len(p),3):
        X,Y,_=p[k];q=k/len(p)
        z=sz*U(.44,.79)*(1-.33*q**3)
        h=1+.25*sin(q*4*pi)
        dx=sgn*U(.14,.52)*z
        v=lev+2
        tuft(X,Y-z*.13,h*z,v,sgn*.38)
        tuft(X+dx,Y-z*h*.61,h*z*.78,v+1,sgn*U(-.15,.65))
        if U(0,1)<.58:tuft(X+dx*.70,Y-z*h*.89,h*z*.59,v+2,sgn*U(-.15,.65))
def cone(x,y,s,ang):
    for i in range(5):
        for j in range(3-i%2):
            h=i*7;k=(j-1+.5*(i%2))*7*(1-i*.072)
            X=x+(h*sin(ang)+k*cos(ang))*s;Y=y+(h*cos(ang)-k*sin(ang))*s
            oval(X,Y,6*s,7*s,'713627')
            oval(X-s,Y+s*2,4.6*s,4*s,R(['b35c29','df7b2d','d58b3d']))
def larch():
    start(126)
    for j,(Y,W) in enumerate([(666,316),(570,292),(470,258),(372,222),(278,166),(193,114),(121,69)]):
        for s in [-1,1]:
            tufted_bough(477,Y+U(-13,13),W*U(.72,1),W*U(.22,.44),max(25,58-j*5),1+int(j/4),s)
    wood([(475,992,38),(469,871,33),(488,713,26),(465,577,21),(477,426,19),(470,303,13),(488,165,7),(494,73,1)],2)
    for s in [-1,1]: wood([(472,925,20),(475+s*28,969,17),(475+s*88,998,2)],1)
    # Randomly offset tiers respect a carefully composed silhouette.
    levels=[(722,340,71,60),(615,327,94,60),(538,273,85,57),(454,295,72,53),(388,234,79,50),(322,221,65,47),(258,161,62,45),(202,149,47,41),(157,101,33,39),(111,74,41,31),(86,41,29,24)]
    for j,(y,w,dy,z) in enumerate(levels):
        for s in [1,-1]:
            W=w*U(.83,1.055);X=475+(8 if y>630 else -4)
            Y=y+U(-14,8)
            vert=dy*U(.88,1.1)
            wood([(X,Y,z*.237),(X+s*.25*W,Y+vert*.52,z*.154),(X+s*.65*W,Y+vert,z*.11),(X+s*W,Y+vert*.8,.7)],0)
            for f in [.4,.64,.89]:
                L=U(.2,.38)*W
                tufted_bough(X+s*f*W,Y+vert*min(.89,1.26*f)-9,L,vert*U(-.35,.6),z*U(.58,.9),2+(1 if s<0 else 0)+R([0,0,1]),s)
            if j<7:
                xx=X+s*.73*W;yy=Y+vert+z*1.02
                if (j*3+s)%5 in [0,2,3]:
                    for xx0 in [xx,xx+s*22]:
                        ink([(xx0+2,yy-27),(xx0+7,yy-9),(xx0,yy)],'924529',2)
                        cone(xx0,yy,U(.58,.84),U(-.43,.36))
        s=R([-1,1])
        tufted_bough(477,y-6,w*U(.28,.51),dy*.53,z*.78,3+int(j/6),s)
    tuft(490,114,48,6,0)
    tuft(492,86,25,7,-.1)
    for i in range(63):
        a=U(0,1);x=470+R([-1,1])*U(214+110*a,265+161*a);y=348+569*a
        for k in range(2):
            X=x+U(-13,13);Y=y+U(-23,23)
            beam(X,Y,X+U(6,21),Y+U(-14,9),U(1.3,3.1),LARCH[R([3,4,5,6,7])])
    tufted_bough(463,515,134,48,42,4,-1)
    tufted_bough(460,661,111,43,50,3,-1)
    tufted_bough(476,345,99,22,37,4,-1)
    base(True);save(8)

ICE=['163452','194666','1d5a74','246e80','2f878e','4fa99f','7fc2ba','a0d7c5']
SNOW=['648bb5','83aed0','b4d6eb','d3ecf5','eefafa','fffefd']
def drift(x,y,w,h,dy=0,shade=0):
    # hand-shaped snow pillow with a scalloped lower lip
    dy=max(-.58*w,min(.58*w,dy))
    p=curve([(-1,.05),(-.93,-.34),(-.74,-.43),(-.53,-.77),(-.28,-.76),(-.06,-.97),(.22,-.86),(.38,-.55),(.65,-.50),(.79,-.24),(.94,-.14),(1,.11),(.95,.30),(.72,.33),(.6,.55),(.48,.6),(.35,.45),(.1,.7),(-.06,.62),(-.22,.36),(-.51,.38),(-.68,.48),(-.88,.4),(-1,.05)],7)
    for k,(a,b,t) in enumerate([(1.017,1.03,.15),(1,1,.079),(.99,.97,.012),(.982,.85,-.108),(.94,.68,-.27)]):
        poly([(x+a*w*u,y+(v*b+t)*h+u*dy) for u,v in p],SNOW[max(0,k+1-shade)])
    for k in range(int(w*.12)):
        a=U(-.68,.70); b=U(-.43,.04)
        oval(x+a*w,y+b*h+dy*a,U(1.1,2.9),U(.96,2.2),SNOW[R([3,4])])
def frond(x,y,X,Y,w,v,snow=False):
    # Dark cobalt needles underneath, flashes of mint near their tips
    dx=X-x;dy=Y-y
    a=atan2(dy,dx)+pi/2
    s=1 if dx>0 else -1
    bend=U(-.37,.23)*w
    def go(t):
        return x+t*dx-sin(t*pi)*w*.07*s,y+t*dy+sin(pi*t)*bend
    p=[(*go(t),b*w) for t,b in [(0,.36),(.26,.64),(.52,.81),(.82,.56),(1,.10)]]
    tapered(p,ICE[v])
    N=23
    for i in range(N):
        t=i/N*.88; b,c=go(t);k=w*(.72+.34*sin(t*pi)-t**5*.52)
        for sgn in [-1,1]:
            z=a+sgn*U(.69,1.37)
            fan(b+sin(z)*k*.42,c-cos(z)*k*.42,k*U(.28,.45),k*U(.4,.77),z,ICE[v+R([0,0,1])],8)
    fan(X,Y,w*.38,w*.56,a,ICE[v],11)
    for i in range(13):
        t=i/13*.91;b,c=go(t)
        k=w*(.81+.13*sin(t*pi)-t**5*.45)
        for sign in [-1,1]:
            ang=a+sign*U(.49,1.22)
            fan(b,c-3,k*.39,k*U(.57,1.03),ang,ICE[v+(2 if sign*s<0 else 1)],8)
        if U(0,1)>.43:
            fan(b,c-5,k*.29,k*.5,a-.31*s,ICE[v+3],5)
    if snow:
        t=U(.54,.73)
        u,v0=go(t)
        drift(u,v0-w*.44,max(w*.94,abs(dx)*U(.37,.54)),w*U(.43,.70),s*dy*.226,1 if v<=1 else 0)
def fir():
    start(108)
    wood([(478,995,46),(478,876,36),(489,722,28),(478,557,24),(474,268,15),(483,65,2)],3)
    for s in [-1,1]:wood([(479,938,31),(479+s*38,979,17),(482+s*91,996,1)])
    # canopy seen through nearer branches
    poly([(476,93),(331,381),(207,631),(174,794),(461,862),(752,820),(718,628),(634,384)],ICE[0])
    for y,w,dy,z in [(672,316,139,41),(558,292,138,39),(463,242,127,34),(343,209,123,32),(248,147,115,30),(165,100,81,24)]:
        for i in [-1,1]:
            for m in [.16,.39,.77,1]:
                frond(481,y,480+w*m*i,y+dy+U(-24,24),z,0)
    for j,(y,w,dy,z) in enumerate([(685,343,141,53),(556,318,155,51),(464,274,141,48),(361,232,145,43),(255,196,132,41),(171,143,119,35),(113,91,100,30),(65,53,83,23)]):
        for s in [-1,1]:
            Y=y+U(-17,17);X=477+U(-9,9)
            dx=w*s*U(.94,1.07)
            h=dy*U(.79,1.07)
            # broadly spreading main limbs and their smaller pendant branchlets
            frond(X,Y,X+dx,Y+h,z,1,False)
            for k in range(5):
                t=(5-k)/6
                v=1+int(s<0)+R([0,1])
                x0=X+dx*t*.74;y0=Y+h*t*.53
                x1=X+dx*t*U(1.01,1.21);y1=Y+h*U(1.04,1.39)
                frond(x0,y0,x1,y1,z*U(.72,1.04),v,k==1 or U(0,1)>.83)
            drift(X+dx*.81,Y+h*.69-z*.14,z*(1.28+(s+j)%4*.14),z*(.63+((s+j*3)%4)*.06),h*s*.15,int(s>0))
        for side in [1,-1]:
            frond(478,y,477+side*w*.18,y+dy*U(1.01,1.37),z*.92,2,True)
        frond(478,y,478+w*U(-.14,.17),y+dy*1.35,z*.86,3,False)
        scale,off,tilt=[(1.34,-.82, .36),(.83,.65,-.09),(1.25,-.52,-.19),(.92,1.03,.55),(1.14,.54,-.15),(.91,-1.08,-.21),(.92,.61,.46),(.65,-.16,.21)][j]
        drift(476+z*off,y+dy*(1.13-.15*(j%3)),z*scale,z*.62,z*tilt,0)
    frond(479,55,484,152,24,3,True)
    drift(480,65,22,17,-2,0)
    # Winter floor
    for x,y,w,h in [(369,985,51,23),(541,981,79,28),(411,979,48,30),(478,989,48,14)]:
        drift(x,y,w,h)
    for x,y in [(368,979),(553,994),(598,983)]:
        for i in range(5):
            fan(x,y,10,U(17,36),U(-1.18,1.3),ICE[R([2,3,4,5])],7)
        for j in range(4):
            X=x+U(-14,14);Y=y-U(9,24)
            oval(X,Y,5.2,5.9,'bc3330');oval(X-1,Y-2,3.6,3.8,'f96e42')
    drift(358,992,36,13,2)
    drift(576,992,56,13,0)
    # Bullfinch
    def bird(x,y,k=1):
        def xy(X,Y):return x+X*k,y+Y*k
        def blot(P,c): poly(curve([xy(X,Y) for X,Y in P]),c)
        def circ(X,Y,r,s,c):oval(*xy(X,Y),k*r,k*s,c)
        for j in [3,15]:
            line([xy(j,0),xy(j-2,14),xy(j+4,15)],'172d46',k*3)
        blot([(-25,-24),(-47,-13),(-74,-4),(-65,-3),(-70,4),(-33,-1),(-13,0)],'1c344c')
        blot([(-32,-24),(-10,-41),(11,-44),(29,-35),(25,-3),(5,7),(-19,4),(-35,-5)],'cc4232')
        blot([(-34,-15),(-16,-29),(3,-41),(25,-27),(24,-6),(3,4),(-17,0)],'fe623e')
        circ(10,-38,21,20,'1a3045')
        circ(23,-35,9,8,'162e43')
        blot([(22,-39),(40,-33),(22,-29)],'673620')
        blot([(24,-39),(38,-34),(25,-34)],'eea536')
        circ(16,-42,4,4,'090d15');circ(17,-43,1.9,1.7,'ffffff')
        blot([(-9,-43),(3,-31),(-2,-15),(-15,-6),(-46,-9),(-36,-26)],'57657b')
        blot([(-28,-30),(-10,-23),(-23,-12),(-45,-7),(-40,-21)],'1e3850')
        blot([(-29,-28),(-16,-21),(-18,-17),(-37,-22)],'d3edf1')
        blot([(-23,0),(-10,2),(1,6),(-16,6),(-27,2)],'ebf6f4')
    bird(280,500,1.03)
    for i in range(100):
        Y=U(101,849);X=480+R([-1,1])*U(.04,.53)*Y
        r=U(1.95,5.85)
        oval(X,Y,r,r,R(['ebffff','dcefff','aacbde']))
    save(9)

if __name__=='__main__':
    pine();larch();fir()

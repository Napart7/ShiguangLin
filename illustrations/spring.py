"""Three spring trees for ShiguangLin, drawn in layered gouache shapes."""
from PIL import Image, ImageDraw, ImageColor
import numpy as np
from math import sin,cos,pi,hypot,atan2
from pathlib import Path
import random
R=random.Random()
U=R.uniform
pick=R.choice
S=2
out=Path(__file__).resolve().parents[1]/'build/illustrations'
def init(seed):
    global im,d
    R.seed(seed)
    im=Image.new("RGBA",(960*S,1050*S))
    d=ImageDraw.Draw(im)
def finish(num):
    pic=im.resize((960,1050),Image.Resampling.LANCZOS)
    a=np.asarray(pic).copy()
    noise=np.random.default_rng(31).normal(0,2.7,(1050,960,1))
    a[:,:,:3]=np.clip(a[:,:,:3]+noise,0,255)
    pic=Image.fromarray(a)
    pic.save(out/'trees'/f'{num:02d}.png')
    print(num,pic.getbbox())
def dot(x,y,w,h,c):
    d.ellipse((int((x-w)*S),int((y-h)*S),int((x+w)*S),int((y+h)*S)),c)
def poly(pts,c):
    d.polygon([(int(x*S),int(y*S)) for x,y in pts],c)
def line(pts,c,w):
    d.line([(int(x*S),int(y*S)) for x,y in pts],c,width=max(1,round(w*S)),joint='curve')
def leaf(x,y,l,w,a,c,cl=None):
    # Crescent with a curvature along the midrib.
    u,v=cos(a),sin(a)
    def pt(i,j):return x+u*l*i-v*w*j,y+v*l*i+u*w*j
    p=[pt(0,0),pt(.18,-.58),pt(.43,-.82),pt(.67,-.69),pt(1,0),pt(.66,.93),pt(.44,1.15),pt(.22,.97)]
    poly(p,c)
    if cl: poly([*p[:5],pt(.45,.12)],cl)
def cb(points,t):
    return tuple(sum(a*b for a,b in zip(ax,((1-t)**3,3*t*(1-t)**2,3*t*t*(1-t),t**3))) for ax in zip(*points))
def strip(pts,r0,r1,c,side0=-1,side1=1,bend=0,sweep=(0,1),n=26):
    left=[];right=[]
    for i in range(n+1):
        t=sweep[0]+(sweep[1]-sweep[0])*i/n
        x,y=cb(pts,t)
        X,Y=cb(pts,t+.001)
        h=hypot(X-x,Y-y)
        if not h:continue
        a,b=(Y-y)/h,(x-X)/h
        w=r0+(r1-r0)*t
        A=side0
        B=side1+bend*sin(t*pi*2)
        left.append((x+a*w*A,y+b*w*A))
        right.append((x+a*w*B,y+b*w*B))
    poly(left+right[::-1],c)
def wood(pts,r0,r1,pal=None):
    p=pal or bark
    strip(pts,r0,r1,p[0])
    strip(pts,r0,r1,p[1],-.44,1)
    strip(pts,r0,r1,p[2],.22,.92,.085)
    if r0>10:
        strip(pts,r0,r1,p[3],.70,.88,.084,(.04,U(.45,.84)))
        strip(pts,r0,r1,p[1],.3,.44,.1,(U(.2,.5),U(.6,.9)))
        strip(pts,r0,r1,p[0],-.39,-.28,.1,(.13,.64))
    if r0>25:
        strip(pts,r0,r1,p[3],.14,.25,.08,(.11,.37))
def blade(x,y,length,angle,pal):
    leaf(x,y,length,length*U(.08,.19),angle,pick(pal))
def grass(theme):
    greens=['#236456','#36825a','#5b9f52','#90bb4d','#bfce5c','#e0df77']
    dot(477,986,110,14,'#4a824d')
    dot(476,983,104,12,'#70a352')
    for i in range(112):
        x=U(351,607);y=985+U(-7,16)*(1-abs(x-480)/154)
        l=U(16,49)
        blade(x,y,l,-pi/2+(x-480)/178+U(-.69,.69),greens[int((y-974)/7):5])
    for x,y in [(412,984),(553,976),(581,989),(376,986)]:
        for i in range(4):
            a=U(-2.8,-.2);u=U(21,39)
            leaf(x,y,u,u*.22,a,greens[1],greens[3])
    for x,y in [(392,975),(415,943),(443,978),(546,947),(561,964),(603,958),(492,992)]:
        r=U(3,6)
        for j in range(5):
            a=j*2*pi/5
            dot(x+r*cos(a),y+r*sin(a),r*.79,r*.8,pick(theme))
        dot(x,y,2,2,'#f7b142')
def roots():
    for pts,w in [([(430,990),(472,927),(436,899),(466,818)],21),
                  ([(563,989),(504,959),(539,896),(485,848)],13),
                  ([(399,988),(472,964),(442,931),(484,854)],10)]:
        wood(pts,w*.53,w)
def puff(x,y,w,h,pal,t=0,leafy=False):
    # Overlapping shadow and sunlit lobes
    for k,ox,oy,z in [(0,0,0,1),(1,-.05,-.16,.9),(2,-.11,-.39,.69)]:
        X=x+ox*w;Y=y+oy*h
        c=pal[t+k]
        dot(X,Y,w*z*.92,h*z*.91,c)
        for j in range(22):
            a=j*2*pi/22+U(-.1,.1)
            u=X+w*z*.81*cos(a);v=Y+h*z*.79*sin(a)
            sz=U(.18,.33)*z
            dot(u,v,w*sz,h*sz,c)
    for i in range(58):
        a=U(0,2*pi);l=U(.07,.95)
        u,v=x+w*cos(a)*l,y+h*sin(a)*l
        c=pick(pal[t+1:t+4]) if v<y else pick(pal[t:t+3])
        if leafy:
            leaf(u,v,U(.12,.26)*w,U(.04,.065)*w,U(.2,2.9),c)
        else:
            dot(u,v,U(.02,.065)*w,U(.025,.069)*h,c)
def willow():
    init(106)
    global bark
    bark=['#563a36','#865039','#a96844','#db9560']
    pal=['#17544f','#216d54','#32875b','#58a45d','#83bf64','#acd867','#d4e774','#f1f69a']
    def veil(x,y,X,end,t,w=1):
        # tapered plumes of alternating willow blades
        s=1 if X>x else -1
        c=[(x,y),(x+(X-x)*.96,y+(end-y)*.13),(X+s*U(0,50),end-(end-y)*.2),(X,end)]
        pts=[cb(c,j/13) for j in range(14)]
        line(pts,pal[t],3*w)
        steps=max(5,round((end-y)/(12*w)))
        for j in range(steps):
            f=j/steps
            u,v=cb(c,f)
            L=U(36,70)*(1.12-.29*f)*w
            a=pi*.5 + (-1)**j * U(.17,.51)-s*.42*(1-f)**3
            leaf(u,v,L,L*.09,a,pal[t],pal[t+1])
            if j%3==1:
                leaf(u,v,L*.68,L*.076,a-.32,pal[t+1],pal[t+2])
        leaf(X,end-12,36*w,4*w,pi/2+.3,pal[t+1])
    for x,y,w,h in [(482,340,268,218),(306,398,148,128),(634,421,143,122)]:
        puff(x,y,w,h,pal)
    for x in range(204,797,21):
        end=U(431,537)+214*(abs(x-490)/300)
        veil(x*.68+159,248,x,end,pick([0,1,1,2]),1)
    roots()
    wood([(473,986),(520,829),(394,802),(519,540)],54,30)
    wood([(513,561),(604,353),(719,444),(801,305)],30,5)
    wood([(462,743),(473,594),(256,621),(227,389)],24,6)
    wood([(456,716),(371,580),(466,412),(336,311)],22,5)
    wood([(486,622),(618,622),(678,563),(717,411)],18,5)
    wood([(485,615),(566,481),(472,302),(501,221)],23,4)
    wood([(323,566),(268,535),(323,399),(286,338)],10,2)
    for x,y,w,h,t in [(266,347,147,121,1),(667,326,139,129,1),(474,237,176,120,2)]:
        puff(x,y,w,h,pal,t,True)
    for x,y,X,end,t in [(315,250,136,756,1),(269,276,193,575,2),(389,172,265,486,3),
                            (586,200,813,696,1),(676,287,745,570,2),(573,215,642,454,2),
                            (433,215,385,402,3),(479,211,532,411,2)]:
        for j in range(7):
            f=(j-3)/3
            Y=end+U(-79,55)-80*f*f
            veil(x+f*12,y+U(-15,18),X+f*48,Y,t+(j%4==0),U(.84,1.25))
    for x,y,w,h,t in [(210,326,95,69,2),(728,322,110,86,2),(611,249,129,93,2),
                        (417,205,139,104,3),(513,139,108,70,3),(315,241,104,75,3),(497,284,96,75,2)]:
        puff(x,y,w,h,pal,t,True)
    for x,y,X,end,t in [(208,304,139,630,3),(257,260,194,620,3),(267,255,283,432,4),
                        (346,210,333,510,4),(405,145,229,326,4),(412,134,373,358,4),
                        (449,189,478,498,3),(498,93,631,326,4),(554,209,584,458,3),
                        (620,254,713,495,3),(710,296,809,579,2),(749,330,823,738,3)]:
        for j in range(5):
            f=(j-2)/2
            veil(x+f*28,y+U(-15,17),X+f*30,end+U(-46,23)-f*f*48,t+(j%4==0),U(.72,1.11))
    for x,y in [(210,800),(168,691),(360,746),(745,742),(696,800),(772,842),(180,811)]:
        leaf(x,y,U(25,46),6,U(0,pi),pal[3],pal[5])
    grass(['#fffbd0','#fbfff1'])
    finish(1)

def plum():
    init(332)
    global bark
    bark=['#422739','#623339','#86433a','#b46749']
    def blossom(x,y,r,light=1):
        cs=pick([
            ['#a62440','#d62f41','#ef5045','#ff8462'],
            ['#b42545','#e33a46','#fa5b4f','#ff987b'],
            ['#c0324d','#ef4754','#fb6d62','#ffa88c'],
            ['#df4151','#fa6055','#ff8973','#ffc295']][light:light+2])
        a=U(0,2*pi)
        for i in range(5):
            t=a+i*2*pi/5
            dx=x+.54*r*cos(t);dy=y+.54*r*sin(t);k=U(.45,.55)*r
            dot(dx+1,dy+r*.11,k,k,cs[0])
            dot(dx,dy,k,k,cs[1])
            dot(dx-r*.05,dy-r*.1,k*.88,k*.83,cs[2])
            if r>13:dot(dx+cos(t)*r*.25,dy+sin(t)*r*.25,r*.15,r*.11,cs[3])
        dot(x,y,r*.34,r*.34,cs[0])
        if r>17:
            for i in range(7):
                t=a+i*pi*2/7
                X=x+.41*r*cos(t);Y=y+.41*r*sin(t)
                line([(x,y),(X,Y)],'#ffb03b',r*.053)
                dot(X,Y,.060*r,.060*r,'#ffd782')
        dot(x,y,r*.18,r*.18,'#ffc249')
    def flowerCloud(x,y,w,h,t):
        cs=['#9c2342','#be2b46','#dc3645','#eb4a47','#fb6457','#ff9772']
        dot(x,y,w*.87,h*.8,cs[t])
        for j in range(54):
            a=U(0,pi*2);q=U(.18,1)**.5
            u,v=x+w*cos(a)*q,y+h*sin(a)*q
            c=cs[min(5,max(0,t+int(U(.4,2.7)-1.2*sin(a)*q)))]
            dot(u,v,U(.12,.26)*w,U(.22,.36)*h,c)
        for j in range(13):
            a=U(0,pi*2);q=U(.2,1)**.5
            u,v=x+w*cos(a)*q,y+h*sin(a)*q
            blossom(u,v,U(7,14),t)
        for j in range(4):
            u,v=x+U(-.74,.74)*w,y+U(-.86,.58)*h
            blossom(u,v,U(19,32),min(t,2))
    clouds=[(230,347,113,65),(186,540,92,57),(350,465,79,57),(451,300,100,62),(397,187,72,59),(659,182,91,58),(606,359,85,59),(763,415,76,57),(640,592,81,39)]
    for x,y,w,h in clouds: flowerCloud(x,y,w,h,0)
    roots()
    wood([(477,985),(398,785),(609,766),(461,556)],54,35)
    wood([(463,563),(381,418),(579,360),(539,221)],35,15)
    wood([(533,283),(573,163),(671,175),(761,77)],18,1)
    wood([(482,616),(429,538),(278,638),(154,449)],25,6)
    wood([(484,591),(325,418),(246,383),(270,209)],24,4)
    wood([(493,810),(515,651),(774,763),(819,491)],22,4)
    wood([(671,690),(694,609),(637,556),(594,546)],11,1)
    wood([(455,477),(638,462),(704,268),(865,294)],18,2)
    wood([(436,500),(399,378),(471,316),(375,224)],14,6)
    wood([(216,521),(124,479),(133,392),(79,374)],9,1)
    wood([(573,430),(752,383),(751,529),(895,432)],12,1)
    wood([(376,431),(245,353),(167,412),(76,250)],12,1)
    wood([(542,255),(515,96),(336,198),(319,66)],12,2)
    wood([(479,169),(593,154),(564,112),(619,73)],8,1)
    def twig(x,y,a,l):
        tx=x+cos(a)*l;ty=y+sin(a)*l
        tx=max(67,min(tx,887));ty=max(63,min(ty,759))
        pts=[(x,y),((tx+x)*.5+U(-28,28),(ty+y)*.5),((tx+x)*.5+U(-24,24),ty),(tx,ty)]
        wood(pts,6,1)
        for f in [.45,.67,.9]:
            u,v=cb(pts,f)
            b=U(-3,-.14)
            X=u+cos(b)*U(12,27);Y=v+sin(b)*U(11,18)
            line([(u,v),(X,Y)],bark[1],3)
            if f==.45:blossom(X,Y,U(11,17),1)
            else:
                leaf(X,Y,13,6,b+pi,'#942f45')
                dot(X,Y,7,7,'#e52d42')
                dot(X-2,Y-2,4,4,'#ff9471')
    for x,y,w,h in clouds:
        for i in range(5):
            twig(x+U(-19,19),y+U(-18,18),-pi*(i+.4)/5,U(82,149))
    for x,y,w,h in [(274,355,76,45),(134,296,49,29),(214,261,56,35),(429,240,70,36),(351,136,58,31),
                      (532,180,59,32),(666,143,73,45),(740,312,97,50),(583,385,80,48),(804,451,61,37),
                      (625,580,59,43),(784,603,66,41),(343,541,77,41),(151,486,59,38),(403,413,47,31)]:
        flowerCloud(x,y,w,h,pick([1,1,2]))
    for x,y in [(840,263),(514,320),(479,473),(338,461),(153,371),(823,414),(425,557),(543,617),(565,685),(487,819),(175,578)]:
        if y>611:
            line([(516 if y==685 else 482,739 if y==685 else 848),(x,y)],bark[1],5)
        blossom(x,y,U(19,31),2)
        blossom(x-20,y-27,U(10,17),1)
    for x,y in [(721,756),(606,831),(248,682),(295,787),(830,696),(117,607),(356,876),(187,746),(687,967),(238,928),(845,514)]:
        leaf(x,y,U(16,28),7,U(0,pi),pick(['#fa6456','#e6434c']),'#ffab8a')
    grass(['#fe6967','#ffb78e'])
    finish(2)


def wisteria():
    init(857)
    global bark
    bark=['#563441','#785044','#a27252','#d19a67']
    vines=['#392e4b','#65414f','#955b52','#d29274']
    p=['#193e4e','#1b575a','#207566','#409968','#79ba64','#aad667','#dcf38f']
    v=['#3e2969','#553387','#7041a7','#8857c0','#aa74d6','#c28be7','#dcaafa','#f1cdff','#fce4ff']
    def droop(x,y,end,r,t):
        # racemes of papery florets
        u=x+U(-21,20)
        c=[(x,y),(x+U(-9,9),y*.68+end*.32),(u+U(-14,14),y*.32+end*.68),(u,end)]
        strip(c,r*.63,.6,v[t])
        steps=round((end-y)/(r*.44))
        for i in range(steps):
            f=1-i/(steps)
            X,Y=cb(c,f)
            q=r*(1-f*.80)
            for s in [1,-1]:
                a=U(.37,.83);a=a if s==1 else pi-a
                ii=t+int(U(0,1.9)+1.50*f)+(s==-1)
                L=q*U(1.08,1.42)
                W=L*.47
                hx=X+cos(a)*L*.55;hy=Y+sin(a)*L*.53
                dot(hx,hy,W,W*.91,v[min(8,ii)])
                dot(hx-.11*W,hy-W*.14,W*.83,W*.69,v[min(8,ii+1)])
                dot(hx-.17*W,hy-W*.34,W*.53,W*.34,v[min(8,ii+2)])
            if i%3==1:dot(X,Y+2,q*.40,q*.4,v[t+2])
    def curtain(x,y,w,n,length,t):
        for i in range(n):
            f=2*i/max(n-1,1)-1
            u=x+w*f+U(-7,7)
            end=y+length*(1-.23*abs(f))*U(.68,1.13)
            droop(u,y+U(-12,17),end,U(18,29),t+(i%3==0))
    for x,y,w,h in [(300,371,148,134),(520,325,255,171),(676,410,137,135)]:
        puff(x,y,w,h,p,0,True)
    for x,y,w,n,l in [(232,420,105,8,330),(455,400,110,9,240),(676,436,100,8,288)]:
        curtain(x,y,w,n,l,0)
    roots()
    wood([(481,987),(382,809),(585,679),(396,427)],43,24)
    wood([(502,986),(601,882),(312,754),(477,543)],29,17,vines)
    wood([(450,731),(561,607),(705,666),(761,355)],20,4)
    wood([(484,732),(416,656),(282,653),(256,361)],21,6)
    wood([(472,614),(505,395),(661,416),(632,302)],20,4,vines)
    wood([(472,615),(453,515),(349,561),(345,377)],17,8)
    wood([(546,978),(371,875),(606,693),(436,545)],13,8,vines)
    wood([(461,975),(320,727),(561,778),(487,529)],18,7)
    wood([(465,951),(520,915),(525,909),(506,867)],6,2)
    for x,y,w,h in [(203,379,119,77),(426,285,186,110),(621,278,169,122),(767,385,109,75)]:
        puff(x,y,w,h,p,1,True)
    for a in [(142,381,47,5,369,2),(293,367,87,7,260,1),(526,286,67,5,282,2),
              (653,388,64,6,259,1),(787,411,64,6,283,2)]:
        curtain(*a)
    for a in [(160,348,93,68,2),(331,294,134,95,2),(629,287,106,71,2),(744,354,119,69,2),
              (449,194,173,98,3),(595,200,120,74,3),(487,325,118,82,2)]:
        puff(*a[:4],p,a[4],True)
    for a in [(176,375,55,3,253,3),(290,332,62,5,196,2),(333,241,47,4,237,3),
              (421,366,37,3,222,2),(512,366,69,4,169,3),(580,249,34,3,169,3),
              (706,329,58,4,208,3),(794,387,32,3,228,3)]:
        curtain(*a)
    for x,y,z in [(458,205,1),(289,269,-1),(705,297,1),(429,337,-1),(254,355,-1),(661,376,1),(150,332,-1),(801,355,1)]:
        pts=[(x,y),(x+z*58,y-6),(x+z*89,y+47),(x+z*72,y+89)]
        strip(pts,4,.5,p[2])
        for j in range(5):
            X,Y=cb(pts,j/5)
            for a in [0.4,2.4]:
                leaf(X,Y,U(25,44),U(7,11),a,p[2],p[pick([3,4,5])])
    for x,y in [(227,727),(249,831),(734,872),(311,689),(834,741),(580,807)]:
        leaf(x,y,22,5,U(0,pi),v[4],v[6])
    grass(['#b78eff','#f3e3ff'])
    finish(3)
if __name__=='__main__':
    willow()
    plum()
    wisteria()

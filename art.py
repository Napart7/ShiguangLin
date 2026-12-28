"""Generate the original illustrations. Only needed when editing the artwork."""
import math, random
from pathlib import Path
from PIL import Image,ImageDraw,ImageColor
import numpy as np

out=Path("res/drawable-nodpi")
out.mkdir(exist_ok=True,parents=True)
r=random.Random(512)
U=r.uniform

def canvas(w,h,color=None):
    global im,d
    im=Image.new("RGBA",(w,h),color)
    d=ImageDraw.Draw(im)

def oval(x,y,rx,ry,c):
    d.ellipse((x-rx,y-ry,x+rx,y+ry),c)

def finish(file,w):
    pic=im.resize((w,round(im.height*w/im.width)),Image.Resampling.LANCZOS)
    a=np.array(pic)
    noise=np.random.default_rng(12).normal(0,2.3,(*a.shape[:2],1))
    a[:,:,:3]=np.clip(a[:,:,:3]+noise,0,255).astype('uint8')
    pic=Image.fromarray(a)
    if pic.getextrema()[3][0]==255:pic=pic.convert("RGB")
    pic.save(out/(file+".webp"),quality=94,method=6)
    return pic

def hill(y,b,c):
    pts=[(x,y+b*math.sin(x/196+1)+7*math.sin(x/51)+3*math.sin(x/28)) for x in range(-2,im.width+8,5)]
    d.polygon(pts+[(im.width,im.height),(0,im.height)],c)
    return pts

def scenery(garden):
    w=1800 if garden else 1200
    h=1200
    canvas(w,h)
    top,bottom=np.array([166,218,214]),np.array([255,245,204])
    for y in range(h):
        t=min(1,y/(480 if garden else 735))
        d.line([0,y,w,y],tuple(np.round(top*(1-t)+bottom*t).astype(int)))
    sunx,suny=(1420,193) if garden else (865,283)
    for rad,color in [(149,'#f6efc2'),(118,'#fff3c3'),(94,'#ffcc72')]:
        oval(sunx,suny,rad,rad,color)
    for x,y,s in [(310,258,1),(930,349,.8),(174,455,.67),(638,126,.46),(1450,240,.9)]:
        if garden and x<1300:y-=100
        for a,b,k in [(-74,11,46),(-38,-1,40),(5,-15,53),(65,7,33),(85,15,20),(0,19,66)]:
            oval(x+a*s,y+b*s,k*s,k*s*.72,'#fff9e2')
    for x,y,s in [(439,205,1),(500,169,.68),(375,176,.51),(810,413,.52)]:
        d.line([(x+s*dx,y+s*dy) for dx,dy in [(-27,-11),(-12,-9),(0,2),(10,-11),(25,-17)]],'#50776e',max(3,int(s*6)),joint='curve')
    base=340 if garden else 595
    for idx,col in enumerate(['#a5cbb7','#82b7a7','#68a291','#468878']):
        pts=hill(base+78*idx,[70,-88,54,-62][idx],col)
        if idx>0:
            for x,y in pts[::3]:
                x+=U(-8,8)
                a=U(9,40)*idx
                d.polygon([(x-a*.24,y+10),(x,y-a),(x+a*.21,y+10)],col)
    if not garden:
        d.rectangle([0,807,w,h],'#98cfc3')
        for i in range(90):
            x,y=U(0,w),U(810,985)
            oval(x,y,U(12,66),U(1,5),r.choice(['#d7e8c7','#b6dfc9']))
    base=500 if garden else 902
    hill(base,46,'#94bc72')
    hill(base+64,-47,'#b4d07a')
    hill(base+155,62,'#9dc269')
    if not garden:
        oval(610,1220,535,370,'#bfda7e')
        oval(605,945,264,35,'#9cbb63')
    for _ in range(490 if garden else 225):
        x,y=U(0,w),U(base+53,h)
        if not garden and abs(x-600)<220 and y<992:continue
        z=U(.4,1.13)
        for k in [-1,0,1]:
            d.line((x,y,x+k*12*z,y-14*z*U(.5,1.7)),r.choice(['#78a459','#7fa755','#d6e88d']),round(5*z))
        if U(0,1)<.14:oval(x,y-z*18,8*z,8*z,r.choice(['#fff9d5','#f8bd4b','#fffdec']))
    if not garden:
        for x,y,k in [(245,1000,1),(944,976,.91),(154,965,.7),(1040,934,1.3)]:
            for i in range(12):
                oval(x+U(-97,97)*k,y+U(-67,64)*k,55*k,53*k,r.choice(['#508a57','#6ea554','#417e58']))
    return finish('meadow' if garden else 'valley',1260 if garden else 850)

palettes=[
['#174e43','#236649','#37824d','#579e4c','#7bb84f','#a9cf59','#d4df77'],
['#974953','#c35a60','#d97777','#ed9395','#f6b3ad','#ffcfbe','#ffe4cd'],
['#154944','#1a5b53','#207360','#338871','#52a181','#84be92','#b4d697'],
['#843f38','#a8442d','#c55233','#e77039','#f08e37','#ffaf4b','#ffcb61'],
['#906124','#b97d26','#d79a31','#ebb537','#ffcd42','#ffdd6e','#ffef93'],
['#554777','#695588','#8469a6','#907ebb','#aa92d4','#c3ade9','#e6ccf6'],
['#24533d','#337044','#448645','#67a450','#90b948','#bdd35b','#e5ea7d'],
['#285a49','#377452','#559058','#75ad61','#96c468','#c3db83','#e5ed96']]
def branch(points,thick,light=False):
    for i,((x,y),(X,Y)) in enumerate(zip(points,points[1:])):
        a=thick*(1-i/len(points))
        b=a-thick/len(points)*.86
        for off,col in [(0,'#e7d5ad' if light else '#6f412c'),(.52,'#fff8d9' if light else '#965936')]:
            d.polygon([(x-a,y),(x+a*(1-off*2),y),(X+b*(1-off*2),Y),(X-b,Y)],col)
        if light:d.line((x-a,y-16,x,y-14),'#61574b',8)
def clump(x,y,w,h,level,colors):
    oval(x,y,w,h,colors[level])
    for i in range(24):
        a=math.pi*2*i/24
        k=U(.14,.39)
        oval(x+w*math.sin(a)*.88,y+h*math.cos(a)*.86,w*k,h*k,colors[level])
    for j in [1,2]:
        for i in range(22):
            a=U(0,math.pi*2)
            ox,oy=math.sin(a)*U(.18,.75)-.16,math.cos(a)*U(.18,.57)-j*.23
            if j==2 and oy>-.38:continue
            k=U(.12,.34)
            oval(x+w*ox,y+h*oy,w*k,h*k,colors[level+j])
    for i in range(50):
        X,Y=x+U(-1,1)*w,y+U(-1,1)*h
        if ((X-x)/w)**2+((Y-y)/h)**2>1:continue
        k=U(.024,.084)*w
        oval(X,Y,k,k*.65,colors[min(6,level+r.choice([1,2,3]))])
def tree(t):
    canvas(960,1050)
    c=palettes[t%8]
    if t==8:
        branch([(476,1000),(492,810),(464,730),(485,560),(450,526)],28)
        branch([(477,780),(371,704),(361,626)],18)
        branch([(476,670),(575,614),(600,531)],15)
    elif t==9:
        branch([(476,1000),(476,860),(430,740)],20)
        for a in [-1,1]:
            x,y=476,826
            if a==1:y-=60
            d.polygon([(x,y),(x+110*a,y-10),(x+172*a,y-132),(x+64*a,y-116)],'#4c9549')
            oval(x+92*a,y-70,65,52,'#66ae44')
            d.line([x,y,x+132*a,y-94],'#347247',9)
    elif t==2:
        branch([(480,1008),(480,265),(480,100)],41)
        for j in range(5):
            y=807-j*140
            w=377-51*j
            lev=min(4,j)
            d.polygon([(480-w,y-60),(480,y-311),(480+w,y-60),(480,y+23)],c[lev])
            for i in range(-5,6):
                clump(480+i*w/6,y-78-abs(i)*10,w*.22,59,lev,c)
            d.polygon([(480-w*.75,y-145),(480,max(45,y-445)),(480+w*.75,y-146),(480,y-75)],c[lev+1])
    else:
        groups=[(482,401,303,256,0),(288,507,178,139,0),(669,505,166,140,0),(480,574,147,130,0)]
        for a in groups:clump(*a,c)
        branch([(477,1003),(480,866),(502,705),(470,544),(477,297),(395,172)],49,t==7)
        for path in [[(498,752),(351,648),(311,476),(201,422)],[(486,674),(646,564),(742,416)],[(480,540),(596,436),(595,254)],[(486,466),(335,388),(286,253)],[(344,629),(208,562),(138,482)],[(598,597),(685,617),(805,520)]]:
            branch(path,26,t==7)
        groups=[(209,445,110,102,1),(358,415,105,91,1),(721,459,140,110,1),(529,372,183,141,1),(194,336,112,104,2),(644,277,160,154,2),(379,262,173,142,2),(469,173,139,103,3),(315,303,111,91,3),(581,283,97,81,3),(179,472,86,73,2),(787,386,74,68,2)]
        for a in groups:clump(*a,c)
        if t==6:
            for x,y in [(212,414),(291,243),(433,333),(566,161),(754,376),(648,472),(284,544),(494,165),(541,430),(636,278),(368,139)]:
                oval(x,y,30,29,'#ae3830');oval(x-4,y-4,24,24,'#ec5032');oval(x-10,y-11,7,7,'#ffb366')
        if t==7:
            for y in range(751,1000,56):
                d.line([451,y,482,y+3],'#655542',10)
    if t<8:
        for i in range(28):
            x,y=U(375,595),U(980,1011)
            d.polygon([(x-10,y),(x+U(-17,17),y-U(22,52)),(x+10,y)],r.choice(['#588735','#78a73b','#94bc4e']))
    return finish('tree'+str(t),504)
a=scenery(False)
scenery(True)
trees=[tree(i) for i in range(10)]
logo=Image.new('RGBA',(512,512),'#245943')
logo.alpha_composite(trees[0].resize((402,440)),(55,30))
logo.save(out/'icon.png')
preview=a.convert('RGBA')
preview.alpha_composite(trees[0].resize((448,490)),(201,174))
Path('build').mkdir(exist_ok=True)
preview.save("build/valley.png")

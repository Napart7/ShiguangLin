"""Two light studies of the daytime valley for the moon and the lantern tree."""
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw
from math import sin,cos,pi
import random

OUT=Path(__file__).resolve().parents[1]/'res/drawable-nodpi'

def scene(night):
    rng=random.Random(1991 if night else 812)
    side=1200
    y,x=np.ogrid[:side,:side]
    y=y.astype('float32')
    x=x.astype('float32')
    if night:
        colors=['#10244a','#233c72','#49679a','#709cab','#fcd4ad']
        hills=['#647da3','#4b6588','#314f72','#273d5c']
        lake=['#446888','#5f87a1','#a0d7db']
        grass=['#285569','#316b70','#407e72','#608e80']
        leaf=['#142d4c','#204563','#26566a','#357276']
    else:
        colors=['#675078','#bc7882','#ee9c79','#ffcf87','#fff1bf']
        hills=['#b58079','#956877','#795872','#604f62']
        lake=['#805f72','#ab7c7c','#ffd19c']
        grass=['#3b5554','#5d7257','#82904e','#b5af60']
        leaf=['#273f47','#36544d','#456654','#688052']
    gradient=np.array([list(bytes.fromhex(c[1:])) for c in colors],dtype='float32')
    pixels=np.empty((side,side,3),dtype='float32')
    for i in range(3):
        pixels[:,:,i]=np.interp(y,[0,165,356,527,690],gradient[:,i])
    if not night:
        glow=np.exp(-((x-268)**2+(y-445)**2)/(240**2))
        pixels+=glow[:,:,None]*np.array([45,37,24])
    img=Image.fromarray(np.clip(pixels,0,255).astype('uint8'))
    d=ImageDraw.Draw(img,'RGBA')
    def oval(x,y,w,h,c):d.ellipse((x-w,y-h,x+w,y+h),c)
    U=rng.uniform
    if night:
        for i in range(220):
            xx=U(20,1180);yy=U(0,556);r=U(.65,3.25)
            a=int(U(92,235)*(1-.74*yy/556))
            oval(xx,yy,r,r,(247,255,245,a))
        for xx,yy,r in [(380,122,8),(216,335,9),(624,73,5),(948,262,7),(159,469,5),(472,235,6),(754,156,5)]:
            d.polygon([(xx+(r if i%2==0 else .24*r)*sin(pi*i/4),yy+1.4*(r if i%2==0 else .24*r)*cos(pi*i/4)) for i in range(8)],(255,244,193,212))
        for xx,yy in [(234,443),(976,399),(384,342)]:
            for j in range(5):
                oval(xx+j*34,yy+sin(j)*9,74,9+4*j,(201,194,240,12))
    else:
        for r,a in [(111,27),(93,40),(77,74),(64,238)]:
            oval(264,455,r,r,(255,241,169,a))
        for xx,yy,s in [(477,256,.81),(269,366,.93),(934,375,.91),(816,168,.68)]:
            for a,b,k in [(-76,8,44),(-33,-4,43),(6,-15,32),(63,9,34),(1,13,69)]:
                oval(xx+a*s,yy+b*s,k*s,k*s*.32,(255,223,170,99))
        for xx,yy,s in [(850,229,1),(907,172,.6),(966,210,.75)]:
            d.line([(xx+s*dx,yy+s*dy) for dx,dy in [(-27,-11),(-12,-9),(0,2),(10,-11),(25,-17)]],'#845866',max(3,int(s*6)),joint='curve')
    def hill(y0,b,c):
        pts=[(xx,y0+b*sin(xx/196+1)+7*sin(xx/51)+3*sin(xx/28)) for xx in range(-2,side+8,5)]
        d.polygon(pts+[(side,side),(0,side)],c)
        return pts
    for i,color in enumerate(hills):
        for xx,yy in hill(595+78*i,[70,-88,54,-62][i],color):
            if not i:continue
            xx+=U(-8,8);h=U(9,38)*i
            d.polygon([(xx-h*.22,yy+9),(xx,yy-h),(xx+h*.22,yy+9)],color)
    d.rectangle([0,807,1200,999],lake[0])
    for _ in range(163):
        xx=U(0,1200);yy=U(810,981)
        oval(xx,yy,U(12,57),U(1,4),lake[2] if abs(xx-(785 if night else 265))<U(16,96) else lake[1])
    hill(902,46,grass[0]);hill(966,-47,grass[1]);hill(1057,62,grass[1])
    oval(610,1220,535,370,grass[2]);oval(605,945,264,35,grass[1])
    for i in range(340):
        xx,yy=U(10,1190),U(903,1195)
        if abs(xx-600)<200 and yy<997:continue
        s=U(.4,1.2)
        for k in [-1,0,1]:
            d.line((xx,yy,xx+k*11*s,yy-13*s*U(.5,1.6)),rng.choice(grass[1:]),max(1,int(4*s)))
        if U(0,1)<.21:oval(xx,yy-11,4*s,3*s,'#ffe495')
    for xx,yy,w,h in [(82,850,138,221),(193,905,79,116),(1100,811,158,183),(989,897,104,98)]:
        for j in range(16):
            q=U(0,2*pi);r=U(.2,.8)
            oval(xx+cos(q)*w*r,yy+sin(q)*h*r,w*.51,h*.44,leaf[0 if j<10 else 1])
        for i in range(65):
            a=U(-pi,0);r=U(.12,.94)
            X=xx+cos(a)*w*r;Y=yy+sin(a)*h*r
            oval(X,Y,13,7,rng.choice(leaf[1:]))
    arr=np.asarray(img.resize((850,850),Image.Resampling.LANCZOS)).copy()
    arr=np.clip(arr+np.random.default_rng(632).normal(0,2,(850,850,1)),0,255)
    Image.fromarray(arr.astype('uint8')).save(OUT/('starlight.webp' if night else 'sunset.webp'),quality=94,method=6)

if __name__=='__main__':
    scene(True)
    scene(False)

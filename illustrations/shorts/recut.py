"""60 fps vertical recut built from the project's existing studio media."""
from functools import lru_cache
from pathlib import Path
from math import sin, cos, pi, exp
import argparse
import os
import subprocess as sp
from itertools import islice
import numpy as np
from PIL import Image, ImageDraw, ImageFont
from soundtrack import FF, CUT, NFR, mix

ROOT = Path(__file__).resolve().parents[2]
STUDIO = ROOT / 'build/film60/ShiguangLin-Studio-60fps'
MEDIA = STUDIO / 'Media'
OLD = ROOT / 'dist/ShiguangLin-Promo-v1-60fps.mp4'
OUTPUT = ROOT / 'dist/ShiguangLin-Shorts-v2'
WORK = ROOT / 'build/HookStudio'
FONT = Path(os.environ.get('WINDIR', 'C:/Windows')) / 'Fonts'
W, H = SIZE = (1080, 1920)
INK = '#101526'
WHITE = '#FFFEF0'
YELLOW = '#FFE554'
GREEN = '#8BF2B2'
MID = 506
BIL = Image.Resampling.BILINEAR
BIC = Image.Resampling.BICUBIC
LZ = Image.Resampling.LANCZOS


def clamp(x):
    return min(1., max(0., x))


def ease(x):
    x = clamp(x)
    return x*x*(3-2*x)


def pop(f, size=.16):
    return 1 + size * exp(-max(0,f)/6.2)*sin(max(0,f)*.49)


@lru_cache(maxsize=40)
def plate(name):
    with Image.open(MEDIA / name) as im:
        return im.convert('RGBA' if im.mode == 'RGBA' else 'RGB')


@lru_cache(maxsize=28)
def font(sz, impact=False):
    f = ImageFont.truetype(str(FONT / ('impact.ttf' if impact else 'NotoSansSC-VF.ttf')), sz)
    if not impact:
        f.set_variation_by_axes([900])
    return f


@lru_cache(maxsize=74)
def label(words, sz, color=WHITE, stroke=0, edge=INK, numeric=False, depth=0):
    face = font(sz, numeric)
    box = face.getbbox(words, stroke_width=stroke)
    im = Image.new('RGBA', (box[2]-box[0]+10,box[3]-box[1]+10+depth))
    pen = ImageDraw.Draw(im)
    for offset in ([depth,0] if depth else [0]):
        pen.text((5-box[0],5-box[1]+offset), words, font=face,
                 fill=edge if offset else color, stroke_width=stroke, stroke_fill=edge)
    return im.crop(im.getbbox())


def center(img, thing, x, y, scale=1, angle=0, alpha=1, limit=0, smooth=BIC):
    if alpha <= 0 or scale <= 0:
        return
    if limit:
        scale *= min(1,limit/thing.width)
    if abs(scale-1) > .0002:
        thing = thing.resize((max(1,round(thing.width*scale)),max(1,round(thing.height*scale))),smooth)
    if angle:
        thing = thing.rotate(angle, resample=BIC, expand=True)
    where = (round(x-thing.width*.5), round(y-thing.height*.5))
    if alpha < 1:
        thing = thing.copy()
        thing.putalpha(thing.getchannel('A').point(lambda a:round(a*alpha)))
    if img.mode=='RGBA':
        img.alpha_composite(thing, where)
    else:
        img.paste(thing, where, thing if thing.mode=='RGBA' else None)


def text(im, words, y, size=106, color=WHITE, x=MID, scale=1, angle=0, limit=835):
    center(im, label(words,size,color, max(4,round(size*.069)), INK,False,round(size*.053)),
           x,y,scale,angle,limit=limit)


@lru_cache(maxsize=20)
def tag(words, sz=43, color=WHITE, bg=INK):
    a=label(words,sz,color)
    w,h=a.width+sz+20,a.height+round(.64*sz)+8
    b=Image.new('RGBA',(w,h)); d=ImageDraw.Draw(b)
    d.rounded_rectangle((0,0,w-1,h-1),h//2,fill=bg)
    center(b,a,w/2,h/2-1)
    return b


def frame_stream(name, start, count, wh, alpha=False, vf=None):
    path = OLD if name=='old' else MEDIA/name
    fmt = 'rgba' if alpha else 'rgb24'
    channels = 4 if alpha else 3
    command = [FF,'-v','error','-threads','4','-ss',f'{start/60:.9f}','-i',str(path),'-an',
               '-frames:v',str(count)]
    if vf:
        command.extend(['-vf',vf])
    command.extend(['-pix_fmt',fmt,'-threads','3','-f','rawvideo','-'])
    proc = sp.Popen(command,stdout=sp.PIPE)
    try:
        for i in range(count):
            data = proc.stdout.read(wh[0]*wh[1]*channels)
            if len(data)!=wh[0]*wh[1]*channels:
                raise RuntimeError(f'Short decode {name} at {start+i}')
            yield Image.frombytes('RGBA' if alpha else 'RGB', wh, data)
    finally:
        proc.stdout.close()
        if i+1<count:
            proc.terminate()
        proc.wait()


def get_frame(name,k,wh=SIZE,alpha=False,vf=None):
    return next(frame_stream(name,k,1,wh,alpha,vf))


@lru_cache(maxsize=4)
def shade(dark):
    y = np.linspace(0,1,H)
    a = np.interp(y,[0,.15,.31,.50,.60,.72,.94,1], [170,96,0,0,0,100,195,217] if dark else [29,0,0,0,0,52,141,162])
    return Image.fromarray(a.astype('uint8').reshape(H,1)).resize(SIZE)


def background(n, f):
    im = plate(n+'.jpg')
    x = round((im.width-W)*.5 + min((im.width-W)*.46,52)*sin(f*.016))
    y = round((im.height-H)*.5 + min((im.height-H)*.46,62)*cos(f*.021))
    return im.crop((x,y,x+W,y+H))


def ripple(img,f,x,y,scale=1):
    if 0<=f<18:
        center(img,plate('touch.png'),x,y,scale*(.13+.89*(1-(1-f/18)**2)),alpha=.92*(1-f/18))


def rays(img,f,x,y,seed=0):
    if 0<=f<23:
        d=ImageDraw.Draw(img)
        for i in range(30):
            a=(i+.21*sin(i*23+seed))*pi/15
            u,v=cos(a),sin(a)
            r=410 + (i*71%95) + 430*(f/23)**1.6
            if img.mode=='RGBA' and abs(v)>.92:
                continue
            d.polygon([(x+u*r,y+v*r),(x+u*1400+v*47,y+v*1400-u*47),
                       (x+u*1400-v*47,y+v*1400+u*47)],fill='#FFFBC9' if i%3==0 else WHITE)


def overlay(version,f):
    layer=Image.new('RGBA',SIZE)
    a=version=='A'
    hit=99 if a else 72
    q=f-hit
    if q<0:
        k,word=next((j,w) for j,w in [(93,'06:59'),(87,'05:58'),(79,'04:52'),(69,'02:34'),
                                      (56,'00:56'),(35,'00:04'),(0,'23:59')] if j<=f and (a or j==0))
        title='我就刷' if a else '你再划一下'
        bottom='5 分钟' if a else '试试！'
        slide=0 if a else ease((f-56)/15)
        top=label(word,242,WHITE,12,INK,True,11)
        center(layer,top,MID,360-20*slide,(.979+.028*ease(f/58))*pop(f-k,.095)*(1-.16*slide),limit=760)
        text(layer,title,1240-155*slide,115,WHITE,scale=pop(f,.08),angle=2)
        text(layer,bottom,1421-155*slide,186,YELLOW,scale=pop(f-5,.11),angle=2)
        if not a and f>=37:
            # Finger cue and upward swipe travel together on the actual feed.
            p=clamp((f-40)/30); yy=1095-392*ease(p);xx=794-52*ease(p)
            pen=ImageDraw.Draw(layer)
            for dy in (0,55):
                pts=[(xx-33,yy-87+dy),(xx,yy-120+dy),(xx+33,yy-87+dy)]
                pen.line(pts,fill=INK,width=23,joint='curve');pen.line(pts,fill=YELLOW,width=11,joint='curve')
            center(layer,plate('touch.png'),xx,yy+12,.58,alpha=.91)
        return layer
    rays(layer,q,MID,887,14)
    jitter=exp(-q/6)*24*sin(q*2.42)
    center(layer,label('08:01',268,YELLOW,14,INK,True,11),MID+jitter,366-jitter*.64,
           pop(q,.17),angle=-1.25*exp(-q/7)*cos(q),limit=782)
    if a:
        text(layer,'谁把天',1246+jitter,118,WHITE,scale=pop(q),angle=-2)
        text(layer,'刷亮了？！',1420+jitter,161,YELLOW,scale=pop(q-11,.12),angle=-2,limit=860)
    elif q<28:
        text(layer,'完了！',1338+jitter,201,YELLOW,scale=pop(q,.18),angle=-4)
    else:
        text(layer,'早八',1231,129,WHITE,scale=pop(q-28,.11),angle=-2)
        text(layer,'迟到了！',1415,177,YELLOW,scale=pop(q-29,.17),angle=-2)
    return layer


def hook_back(ver,f,night,day):
    hit=99 if ver=='A' else 72
    q=f-hit
    if q<0:
        canvas=background('night',f)
        acc=sum(exp(-(f-k)/4) for k in [35,56,69,79,87,93] if k<=f and ver=='A')
        zoom=1.38+.17*ease(f/hit)+.073*acc
        shift=round((ease((f-59)/13) if ver=='B' else ease((f-93)/6))*1080)
        center(canvas,plate('halo.png'),522,850-shift,1.05)
        center(canvas,night,515,850-shift,zoom,angle=0,smooth=BIC)
        if shift:
            sunrise=background('lagoon',f)
            center(sunrise,day,515,850+1080-shift,1.51)
            seam=round(1388-shift)
            mask=Image.fromarray(np.clip((np.arange(H)-seam+93)*255/186,0,255).astype('uint8').reshape(H,1)).resize(SIZE)
            canvas.paste(sunrise,(0,0),mask)
        for j,(x,y) in enumerate([(143,580),(863,611),(189,815),(815,1106),(693,520),(142,1060)]):
            center(canvas,plate('spark.png'),x,y-shift,(1+sin(.145*f+j*1.28))*.115+.045)
    else:
        canvas=background('lagoon',f)
        zoom=1.43+.31*exp(-q/7)+.093*ease(q/68)
        center(canvas,day,517+13*exp(-q/8)*sin(q*1.58),848,zoom)
        if q<8:
            canvas=Image.blend(canvas,Image.new('RGB',SIZE,'#FFF9DE'),.40*(1-q/8)**2)
    canvas.paste((10,13,33),(0,0,W,H),shade(q<0))
    return canvas


def focus(f,src):
    im=src.copy()
    k=f-180
    if k<45:
        center(im,tag('第二晚',42,INK,YELLOW),MID,203,pop(k))
        text(im,'先开严格模式',347,106,YELLOW,scale=pop(k,.085))
    else:
        center(im,tag('时光林  /  安卓',41),MID,1280,pop(k-45))
        text(im,'严格模式已开启',1412,102,GREEN,scale=pop(k-45,.08))
    ripple(im,k-38,611,879,.83)
    return im


def blocked(f):
    k=f-288
    im=background('forest',k)
    center(im,plate('halo.png'),416,845,1.44,alpha=.37)
    center(im,tag('时光林  /  安卓严格模式',42,INK,GREEN),MID,218)
    if k<48:
        text(im,'刚想偷刷…',380,110,WHITE,scale=pop(k,.085))
    else:
        text(im,'就被拦回来了',380,111,YELLOW,scale=pop(k-48,.12))
    scale=(.88+.038*ease(k/137))*pop(k,.13)
    v=180*exp(-k/4.2)*cos(k*.28)
    center(im,plate('sombra.png'),521,1110+v,1.26,alpha=.5)
    center(im,plate('deny.png'),512,997+v,scale)
    center(im,tag('白名单里的应用照常用',47,WHITE,'#123D34'),509,1520)
    ripple(im,k-123,515,1319,1.14)
    return im


def countdown(f,dial):
    k=f-426
    im=background('lagoon',k)
    center(im,plate('halo.png'),508,837,1.35,alpha=.74)
    center(im,tag('严格专注  /  最后 3 秒',42,WHITE,'#174739'),506,235)
    text(im,'计时还在走',374,108,WHITE,scale=pop(k,.10))
    center(im,plate('sombra.png'),510,944,1.15,alpha=.37)
    r=1.23+ease(k/77)*.045
    center(im,dial,510,897,r)
    center(im,plate('cup.png'),510,897,r*632/1020)
    center(im,plate('num%d.png'%(3-k//26)),511,1453,1.05*pop(k%26,.145))
    return im


def reward(f,src):
    # The previous film contains an animated whale between its two title regions.
    k=f-504
    z=1.22+.085*ease(k/100)+.046*exp(-k/8)
    w=round(1080/z); h=round(1920/z)
    crop=src.crop((540-w//2,960-h//2,540-w//2+w,960-h//2+h)).resize(SIZE,BIC)
    # Keep only the picture. Extend two clean bands to remove the old captions.
    top=round(960-(960-450)*z);bottom=round(960+(1390-960)*z)
    crop.paste(crop.crop((0,top,W,top+4)).resize((W,top+1),BIL),(0,0))
    crop.paste(crop.crop((0,bottom-4,W,bottom)).resize((W,H-bottom+1),BIL),(0,bottom-1))
    center(crop,tag('专注完成  ·  云鲸树',44,WHITE,'#156455'),MID,229,pop(k))
    text(crop,'树上长了条',383,103,WHITE,scale=pop(k,.11))
    text(crop,'鲸鱼？！',1432,148,YELLOW,scale=pop(k-36,.13),angle=2)
    return crop


def endcard(f,im):
    k=f-612
    im=im.convert('RGB')
    im.paste((7,15,29),(0,0,W,H),shade(False))
    center(im,plate('icon.png'),336,257,.238*pop(k,.17))
    text(im,'时光林',259,96,x=573,scale=pop(k,.11))
    if k<58:
        text(im,'专注一次，种一棵树',448,85,YELLOW,limit=850)
    else:
        text(im,'今晚，你几点睡？',446,101,YELLOW,scale=pop(k-58,.077),limit=830)
    return im


def body_frame(f,source=None):
    if f<288:
        src=source or get_frame('Focus.mp4',f-180+46)
        return focus(f,src)
    if f<426:
        return blocked(f)
    if f<504:
        return countdown(f,source or get_frame('ocean.mov',f-426+110,(632,632),True))
    if f<612:
        return reward(f,source or get_frame('old',1081+f-504))
    return endcard(f,source or get_frame('seasons.mp4',2*(f-612)))


def test_frame(v,f):
    if f>=CUT:
        return body_frame(f)
    night=get_frame('night.mov',f if f<100 else 0,(632,632),True)
    day=get_frame('ocean.mov',f,(632,632),True)
    im=hook_back(v,f,night,day)
    layer=overlay(v,f);im.paste(layer,(0,0),layer)
    return im


def preview():
    times=[('A',i) for i in (0,37,78,101,154)]+[('B',i) for i in (0,52,66,76,138)]
    times += [('A',i) for i in (183,222,231,256,286,292,376,416,440,498,510,552,606,636,742)]
    sheet=Image.new('RGB',(5*240,5*450),'#171B23');pen=ImageDraw.Draw(sheet)
    for j,(v,k) in enumerate(times):
        frame=test_frame(v,k); x=j%5*240;y=j//5*450
        sheet.paste(frame.resize((238,423),LZ),(x,y));pen.text((x+4,y+424),f'{v}  {k}    {k/60:.2f}s',font=font(16),fill='white')
    sheet.save(WORK/'boards.jpg',quality=94)


HOOKS = {'A':'A-我就刷5分钟','B':'B-你再划一下试试'}
BODY = '共用产品段-10.2s.mp4'


def render_stream(path, alpha=False, sound=None):
    cmd=[FF,'-hide_banner','-loglevel','error','-y','-f','rawvideo','-pix_fmt',
         'rgba' if alpha else 'rgb24','-s','1080x1920','-framerate','60','-i','-']
    if sound:
        cmd.extend(['-i',str(sound),'-c:a','pcm_s16le'])
    if alpha:
        cmd.extend(['-c:v','qtrle','-pix_fmt','argb','-threads','3'])
    else:
        cmd += ['-vf','scale=out_color_matrix=bt709:out_range=tv,format=yuv420p,setsar=1',
                '-c:v','libx264','-threads','7','-preset','fast','-crf','15','-profile:v','high',
                '-level','4.2','-maxrate','22M','-bufsize','32M','-g','60','-keyint_min','60',
                '-sc_threshold','0','-colorspace','bt709','-color_primaries','bt709',
                '-color_trc','bt709','-video_track_timescale','60000']
    return sp.Popen(cmd+[str(path)],stdin=sp.PIPE)


def close(proc):
    proc.stdin.close()
    if proc.wait():
        raise RuntimeError('Encoder failed')


def body():
    p=render_stream(WORK/'body.mp4')
    schedule=[(180,288,'Focus.mp4',46,SIZE,False,None), (288,426,None,0,None,False,None),
              (426,504,'ocean.mov',110,(632,632),True,None),
              (504,612,'old',1081,SIZE,False,None),
              (612,NFR,'seasons.mp4',0,SIZE,False,None)]
    try:
        for start,end,name,offset,size,alpha,vf in schedule:
            if name=='seasons.mp4':
                frames=islice(frame_stream(name,0,2*(end-start),size),0,None,2)
            else:
                frames=frame_stream(name,offset,end-start,size,alpha,vf) if name else [None]*(end-start)
            for f,src in enumerate(frames,start):
                im=body_frame(f,src)
                p.stdin.write(im.tobytes())
                if f%60==0:
                    print('body',f,flush=True)
    finally:
        close(p)
    print('body complete',flush=True)


def intro(version):
    p=render_stream(WORK/(version+'.mp4'))
    q=render_stream(OUTPUT/(HOOKS[version]+'-透明字幕.mov'),True,sound=OUTPUT/'Tracks'/(version+'-hook.wav'))
    night=frame_stream('night.mov',0,99 if version=='A' else 72,(632,632),True)
    days=frame_stream('ocean.mov',0,CUT,(632,632),True)
    try:
        for f,day in enumerate(days):
            src=next(night,None)
            canvas=hook_back(version,f,src,day)
            ov=overlay(version,f)
            q.stdin.write(ov.tobytes()); canvas.paste(ov,(0,0),ov)
            p.stdin.write(canvas.tobytes())
            if f%30==0:
                print(version,f,flush=True)
    finally:
        close(p);close(q)
    print(version,'intro complete',flush=True)


def mux():
    def save(source, wav, target):
        sp.run([FF,'-y','-v','error',*source,'-i',str(OUTPUT/'Tracks'/wav),'-map','0:v:0',
                '-map','1:a:0','-c:v','copy','-c:a','aac','-ar','48000','-b:a','224k',
                '-map_metadata','-1','-movflags','+faststart','-video_track_timescale','60000',
                str(OUTPUT/target)],check=True)
    save(['-i',str(WORK/'body.mp4')],'body.wav',BODY)
    for v in HOOKS:
        lst=WORK/(v+'.ffconcat')
        lst.write_text(f"ffconcat version 1.0\nfile '{v}.mp4'\nduration 3.0\nfile 'body.mp4'\n",encoding='utf8')
        save(['-f','concat','-safe','1','-i',str(lst)],v+'-mix.wav',HOOKS[v]+'-节奏预览.mp4')


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('step', choices=['preview','audio','A','B','body','mux','all'])
    args=parser.parse_args()
    OUTPUT.mkdir(exist_ok=True,parents=True)
    WORK.mkdir(exist_ok=True,parents=True)
    for step in (['audio','body','A','B','mux'] if args.step=='all' else [args.step]):
        if step=='preview':
            preview()
        elif step=='audio':
            mix(STUDIO,WORK/'resources',OUTPUT/'Tracks')
        elif step in HOOKS:
            intro(step)
        elif step=='body':
            body()
        elif step=='mux':
            mux()

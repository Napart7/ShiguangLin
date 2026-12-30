"""Check frame rates, video sequence identity, transparency, soundtrack and preview cuts."""
import json
import subprocess as sp
import numpy as np
from PIL import Image, ImageDraw
from recut import HOOKS, BODY, OUTPUT, WORK, font
from soundtrack import FF, NFR, CUT, SAMPLES, audio, meter


def check(path, count, transparent):
    cmd=[FF, '-hide_banner', '-nostats', '-xerror', '-i', str(path), '-an', '-map', '0:v:0',
         '-vf', 'alphaextract,scale=108:192' if transparent else 'format=yuv420p',
         '-threads', '4', '-f', 'framemd5', '-']
    r=sp.run(cmd, capture_output=True, check=True)
    meta=r.stderr.decode(errors='ignore')
    hashes=[row.split(',')[-1].strip() for row in r.stdout.decode().splitlines() if not row.startswith('#')]
    assert len(hashes)==count,(path,len(hashes))
    assert '1080x1920' in meta and '60 fps' in meta and '48000 Hz, stereo' in meta,meta
    assert ('argb' if transparent else 'yuv420p') in meta
    assert ('pcm_s16le' if transparent else 'aac (LC)') in meta
    assert '#tb 0: 1/60' in r.stdout.decode()
    track=audio(path)
    assert abs(len(track)-count*SAMPLES)<1024 and abs(track).max()<1.0
    if transparent:
        alpha=sp.check_output([FF,'-v','error','-ss','0.5','-i',str(path),'-vf','alphaextract',
                              '-frames:v','1','-f','rawvideo','-pix_fmt','gray','-'])
        a=np.frombuffer(alpha,'uint8').reshape(1920,1080)
        assert a.min()==0 and a.max()==255 and (a[580:1100,155:840]==0).mean()>.98
    else:
        payload=path.read_bytes()
        assert 0<payload.find(b'moov')<payload.find(b'mdat')
    stats={'frames':len(hashes),'different_frames':len(set(hashes)),'seconds':round(count/60,3),
           'fps':60,'size':[1080,1920],'alpha':transparent,'sample_rate':48000,
           'integrated_lufs_and_dbtp':meter(path)}
    print(path.name,stats,flush=True)
    return stats,hashes


def board():
    size=(252,448)
    sheet=Image.new('RGB',(4*272+20,3*517+105),'#101629')
    draw=ImageDraw.Draw(sheet)
    draw.text((20,13),'时光林   /   前三秒对比',font=font(38),fill='#FFFEED')
    draw.text((729,32),'9:16     60 FPS     13.2 s',font=font(24),fill='#AFBACC')
    for j,(v,points) in enumerate([('A',[0,57,79,133]),('B',[0,57,79,133]),('B',[260,365,546,749])]):
        for i,f in enumerate(points):
            p=OUTPUT/(HOOKS[v]+'-节奏预览.mp4')
            buf=sp.check_output([FF,'-v','error','-ss',f'{f/60:.7f}','-i',str(p),'-frames:v','1',
                                '-vf','scale=252:448:flags=lanczos','-f','rawvideo','-pix_fmt','rgb24','-'])
            pic=Image.frombytes('RGB',size,buf)
            x,y=20+i*272,92+j*517
            sheet.paste(pic,(x,y))
            draw.text((x+3,y+454), ('共用' if j==2 else v)+f'   {f/60:.2f} s',font=font(23),fill=['#FFE554','#8BF2B2','#FFFEEB'][j])
    sheet.save(OUTPUT/'前三秒对比.jpg',quality=96,subsampling=0)


def verify():
    report={}
    report[BODY],base=check(OUTPUT/BODY,NFR-CUT,False)
    for v,name in HOOKS.items():
        movie=name+'-节奏预览.mp4'
        layer=name+'-透明字幕.mov'
        report[movie],codes=check(OUTPUT/movie,NFR,False)
        report[layer],_=check(OUTPUT/layer,CUT,True)
        assert base==codes[CUT:],movie
        assert len(set(codes[:CUT]))>160
        assert all(np.isfinite(report[movie]['integrated_lufs_and_dbtp']))
    a,b=[audio(OUTPUT/'Tracks'/f'{v}-mix.wav') for v in HOOKS]
    assert np.array_equal(a[CUT*SAMPLES:],b[CUT*SAMPLES:])
    assert np.array_equal(a[CUT*SAMPLES:],audio(OUTPUT/'Tracks'/'body.wav'))
    report['identical_picture_after_frame_179']=True
    report['identical_pcm_after_3s']=True
    (WORK/'checks.json').write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8')
    print('all media checks passed',flush=True)

if __name__=='__main__':
    board()
    verify()

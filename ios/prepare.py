"""Collect only public web assets. Run from any directory on Windows or macOS."""
from pathlib import Path
import hashlib, json, shutil, subprocess
from PIL import Image

ROOT=Path(__file__).resolve().parents[1]
SITE=ROOT/'build'/'iphone-site'
SRC=ROOT/'res'/'drawable-nodpi'
def prepare():
    SITE.mkdir(parents=True,exist_ok=True)
    media=SITE/'art'
    media.mkdir(exist_ok=True)
    for f in (ROOT/'iphone').iterdir():
        if f.suffix in {'.js','.html','.css','.webmanifest'}:
            shutil.copyfile(f,SITE/f.name)
    for pattern in ('tree*.webp','valley.webp','sunset.webp','starlight.webp','grove_*.webp'):
        for f in SRC.glob(pattern):shutil.copyfile(f,media/f.name)
    icon=Image.open(SRC/'icon.png').convert('RGBA')
    bg=Image.new('RGB',icon.size,'#f8f9f1')
    bg.paste(icon,mask=icon.getchannel('A'))
    for size in (180,192,512):
        bg.resize((size,size),Image.Resampling.LANCZOS).save(media/f'icon{size}.png')
    ff=shutil.which('ffmpeg')
    if not ff:
        import imageio_ffmpeg
        ff=imageio_ffmpeg.get_ffmpeg_exe()
    for name in ('drizzle','ocean','pines'):
        src=ROOT/'res'/'raw'/(name+'.ogg')
        dst=media/(name+'.m4a')
        if not dst.exists() or dst.stat().st_mtime<src.stat().st_mtime:
            subprocess.run([ff,'-v','error','-y','-i',str(src),'-map_metadata','-1','-c:a','aac','-b:a','96k','-movflags','+faststart',str(dst)],check=True)
    (SITE/'.nojekyll').write_text('',encoding='ascii')
    items=['./']+[p.relative_to(SITE).as_posix() for p in sorted(SITE.rglob('*')) if p.is_file() and p.name not in ('sw.js','files.json','.nojekyll')]
    (SITE/'files.json').write_text(json.dumps(items),encoding='utf8')
    worker=SITE/'sw.js'
    version=hashlib.sha256()
    for name in items[1:]+['sw.js']:
        version.update(name.encode())
        version.update((SITE/name).read_bytes())
    worker.write_text(worker.read_text('utf8').replace('sgl-iphone-1.7.0-1','sgl-iphone-'+version.hexdigest()[:16]),'utf8')
    print('Prepared',len(items),'offline resources')
if __name__=='__main__':prepare()

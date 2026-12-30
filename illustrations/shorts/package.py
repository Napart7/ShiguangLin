"""Assemble a self-contained editing package from the verified MP4 and MOV files."""
import argparse
from pathlib import Path
import shutil
import subprocess as sp
import zipfile
from recut import CUT, OUTPUT, WORK, BODY, HOOKS, frame_stream, hook_back, render_stream, close


def prepare():
    directory=WORK/'Studio-v2'
    media=directory/'Media'
    tracks=directory/'Tracks'
    media.mkdir(exist_ok=True,parents=True)
    tracks.mkdir(exist_ok=True,parents=True)
    shutil.copy2(OUTPUT/BODY,media/'body.mp4')
    shutil.copy2(OUTPUT/'Tracks/music.wav',tracks/'music.wav')
    for v, name in HOOKS.items():
        for bus in ['mix','voice','effects']:
            file=f'{v}-{bus}.wav'
            shutil.copy2(OUTPUT/'Tracks'/file,tracks/file)
        shutil.copy2(OUTPUT/(name+'-透明字幕.mov'),media/(v+'-type.mov'))
        p=render_stream(media/(v+'-base.mp4'))
        night=frame_stream('night.mov',0,99 if v=='A' else 72,(632,632),True)
        try:
            for f,day in enumerate(frame_stream('ocean.mov',0,CUT,(632,632),True)):
                p.stdin.write(hook_back(v,f,next(night,None),day).tobytes())
        finally:
            close(p)
    return directory


def verify_timelines(directory):
    """Catch an inactive scene rendering its first frame instead of advancing."""
    from PIL import Image

    def samples(version):
        result = []
        for frame in (1, 80, 134, 181, 390, 792):
            with Image.open(directory.parent / f'test-{version}-{frame}.png') as image:
                result.append(image.convert('RGB').tobytes())
        if len(set(result)) != len(result):
            raise RuntimeError(f'Frozen scene in {version} timeline')
        return result

    a, b = samples('A'), samples('B')
    if a[1] == b[1] or a[3:] != b[3:]:
        raise RuntimeError('Unexpected difference between the two timelines')


def package(directory,blender):
    cmd=[str(blender),'-b','--factory-startup','--python-exit-code','1','-P',
         str(Path(__file__).with_name('timeline.py')),'--',str(directory)]
    sp.run(cmd,check=True)
    verify_timelines(directory)
    (directory/'使用说明.txt').write_text(
        '时光林短片剪辑工程  ·  竖屏 1080 × 1920，60 帧，13.2 秒\n\n'
        '完整解压，保留 Media 和 Tracks 目录。用 Blender 5.2 打开 ShiguangLin-v2.blend。\n'
        '场景 B 在 1.20 秒跳到早上，场景 A 在 1.65 秒跳到早上。两版从第 181 帧切入同一个产品段。\n'
        '前 3 秒用时光林原有的夜景与云鲸树预览节奏。第 5 轨是画面，第 6 轨是透明时钟与字幕。\n'
        '第 1 轨是完整混音。单独调整旁白、音效或音乐时，先静音第 1 轨，再打开第 2 至 4 轨。\n'
        '在其他剪辑软件中，Media 内的 type.mov 文件已带 3 秒声音，body.mp4 已带产品段声音。请勿重复叠加混音。\n',encoding='utf-8-sig')
    destination=OUTPUT/'时光林-双开场剪辑工程.zip'
    with zipfile.ZipFile(destination,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=4) as archive:
        for p in sorted(directory.rglob('*')):
            if p.is_file() and p.suffix in {'.mp4','.wav','.mov','.blend','.txt'}:
                archive.write(p, p.relative_to(directory.parent))
    with zipfile.ZipFile(destination) as z:
        assert z.testzip() is None and len(z.namelist())==14, z.namelist()
        print('Package verified', destination.name, len(z.namelist()))


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('blender',type=Path)
    parser.add_argument('--reuse',action='store_true',help='Reuse prepared media for an editor-only change')
    args=parser.parse_args()
    package(WORK/'Studio-v2' if args.reuse else prepare(),args.blender)

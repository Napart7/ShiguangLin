"""Render the spoken lines with a standard Mandarin narrator. No reference voices."""
import asyncio
from pathlib import Path
import sys
import edge_tts

LINES = {
    'a': ('我就刷五分钟。', '+21%', '+0Hz'),
    'a2': ('谁把天刷亮了？！', '+20%', '+16Hz'),
    'b': ('你再划一下试试！', '+21%', '+5Hz'),
    'b2': ('完了！早八迟到了！', '+25%', '+18Hz'),
    'night': ('今晚，先开严格模式。', '+24%', '+0Hz'),
    'stop': ('刚想偷刷，就被拦回来了。', '+20%', '+7Hz'),
    'tick': ('计时还在走。', '+21%', '+0Hz'),
    'whale': ('树上，长了条鲸鱼？！', '+17%', '+16Hz'),
    'end': ('时光林。今晚，你几点睡？', '+16%', '+2Hz'),
}

async def render(folder):
    folder.mkdir(exist_ok=True, parents=True)
    for key, (text, rate, pitch) in LINES.items():
        path = folder / (key + '.mp3')
        if path.is_file() and path.stat().st_size > 1100:
            continue
        for attempt in range(3):
            try:
                voice = edge_tts.Communicate(text, 'zh-CN-XiaoxiaoNeural', rate=rate, pitch=pitch)
                await asyncio.wait_for(voice.save(str(path)), timeout=20)
                print(key, path.stat().st_size, flush=True)
                break
            except Exception as err:
                print(key, type(err).__name__, flush=True)
                if attempt == 2:
                    raise RuntimeError('Could not synthesize ' + key) from None
                await asyncio.sleep(attempt + 1)

if __name__ == '__main__':
    asyncio.run(render(Path(sys.argv[1])))

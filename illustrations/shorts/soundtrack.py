"""Mix the two voice cuts against the studio's existing score and foley."""
import json
import subprocess as sp
import re
import numpy as np
import imageio_ffmpeg as ff

FF = ff.get_ffmpeg_exe()
RATE = 48000
SAMPLES = 800  # per 60 Hz frame
NFR = 792
CUT = 180


def audio(path, channels=2):
    raw = sp.check_output([FF, '-v', 'error', '-i', str(path), '-ac', str(channels),
                           '-ar', str(RATE), '-f', 'f32le', '-'])
    return np.frombuffer(raw, '<f4').reshape(-1, channels)


def save(path, x):
    sp.run([FF, '-v', 'error', '-y', '-ar', str(RATE), '-ac', '2', '-f', 'f32le',
            '-i', '-', '-c:a', 'pcm_s24le', str(path)], input=x.astype('<f4').tobytes(), check=True)


def meter(path):
    r = sp.run([FF, '-v', 'info', '-nostats', '-i', str(path), '-vn', '-af',
                'loudnorm=I=-16:TP=-1.5:LRA=9:print_format=json', '-f', 'null', '-'],
               capture_output=True, check=True)
    obj = json.loads(re.search(r'\{[^{}]*"input_i"[^{}]*\}', r.stderr.decode(errors='ignore'))[0])
    return float(obj['input_i']), float(obj['input_tp'])


def fade(a, left=.005, right=.018):
    t = np.arange(len(a)) / RATE
    return a * (np.minimum(1, t / left) * np.minimum(1, t[::-1] / right))[:, None]


def gain(db):
    return 10 ** (db / 20)


def mix(studio, voices, dest):
    dest.mkdir(exist_ok=True, parents=True)
    foley, score = [audio(studio / 'Audio' / (n + '.wav')) for n in ('foley', 'score')]
    assert len(score) == len(foley) == RATE * 30
    for version in ['A', 'B']:
        voice, fx, music = np.zeros((3, SAMPLES * NFR, 2), 'float64')

        def put(track, seconds, a):
            k = round(seconds * RATE)
            track[k:k + len(a)] += a[:len(track)-k]

        def speech(n, frame, end):
            a = audio(voices / (n + '.mp3'), 1)[:, 0]
            loc = np.flatnonzero(abs(a) > .004)
            a = a[max(0, loc[0]-800):loc[-1]+1500]
            avail = (end-frame) * SAMPLES
            if len(a) > avail:
                result = sp.check_output([FF, '-v', 'error', '-f', 'f32le', '-ar', str(RATE), '-ac', '1',
                                          '-i', '-', '-af', 'atempo=%.5f' % (len(a)/avail*1.015),
                                          '-f', 'f32le', '-'], input=a.tobytes())
                a = np.frombuffer(result, '<f4')[:avail]
            a = a * (.137 / np.sqrt(np.mean(a*a)))
            a = .72 * np.tanh(a / .72)
            put(voice, frame/60, fade(a[:, None], .006, .014))
            print(version, n, 'speech frames', frame, round(frame + len(a)/SAMPLES, 1))

        def effect(at, src, dur, level, fadein=.003, fadeout=.025):
            a = foley[round(src * RATE):round((src + dur) * RATE)]
            put(fx, at/60, fade(a, fadein, fadeout) * (gain(level)/max(.001, np.max(abs(a)))))

        def bump(fr, peak):
            t = np.arange(round(.24*RATE))/RATE
            wave = np.sin(2*np.pi*(59*t + 5.6*(1-np.exp(-42*t)))) * np.exp(-19*t)
            put(fx, fr/60, fade(wave[:, None], .001, .035) * peak)

        def ring(fr):
            t = np.arange(round(.18*RATE))/RATE
            tone = sum(w*np.cos(2*np.pi*hz*t) for hz,w in [(978,.62),(1453,.22),(2628,.13),(4230,.03)])
            put(fx, fr/60, fade((tone*np.exp(-14*t))[:,None],.002,.04)*.17)

        if version == 'A':
            speech('a', 2, 70)
            speech('a2', 107, 177)
            for j, fr in enumerate([0, 35, 56, 69, 79, 87, 93]):
                effect(fr, [14.994, 15.994, 16.994][j%3], .097, -12+j*.48)
            hit = 99
        else:
            speech('b', 1, 67)
            speech('b2', 75, 179)
            effect(0, 12.071, .19, -9)
            effect(43, 5.58, .47, -17, .065, .06)
            hit = 72
        effect(hit-17, 11.73, .28, -15, .04, .03)
        bump(hit, .43)
        for fr in [hit, hit+7, hit+25, hit+32]:
            ring(fr)
        effect(hit, 18.003, .71, -14, .004, .19)
        effect(163, 2.66, .28, -17, .045, .08)
        speech('night', 182, 282)
        speech('stop', 295, 419)
        speech('tick', 432, 498)
        speech('whale', 509, 606)
        speech('end', 618, 787)
        effect(180, 8.99, 1.78, -18, .012, .075)
        effect(220, 10.47, .15, -10)
        effect(270, 11.72, .34, -17, .052, .04)
        effect(288, 12.07, .23, -9)
        bump(288, .31)
        effect(412, 14.41, .2, -11)
        for j in range(3):
            effect(426 + 26*j, 14.995+j, .165, -11)
        effect(483, 17.45, .49, -17, .04, .05)
        effect(504, 18, 2.2, -13, .007, .28)
        effect(612, 21, 3, -17, .007, .35)
        put(music, 3, fade(score[round(12.6*RATE):round(19.8*RATE)],.12,.19) * .43)
        put(music, 10.2, fade(score[27*RATE:], .07, .36) * .50)
        master = .84*np.tanh((voice + fx + music)*1.07/.84)
        for key, track in [('voice',voice), ('effects',fx), ('mix',master)]:
            save(dest/f'{version}-{key}.wav',track)
        print(version,'integrated LUFS and true peak',meter(dest/f'{version}-mix.wav'))
        if version == 'A':
            save(dest/'music.wav',music)
            save(dest/'body.wav',master[CUT*SAMPLES:])
            shared = master[CUT*SAMPLES:].copy()
        else:
            assert np.array_equal(shared, master[CUT*SAMPLES:])
        save(dest/f'{version}-hook.wav', master[:CUT*SAMPLES])

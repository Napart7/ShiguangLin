# 环境音录音与授权

三段自然声均来自 Freesound，作者以 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) 发布，可复制、编辑和分发。各段统一导出为 48 kHz Ogg Vorbis。下表中的时长和积分响度均取自实际打包的文件。

| 环境音 | 作者 | 声道 | 循环时长 | 响度 |
| --- | --- | --- | --- | --- |
| [细雨](../res/raw/drizzle.ogg) | jmbphilmes | 单声道 | 88 秒 | −29.6 LUFS |
| [松涛](../res/raw/pines.ogg) | nicotep | 立体声 | 106 秒 | −29.7 LUFS |
| [海浪](../res/raw/ocean.ogg) | jackmichaelking | 立体声 | 81 秒 | −30.0 LUFS |

[TimerService](../src/app/shiguanglin/local/TimerService.java) 使用一个 Android `MediaPlayer` 从本地资源循环播放。切换时释放旧播放器，重复选择当前声音不会从头播放。选择安静、进入休息或结束专注后停止播放。

## 细雨

时光林的「细雨」取自 jmbphilmes 在 Freesound 发布的 [Rain light 2 (rural)](https://freesound.org/people/jmbphilmes/sounds/200273/)。作者于 2013 年 9 月在巴西乡间使用 Sennheiser ME66 麦克风和 Tascam HD-P2 录音机录下这段小雨，以 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) 发布，允许复制、修改和分发。

本项目使用 Freesound 的[高质量 Ogg 预览文件](https://cdn.freesound.org/previews/200/200273_2322692-hq.ogg)作为处理源。该文件的 SHA-256 为

```text
de245848efb46dd4b5c6a19ff20def6e2bcf78071966fb10faed10a9c8a1c95b
```

截取第 2 秒至第 93 秒的录音，将首尾各 3 秒等功率交叉淡化，整体增益提高 23 dB，编码为 48 kHz 单声道 Ogg Vorbis，循环时长 88 秒。

## 松涛

nicotep 于 2024 年 3 月在希腊加夫多斯岛的松林中录下风吹松针的声音。作品为 [GAVDOS_Another_Dry_Wind_Pine_Trees](https://freesound.org/people/nicotep/sounds/843926/)，[源文件为 Freesound 高质量 Ogg 预览](https://cdn.freesound.org/previews/843/843926_7529214-hq.ogg)。

截取第 2 至 112 秒，首尾 4 秒等功率交叉淡化，整体增益提高 20 dB。源文件 SHA-256 为

```text
fa76f76a87183f6208c28c71fb52838caeb97ae1a5ab000536764295f4893f07
```

## 海浪

jackmichaelking 在英国埃塞克斯郡 Walton-on-the-Naze 海滩录下冬日傍晚的浪声和泡沫声。作品为 [Gentle ocean waves fizzing bubbles 2.WAV](https://freesound.org/people/jackmichaelking/sounds/610325/)，[原始处理素材为 Ogg 预览](https://cdn.freesound.org/previews/610/610325_6089496-hq.ogg)。

从 96 kHz 重采样至 48 kHz，截取第 1 至 85 秒，首尾 3 秒等功率交叉淡化，整体增益降低 4.5 dB。源文件 SHA-256 为

```text
cf82e38fd4409dfae4a5795ee8ce19608a7de3b72484f01818ae8ff3e056e1ac
```

松涛和海浪均从交叉段之外的中点开始循环，以保留接缝两侧连续的原始采样。两段均采用 libvorbis 质量等级 3 编码。

# 时光林竖屏短片

两版均为 1080 × 1920、60 fps、13.2 秒。前 3 秒用项目已有的星月桂和云鲸树实录做节奏预览。透明片头包含时钟、字幕与独立声音。

| 版本 | 首屏 | 反转 |
| --- | --- | --- |
| A | 我就刷 5 分钟 | 时间加速，1.65 秒跳到早上 08:01 |
| B | 你再划一下试试 | 上划一次，1.20 秒从 23:59 跳到 08:01 |

第 180 帧起（从 0 计数）共用相同的安卓严格模式、名单外提示、倒计时、云鲸树和四季林地。混音使用工作室原有的《一颗种子》与拟音，叠加闹钟和普通话合成旁白。

## 重建

在项目根目录运行。需要 Python、Pillow、numpy、imageio-ffmpeg，以及 Windows 自带的 Impact 和 Noto Sans SC 可变字体。合成旁白需要 edge-tts 和网络。打包可编辑的时间线需要 Blender 5.2。

原始媒体保存在本地工作室工程中。Git 仓库不包含这些大文件。重建前准备好以下两个路径。

- `build/film60/ShiguangLin-Studio-60fps/`，包含 60 帧工程中的 `Audio` 和 `Media`。
- `dist/ShiguangLin-Promo-v1-60fps.mp4`，使用其中的云鲸树动画。

```powershell
python illustrations/shorts/narration.py build/HookStudio/resources
python illustrations/shorts/recut.py all
python illustrations/shorts/verify.py
python illustrations/shorts/package.py "C:/Program Files/Blender Foundation/Blender 5.2/blender.exe"
```

`narration.py` 会复用已经存在的旁白。修改台词后请先将对应的 MP3 移出缓存目录。`recut.py preview` 可单独生成分镜联系表。`verify.py` 会逐帧解码，核对帧数和两版共用画面，检查透明层、混音和音频峰值。

交付文件保存在 `dist/ShiguangLin-Shorts-v2/`，包括视频、透明字幕、对比图、分轨和可独立解压的双场景剪辑工程。工程使用从 1 开始的帧号，产品段第一帧是 181。

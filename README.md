<p align="center">
  <img src="docs/images/focus-guard.png" width="100%" alt="时光林安卓严格模式：白名单里的词典照常用，切到名单外应用时出现全屏提示，专注计时继续">
</p>

<p align="center">
  <strong>时光林 · 帮你管住刷手机冲动的专注计时器</strong><br>
  ShiguangLin keeps study apps available and blocks distracting apps during Android focus sessions.<br>
  Android 8.0 及以上 · 应用白名单 · 离线计时 · 无广告
</p>

<p align="center">
  <a href="https://github.com/Napart7/ShiguangLin/releases/latest/download/ShiguangLin.apk"><strong>下载安卓 APK</strong></a>
  &nbsp; · &nbsp;
  <a href="https://napart7.github.io/ShiguangLin/">体验网页计时</a>
  &nbsp; · &nbsp;
  <a href="https://github.com/Napart7/ShiguangLin/releases">选择版本</a>
  &nbsp; · &nbsp;
  <a href="docs/BUILD.md">构建与测试</a>
  &nbsp; · &nbsp;
  <a href="https://github.com/Napart7/ShiguangLin/issues">反馈问题</a>
</p>

## 只想查个单词，怎么又刷了半小时？

用手机读外文书，离不开阅读器和词典。开始前，把这两个应用加入白名单，设好 25 分钟，点 **严格模式**。

这 25 分钟里，阅读、查词都照常。顺手点开名单外的短视频应用，时光林就会显示全屏提醒。点 **返回时光林**，还是刚才那次专注，计时一直在走。

应用白名单和全屏拦截仅限安卓，首次使用需授权。通话和系统设置仍可用。[查看设置与限制](#给需要的应用留个入口) · [查看分屏实测](docs/images/strict-1.7.2.png)

觉得时光林对你有用，欢迎点 **Star** 收藏这个项目。

---

## iPhone 测试版

[用 Safari 直接打开](https://napart7.github.io/ShiguangLin/) · [下载未签名 IPA](https://github.com/Napart7/ShiguangLin/releases/download/iphone-v1.7.0/ShiguangLin-iPhone-1.7.0-Unsigned.ipa) · [安装和数据迁移说明](docs/IOS.md)

iOS 16 及以上可用 Sideloadly 或 AltStore Classic 个人签名安装。也可以在 Safari 分享菜单中选择“添加到主屏幕”。时光林支持专注计时、20 种树、四季林地、统计、离线环境音、安卓备份导入导出和同一套云端排行榜。iOS 上需要手动使用系统“引导式访问”限制切换应用，不支持安卓的悬浮拦截及白名单。

以下为安卓版本说明。iPhone 测试版单独发布，安卓的检查更新仍获取最新正式版。

## 1.7.4 · 刚打开白名单应用就切走

从计时页打开词典，立刻切到短视频。即便两个应用的切换记录在同一毫秒到达，时光林也会核对哪个应用已经退出。计时继续，提示页只留一个 **返回时光林** 按钮。切回词典，提示会撤下。

专注期间由前台计时服务持续检查。仍遇到漏拦时，可以打开 **设置 → 增强识别 → 前往无障碍设置**，自行选择是否开启「时光林 · 增强识别」。它默认关闭。系统的使用情况记录延迟时，时光林可以用窗口切换事件补充判断。

[查看 Android 17 快切实测](docs/images/strict-1.7.4.png) · [vivo 拦截自检图解](docs/images/strict-selfcheck-1.7.4.png) · [复测步骤和适用范围](docs/BUILD.md#strict-174)

## 1.7.3 · 后台恢复后继续拦截

从白名单应用切到名单外应用时，旧版偶尔只剩计时在走。现在，Android 回收时光林进程并重启计时服务后，时光林会重新判断哪个窗口正在使用，继续按本次专注的白名单检查。

在计时页点 **拦截自检**，可以查看服务、权限和两项次数。如果刚才没有出现提示，先回到这里看看时光林有没有识别到名单外应用，以及提示窗有没有获得焦点。统计只保留在本次进程的内存中，不保存应用名称。

[查看 Android 17 新旧版实测对照](docs/images/strict-1.7.3.png) · [Android 15 至 17 复测记录与限制](docs/BUILD.md#strict-173)

## 1.7.2 · 严格专注

从白名单应用切到名单外应用时，时光林会核对当前页面和最近的切换记录。分屏时，两个窗口可能同时处于活动状态。检测到名单外应用仍在另一侧运行时，全屏提示会覆盖两侧，点**返回时光林**可回到原计时页。此次更新沿用原有权限。

[查看新旧版实测对照](docs/images/strict-1.7.2.png) · [复测步骤与适用范围](docs/BUILD.md#strict-172)

## 1.7 · 多线路更新

进入 **设置 → 检查软件更新**。时光林会并行查询正式版，发现新版后自动选线下载。更新页显示线路和进度。遇到超时、持续低速、断线或文件损坏会自动重试其他线路。所有线路都失败时可以点 **重新检查**。

已安装的 1.6 和更早版本仍沿用旧版更新方式。如果首次升级很慢，可以使用 [中转下载 1.7](https://gh-proxy.org/https://github.com/Napart7/ShiguangLin/releases/download/v1.7/ShiguangLin.apk) 或 [备用中转](https://gh-proxy.com/https://github.com/Napart7/ShiguangLin/releases/download/v1.7/ShiguangLin.apk)。手动下载请核对 APK 的 SHA-256，保留原应用并直接覆盖安装。安装 1.7 后，应用内更新全程走中转。

```text
91404562ce8c3926e1d85a673ddc4b359b2cd405ba44c3f8e9ab6e3c11f998b1
```

## 1.6 · 云端排行榜和全屏拦截

在 **统计 → 云端排行榜** 切换树木数量、专注时长和持之以恒三个榜单。按北京时间每天累计专注满 **60 分钟** 算一天，跨午夜的专注分到两天。今天尚未达标时保留昨天的连续天数，漏掉完整一天后归零。个人每日目标不改变统一门槛。点参榜人的名字即可查看各树种的数量。

![时光林全屏拦截与排行榜示例](docs/images/preview-1.6.jpg)

浏览公开成绩无需登录。参榜者用自己的 GitHub 账号确认发布汇总成绩，其他人刷新就能看到。数据存放在 [Napart7/ShiguangLin 的公开 Issues](https://github.com/Napart7/ShiguangLin/issues)。[参榜、更新、退出及隐私说明](docs/BOARD.md)

正计时和倒计时都使用首页常驻的绿色**严格模式**按钮。首次使用按提示授权。打开名单外的普通应用，时光林会显示全屏拦截，只留**返回时光林**一个按钮。拦截期间继续计时，切换应用不会使树苗枯萎。专注时不能暂停，休息时可以暂停。

## 环境音和应用内更新

点右上角的**环境音**，可以选择巴西乡间的细雨、希腊松林的风声或英国海滩的海浪。三段[实地录音](docs/AUDIO.md)已随应用打包，断网也能循环播放。选择**安静**可随时停止声音。

当前安卓源码为 1.7.4。页面顶部的下载链接始终指向 GitHub 已发布的正式版。

## iPhone 版

[下载未签名 IPA](https://github.com/Napart7/ShiguangLin/releases/download/iphone-v1.7.1/ShiguangLin-iPhone-1.7.1-Unsigned.ipa) · [iPhone 安装说明](docs/IOS.md)

iPhone 版是本地原生应用包，保留计时、20 种树、四季林地、统计、后台环境音、系统通知、导入导出和云端排行榜。IPA 需要使用你自己的 Apple 账号，通过 Sideloadly、AltStore、SideStore 或 Xcode 重新签名后安装。iOS 的严格专注使用系统“引导式访问”。Safari 网页版只是备用体验，原生 IPA 才提供系统通知和后台音频会话。

## 1.4.1 · 林地排列

每片林地最多种 15 棵，按照下方种植记录的顺序从左到右、从上到下排列。每行居中，行与行之间尽量只差一棵。6 棵分成两行各 3 棵，种满时排成 3 行各 5 棵。增删记录后会自动重新排列，切换季节时位置保持不变。

## 1.4 · 林地四季

进入**林地**，可以看到春天的花瓣、夏夜的萤火、秋天的落叶和冬天的飘雪。默认按手机本地日期自动换季，3–5 月为春季，6–8 月为夏季，9–11 月为秋季，12 月至次年 2 月为冬季。无需读取日历事件。

![同一片林地在春、夏、秋、冬的画面与切换按钮](docs/images/seasons.jpg)

点风景下的**春、夏、秋、冬**可固定季节，重启后仍会保留。点**自动**即可恢复跟随日期。切换季节会保留树种、名字、位置和种植记录。在**设置 → 树木动效**里可以同时关闭树木和四季动画。

在**专注 → 环境音 → 细雨**中可以听到 jmbphilmes 在巴西乡间录下的雨声。录音已包含在安装包中，专注时可离线循环播放。[录音来源和 CC0 授权](docs/AUDIO.md)

## 1.3 · 会动的森林

![星月桂、灯火树屋和云鲸树的表盘动效实录](docs/images/motion.gif)

星月桂的枝头挂着随风摆动的星星。黄昏时，灯火树屋的窗灯和萤火交替亮起。云鲸树的树冠里，鲸鱼摆尾、眨眼，水花落回云层。

[查看高清动效实录](https://github.com/Napart7/ShiguangLin/releases/download/v1.3/ShiguangLin-Motion.mp4) · [下载 1.3 安装包](https://github.com/Napart7/ShiguangLin/releases/download/v1.3/ShiguangLin.apk)

## 从一棵树开始

点表盘中央或下方的树种名，从 **12 款新树和 8 款经典树**里挑一棵。转动外环设定时长，也可以从零开始正计时。专注时，幼苗会随着进度长大。

倒计时结束后，可以在完成页点**给树取名**。使用正计时时，满一分钟后点“结束专注 → 种下”即可进入完成页。不想取名可以直接休息或查看林地。以后点林地里的树或种植记录，就能改名或补写笔记。每棵成活的树都有自己的名字，最多 16 个字符。清空并保存可恢复树种名。

![星夜表盘、新树选择、完成后取名和林地记录](docs/images/trees.jpg)

| 系列 | 树种 |
| --- | --- |
| 春日花枝 | 青丝垂柳、朱砂梅、紫藤花树 |
| 南国盛夏 | 海风椰树、蜜橘、凤凰木 |
| 高山林间 | 迎客松、金秋落叶松、初雪冷杉 |
| 林中奇梦 | 星月桂、灯火树屋、云鲸树 |
| 经典树木 | 青栎、山樱、雪松、红枫、银杏、蓝花楹、苹果树、白桦 |

喜欢静止画面时，在**设置 → 树木动效**里关闭即可。系统省电模式下也会暂停动画，计时照常进行。

![时光林的计时圆环、八种树木、林地和周统计](docs/images/focus.png)

| 想做什么 | 怎么用 |
| --- | --- |
| 读 25 分钟书 | 选择倒计时，点数字输入分钟数。支持 1 到 180 分钟 |
| 不预设结束时间 | 使用正计时，满 1 分钟即可手动种树，最长 24 小时 |
| 营造安静的环境 | 点右上角扬声器，在安静、细雨、松涛和海浪之间切换 |
| 安排短暂休息 | 在设置里选好休息时长，种树成功后即可开始休息 |
| 回顾这一周 | 在统计页切换日、周、月、年，查看总时长、连续天数和标签分布 |

## 给需要的应用留个入口

例如，读外文书时可以把阅读器和词典加入白名单。

1. **选应用。** 在“应用白名单”里按名称或包名搜索，勾选后保存。名单在每次计时开始时固定，专注中可打开选中的应用。空名单也会拦截名单外普通应用。
2. **允许拦截。** 在“设置 → 严格模式权限”中允许使用情况访问和显示在其他应用上层。首次点严格模式也会提示。缺少任一项时不会启动新专注。
3. **返回计时。** 全屏拦截时，点背景、按返回键或侧滑返回都不能直接关闭。点“返回时光林”即可回到原来的计时。主动放弃仍可能留下枯树。

遇到漏拦时，回计时页点 **拦截自检**。对比切换前后的“识别到名单外应用”和“提示窗获得焦点”。前者没有增加时，检查前台服务和增强识别状态。只有前者增加时，检查悬浮窗权限。在 vivo 或 iQOO 上，也可点 **后台运行检查**，按提示核对后台耗电管理。

桌面、系统设置、通话和权限界面保留系统操作。锁屏、切到允许的应用、撤销授权或专注结束后撤下拦截。休息不拦截。Android 在部分敏感页面会禁止悬浮窗，分屏、系统事件延迟或厂商的后台限制也可能影响显示速度和范围。

## 下载与更新

| 版本 | 适用场景 | 安装包 |
| --- | --- | --- |
| [**1.7.4** · 快速切换与前台监管](https://github.com/Napart7/ShiguangLin/releases/tag/v1.7.4) | 修复快速切到名单外应用时的漏拦，提供可选的增强识别 | [下载 1.7.4](https://github.com/Napart7/ShiguangLin/releases/download/v1.7.4/ShiguangLin.apk) |
| [**1.7.3** · 后台恢复与拦截自检](https://github.com/Napart7/ShiguangLin/releases/tag/v1.7.3) | 修复计时服务恢复后漏拦，沿用原签名和权限 | [下载 1.7.3](https://github.com/Napart7/ShiguangLin/releases/download/v1.7.3/ShiguangLin.apk) |
| [**1.7** · 多线路更新](https://github.com/Napart7/ShiguangLin/releases/tag/v1.7) | 5 条版本查询线路、6 条下载线路，支持自动换线和签名校验 | [下载 1.7](https://gh-proxy.org/https://github.com/Napart7/ShiguangLin/releases/download/v1.7/ShiguangLin.apk) |
| [**1.6** · 全屏拦截与云端排行榜](https://github.com/Napart7/ShiguangLin/releases/tag/v1.6) | 严格模式全屏拦截、三个公开分榜、四季林地、离线自然声和应用内更新 | [下载 1.6](https://github.com/Napart7/ShiguangLin/releases/download/v1.6/ShiguangLin.apk) |
| [**1.3** · 会动的森林](https://github.com/Napart7/ShiguangLin/releases/tag/v1.3) | 新增 12 款树木、动态生长和每棵树的独立名字 | [下载 1.3](https://github.com/Napart7/ShiguangLin/releases/download/v1.3/ShiguangLin.apk) |
| [**1.2** · 专注监督](https://github.com/Napart7/ShiguangLin/releases/tag/v1.2) | 需要名单外弹窗、一键返回和手动选版本。可在设置里停用监督 | [下载 1.2](https://github.com/Napart7/ShiguangLin/releases/download/v1.2/ShiguangLin.apk) |
| [**1.1** · 应用白名单](https://github.com/Napart7/ShiguangLin/releases/tag/v1.1) | 只需要白名单和离开倒计时，不使用悬浮窗 | [下载 1.1](https://github.com/Napart7/ShiguangLin/releases/download/v1.1/ShiguangLin.apk) |

下载后在手机上打开 `ShiguangLin.apk`。使用官方同签名旧版的用户可直接覆盖安装新版，保留林地和记录。每个发布页都附有 `SHA256.txt`，可用于核对下载文件。

从 1.5 起，点**设置 → 检查软件更新**就会查询最新正式版。发现新版后，时光林会自动下载安装包，显示进度，校验通过后直接打开 Android 安装窗口，全程无需浏览器。首次更新时，系统可能要求允许时光林安装应用。授权后返回即可继续，最后点系统的**更新**确认。取消安装后，可以在更新页点**继续安装**。网络中断时可点**重新检查**。

1.3 等较早版本的“检查软件更新”会打开 GitHub 发布页，请下载并打开 [ShiguangLin.apk](https://github.com/Napart7/ShiguangLin/releases/latest/download/ShiguangLin.apk) 完成首次升级。

> [!IMPORTANT]
> Android 通常不允许直接降级。卸载、清除数据或换机前，请先在“设置 → 导出记录”中把备份保存到手机的文档目录。重新安装后选择“导入记录”即可合并，重复记录会跳过。1.3 可以读取旧备份。旧版无法完整读取新树种和自定义树名，恢复 1.3 或后续版本的备份请使用同版或更高版本。

## 权限与隐私

专注、环境音、树木插画和本地统计可以离线使用。从 1.7 起，仅当你打开检查更新页时，更新器才通过[第三方 HTTPS 中转站](docs/BUILD.md#update-relays)查询版本和下载新版，不会直接连接 GitHub 或跟随跳转。中转站可见 IP 地址、应用版本和所请求的公开路径。更新请求不包含专注记录、笔记或账号信息。

浏览云端排行榜仍会直接连接 GitHub。打开预填成绩页时汇总数据会包含在网址中。确认发布后，GitHub 账号、树种分布、总棵数、总时长、连续达标天数和末次达标日期对所有人可见。笔记、树名、标签、白名单和具体专注时段不参榜。

| 授权 | 用途 |
| --- | --- |
| 网络访问 | 通过 HTTPS 读取公开榜单、正式版本信息和新版安装包 |
| 请求安装应用 | 核对文件、包名、版本和签名后，交给系统安装器确认更新 |
| 使用情况访问权限 | 严格专注且屏幕解锁时核对近期应用切换事件。不会把访问过的应用写入历史记录 |
| 增强识别（可选无障碍服务） | 只在严格专注且屏幕解锁时接收窗口切换事件。应用和页面标识仅用于本机判断，不读取屏幕文字，不截图，不模拟点击，不保存或上传切换记录。可随时在系统设置关闭 |
| 显示在其他应用上层 | 在名单外普通应用上显示全屏拦截，可在系统设置里撤销 |
| 前台服务、闹钟、通知和振动 | 维持后台计时和结束提醒。Android 13 及以上可在“设置 → 计时通知”中主动开启通知 |

原始记录存放在应用私有目录，系统自动备份已关闭。手动导出的文件为明文，含时间、树种、自定义树名、标签、完成状态和笔记，不含白名单、偏好设置或正在进行的计时。

<details>
<summary><strong>开发与验证</strong></summary>

项目使用原生 Android Java、SQLite 和系统 API，经典插画源码位于 [art.py](art.py)，新树与场景的绘制脚本位于 [illustrations](illustrations)。[构建文档](docs/BUILD.md) 包含 SDK 配置、签名、计时测试和模拟器验证范围。

包名为 `app.shiguanglin.local`。本项目独立实现，不读取其他专注应用的账号或历史记录。

</details>

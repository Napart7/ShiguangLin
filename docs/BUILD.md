# 构建与验证

[返回首页](../README.md) · [下载签名版](https://github.com/Napart7/ShiguangLin/releases)

## Windows 本地构建

需要 JDK 17 或 21、Android SDK Platform 35、Android SDK Build-Tools 35.0.0。将 `JAVA_HOME` 指向 JDK 根目录。在仓库根目录打开 PowerShell，运行以下命令。

```powershell
.\build.ps1
```

脚本依次查找项目的 `.sdk`、`ANDROID_HOME` 和 `%LOCALAPPDATA%\Android\Sdk`。如使用自定义路径，可显式指定 SDK。

```powershell
.\build.ps1 -Sdk "D:\Android\Sdk"
```

项目不依赖 Gradle 或远程依赖仓库。脚本会编译资源和 Java 源码，生成 DEX，执行压缩包对齐、签名和签名验证。安装包输出至 `dist\ShiguangLin.apk`。

要保留旧安装包，可指定输出文件名，例如 `.\build.ps1 -ApkName ShiguangLin-1.7.apk`。构建时将[细雨、松涛和海浪](AUDIO.md)作为未压缩的 Ogg 资源打包，供 Android 直接读取。

插画已包含在 `res/drawable-nodpi`。需要重新绘图时先安装 Pillow 和 NumPy。运行 `python art.py` 生成经典树木和日间场景，运行 `python illustrations/render.py` 生成 12 款新树、独立动画图层、星夜与黄昏背景及四季林地。原尺寸树木 PNG 会写入 `build/illustrations/trees`。单独重绘四季可运行 `python illustrations/seasons.py`。

记录使用固定的树种编号。旧树为 0 至 7，新树为 8 至 19。资源文件 `tree8.webp` 和 `tree9.webp` 分别是枯树和幼苗，映射由 `Art.IDS` 管理。后续增加树种时须保留已经存储的编号。

### 签名与升级

首次构建会在本机生成 `local-signing.p12` 与 `local-signing.pass`。请将它们作为私密文件妥善保管，不要提交到 Git，也不要打包分发。不同签名无法直接覆盖安装。自行构建的版本与 GitHub 发布版默认使用不同签名，切换前请导出记录。

GitHub 发布版的签名证书 SHA-256 指纹为

```text
838a69c5eae72bea6caf986c6a5df60bd36ff5493d58d35f83a2167f06f3e691
```

使用 Android SDK 中的 apksigner 查看证书，再与每个发布页的 SHA256.txt 核对安装包文件哈希。

```powershell
& "$env:ANDROID_HOME\build-tools\35.0.0\apksigner.bat" verify --print-certs .\ShiguangLin.apk
Get-FileHash -Algorithm SHA256 .\ShiguangLin.apk
```

## 不依赖 Android 的单元测试

```powershell
$src = "src\app\shiguanglin\local"
New-Item -ItemType Directory -Force -Path build\tests | Out-Null
javac -encoding UTF-8 -d build\tests "$src\Session.java" "$src\Entry.java" "$src\Season.java" "$src\GroveLayout.java" "$src\ReleaseVersion.java" "$src\ForestScore.java" tests\ForestScoreTest.java tests\SessionTest.java tests\EntryTest.java tests\SeasonTest.java tests\GroveLayoutTest.java tests\ReleaseVersionTest.java
java -cp build\tests app.shiguanglin.local.SessionTest
java -cp build\tests app.shiguanglin.local.EntryTest
java -cp build\tests app.shiguanglin.local.SeasonTest
java -cp build\tests app.shiguanglin.local.GroveLayoutTest
java -cp build\tests app.shiguanglin.local.ReleaseVersionTest
java -cp build\tests app.shiguanglin.local.ForestScoreTest
```

<a id="android-tests"></a>

## 运行完整 Android 回归测试

[测试脚本](../tests/Run-Android.ps1) 会生成本次测试所需的 `R.java`，分别编译应用与测试，每轮重新运行 `tests` 和 `tests/android` 下的 `*Test.java`。失败即停止，测试不需要签名或连接手机。

准备 JDK 21、上述 Android SDK 和本地测试依赖。默认从 `build/robo` 读取下列两个目录。可用 `-Robolectric` 指向已准备好的其他目录。

- `libs` 放置 `junit:junit:4.13.2`、`org.robolectric:robolectric:4.14.1` 及其运行时依赖。可用 Maven Central 和 Google Maven 解析依赖。AndroidX 的 AAR 可以直接放入，脚本会提取其中的 `classes.jar`。
- `sdk` 放置 `org.robolectric:android-all-instrumented:15-robolectric-12650502-i7` 对应的 `android-all-instrumented-15-robolectric-12650502-i7.jar`。

在项目根目录下运行三轮离线测试。

```powershell
.\tests\Run-Android.ps1 -Rounds 3
```

<a id="strict-173"></a>

## 1.7.3 计时服务恢复与白名单切换

### 怎样复现

在 Android 17 模拟器上安装 1.7.2，选 A、C 两个白名单测试应用，把 B 留在名单外。开启严格正计时，先在 A 停留 65 秒，再进 B。普通切换能正常显示提示。

随后在专用模拟器里模拟进程回收。时光林仍在前台时暂挂它的进程，打开 A，在时光林处理暂停回调之前终止原进程。等 Android 重新启动前台计时服务，再进入 B 的详情页。两轮测试都能看到 B 已进入前台，计时服务也在运行，但 B 仍能接收点击。旧版恢复了写在磁盘上的 `watching=false`，之后每次计时都跳过了检查。

![Android 17 模拟进程回收后，旧版可操作名单外应用，新版显示返回提示和拦截自检](images/strict-1.7.3.png)

### 代码与测试

- [Grove](../src/app/shiguanglin/local/Grove.java) 只在内存里跟踪当前可交互的时光林窗口。新窗口接手后，旧窗口迟到的停止事件不会改变它的状态。[TimerService](../src/app/shiguanglin/local/TimerService.java) 在启动和每次计时检查时重新判断是否需要监督，切换应用无需同步写入监督开关。
- [UsageGate](../src/app/shiguanglin/local/UsageGate.java) 在 Android 15 及以上优先让系统筛选页面事件，保留旧版查询作为兼容路径。查询短暂为空时重试，配对同一页面的暂停和停止事件，遇到只有暂停、没有后续页面的情况再向前补查。通知互动和最近使用时间都不能单独证明应用在前台。
- [FocusReminder](../src/app/shiguanglin/local/FocusReminder.java) 区分本地视图不可见和系统隐藏窗口。系统限制悬浮窗时等待 Android 恢复显示，授权失效或锁屏时撤窗。默认桌面、通话、系统设置和权限界面仍放行。
- [FocusLifecycleTest](../tests/android/FocusLifecycleTest.java)、[UsageGateTest](../tests/android/UsageGateTest.java) 和 [FocusHealthTest](../tests/android/FocusHealthTest.java) 与其余测试一起在 JDK 21、Robolectric 4.14.1、API 35 下运行。三轮各通过 78 项 Android 测试和 6 组纯 Java 测试。选出可在两个版本运行的同一组 52 项严格专注测试，旧版三轮各有 18 项失败，新版三轮全部通过。其中多项检查同一问题的不同表现。

### 签名包复测

在 AOSP x86_64 模拟器上用系统窗口焦点、屏幕截图和关键页面的按钮文字交叉检查。名单外应用在下层时，提示窗要获得焦点，点「返回时光林」要回到原计时页。按返回键或点击空白不应关掉提示。

| 系统 | 验证结果 |
| --- | --- |
| Android 15、16 和 17 | 模拟进程回收后，计时服务重启。A 放行，进入 B 的详情页后出现提示，自检中的识别和获得焦点次数各增加一次。普通切换、快速往返、分屏、撤销与恢复使用情况访问、锁屏与解锁、桌面和系统设置均按预期处理。 |
| Android 15 和 16 | 从 1.7.2 覆盖安装，原计时和两个白名单应用保留。C 停留 65 秒后直达 B 的详情页，提示可见。 |
| Android 17 | 计时服务重启后在 A 等待 65 秒，切到 B 出现提示。另测了画中画和连续两轮分屏。 |
| Android 17 · 从计时页启动应用 | 点「打开白名单应用」进入 A，打开详情并重建页面，切到 C 停留 125 秒，再从 C 打开 B。全屏提示出现，点击按钮可返回原计时。 |
| Android 17 · 倒计时结束 | 开始 1 分钟倒计时，从 A 切到 B，在提示页等到结束。提示自动撤下，前台服务停止，回到时光林可以看到专注完成和种树结果。 |

### 在自己的手机上排查

如果漏拦，请在本次专注结束前回到计时页，点 **拦截自检**。先看计时服务是否运行、两项权限是否就绪，再对比切换前后的次数。识别次数没变时，检查后台限制和系统是否报告了页面切换。识别次数增加但获得焦点次数没变时，检查系统是否允许该页面显示悬浮窗。自检只在内存里保留本次启动或恢复后的计数和最长检查间隔，结束专注后清零。

模拟器结果不能覆盖各厂商的后台策略。系统未重启服务、未提供前台事件或禁止悬浮窗时，应用仍可能无法显示提示。反馈时请附机型、系统版本、切换路径和自检截图，避免包含私人内容。

<a id="strict-172"></a>

## 1.7.2 白名单切换与分屏

Android 14 模拟器上，1.7.1 在普通全屏下停留 65 秒和 122 秒后均能拦截。分屏复现了另一条路径。白名单应用 A 暂停，名单外应用 B 恢复，随后 A 也恢复。此时两个窗口都在运行，B 能接收点击。旧版只保留最后恢复的包名，因而放行了 B。

![同一分屏操作下的旧版漏拦、新版全屏提示及返回后的计时页](images/strict-1.7.2.png)

### 实现与边界

- [UsageGate](../src/app/shiguanglin/local/UsageGate.java) 结合包名和页面类名处理暂停和停止事件。回放时保留最近一次恢复前 5 秒的切换信息，避免旧页面的停止事件清除刚重建的页面。分屏判断采用 250 毫秒内的成对事件，系统设置、拨号及权限页面优先放行。
- 亮屏且未锁定时，计时服务在后台约每 220 毫秒检查一次。常规读取保留 1.5 秒重叠，约每 3 秒补查最近 60 秒，约每 9 秒补查最近 5 分钟。未读的轮询间隔超过该范围时会补查整个间隔。首次读取和重新授权后从本次计时开始查起。手机时钟回拨时，以已专注时长换算查询起点。切换记录仅在内存中处理。
- Android 10 及以上同时观察时光林是否为最上层的活动窗口。已移除的悬浮窗会清理引用，下一轮检查仍符合条件才重新显示。服务更新通知文案时不重复调用 `startForeground`。
- 分屏判断依赖系统提供的活动事件。只改变焦点且未报告活动切换、系统禁止悬浮窗、厂商暂停后台服务等情况仍可能影响拦截。此次测试未覆盖各品牌实体手机。

### 复测

在 JDK 21、Robolectric 4.14.1 和 Android 15 API 35 下，把 [UsageGateTest](../tests/android/UsageGateTest.java) 和 [FocusLifecycleTest](../tests/android/FocusLifecycleTest.java) 与其余 Android 测试一起运行。应用源码与生成的 `R.java` 先用 Android Platform 35 单独编译，再编译测试，避免 Robolectric 的内部类与公开 SDK 重名。两组严格模式测试共 23 项，覆盖事件晚到、同包页面切换、时间回拨、分屏、锁屏、授权、窗口移除和计时服务通知。用 1.7.1 源码（`60934d7`）运行同一组 23 项测试时，有 13 项断言失败。1.7.2 的完整 46 项 Android 测试与 6 组 Java 测试连续三轮通过。

在 Android 14 模拟器上使用两个白名单测试应用 A、C 和一个名单外应用 B。每轮核对前台窗口和实际截图，并在关键步骤检查按钮文字和返回后的计时页。

| 操作 | 核对内容 |
| --- | --- |
| 从 1.7.1 同签名覆盖安装，打开时光林 | 正计时继续，两个白名单应用保留 |
| A 停留 65 秒后打开 B，或从 A 切到 C 停留 122 秒再直达 B 的详情页 | 白名单应用内无提示，进入 B 后显示“返回时光林” |
| 先打开过 B，再从 A 分屏启动 B，重复 3 轮 | 两侧同时处于恢复状态，三轮均重现旧版的事件顺序，新版都能拦截并返回 |
| 白名单与名单外应用间切换 10 轮，再快速往返 15 轮 | 最终处于白名单时放行，处于 B 时提示可见 |
| 画中画、通讯录、系统设置、锁屏与解锁、撤销与恢复使用情况访问权限 | 名单外普通应用被拦截，系统设置和锁屏放行，权限失效时撤窗，恢复后重新判断 |
| 结束正计时后开始 1 分钟倒计时，在名单外应用的提示页等到结束 | 到点自动撤窗，前台计时服务停止，返回时可见完成记录和新种的树 |

## 1.7.1 严格专注切换应用

- 正常轮询会重读上次检查前 1.5 秒的事件，约每 3 秒补查最近 60 秒的延迟事件。轮询中断后补查整个空档。进程重建或授权恢复后，时光林会从本次专注的开始时间查起。已识别前台应用后，只需从它进入前台的时间起核对后续变化，最终只按最新状态决定是否显示提示。
- 将 [UsageGateTest](../tests/android/UsageGateTest.java) 加入下方 Robolectric 测试，在 JUnitCore 命令中追加 `app.shiguanglin.local.UsageGateTest`。测试使用可控时间模拟长时间停留、连续切换、事件晚到与乱序、后台中断、应用识别重试、权限恢复、锁屏和计时结束。
- 在 Android 14 专用模拟器上从 1.7 覆盖安装，原倒计时和白名单均保留。白名单时钟停留超过两分钟后切到通讯录，确认提示出现。另在时钟页面挂起时光林进程，切到通讯录并等候 85 秒，恢复进程后确认补弹。测试还覆盖了使用情况访问权限恢复、在日历和时钟之间切换、系统设置放行、锁屏和解锁、返回计时页，以及倒计时自然结束后撤窗和种树。

<a id="update-relays"></a>

## 1.7 多线路更新

[UpdateRoutes](../src/app/shiguanglin/local/UpdateRoutes.java) 仅允许下列 HTTPS 中转站。各子域可能共用基础设施，站点可用性和速度随地区及时间变化。

| 中转站 | 查询版本 | 下载 APK |
| --- | --- | --- |
| `gh-proxy.org`、`gh-proxy.com` | 首轮并行 | 优先尝试 |
| `hk.gh-proxy.org`、`cdn.gh-proxy.org`、`edgeone.gh-proxy.org` | 备用 | 备用 |
| `ghproxy.net` | 不使用 | 备用 |

- 请求地址由固定中转站、斜杠和公开的上游地址组成。上游固定为本项目的最新正式版接口和带标签的发布附件地址。客户端禁用重定向，只接受 HTTP 200，保留系统 TLS 验证。全部失败时显示重试，禁止直连回退。排行榜的独立访问方式保持不变。
- 检查版本时使用分钟粒度的查询参数，最多读取 1 MiB。两条首选线路并行，失败或等待 750 毫秒时增加备用线路，查询预算为 7.5 秒。过滤草稿、预发布、早于本机的版本、异常标签及缺少有效附件的响应。在首个有效响应后通常留 600 毫秒比较结果。只有一个与本机同版的响应时会交叉检查，最长留 1.2 秒。选取已收到的最高正式版，同一最高版本大小或摘要冲突时停止。
- 下载先发一条普通 GET，200 毫秒内未取得有效首段时启用第二条。最多同时比较两条，优先选取通过长度和 ZIP 文件头检查、先取得 32 KiB 的连接，保留首段并继续读取同一条流。取消其他请求，只写一个临时文件。每轮首段预算 6.5 秒，连接和读取超时分别为 4 秒和 5 秒。还有备选且剩余超过 256 KiB 时，按至少 8 秒的窗口检查平均速度，低于 32 KiB/s 时换线。传输过程总预算 4 分钟，阻塞中的读取还受单次超时限制。
- 失败换线从头写入并重新计算 SHA-256，可能额外消耗流量。上限 128 MiB。中转返回的摘要仅用于完整性检查。[UpdateCheck](../src/app/shiguanglin/local/UpdateCheck.java) 还比对已安装应用的签名证书、包名、版本号、版本名及系统兼容性。校验通过后才向 Android 安装器提供临时只读 URI。签名不符时应停止，勿卸载旧版绕开保护。
- 运行下方 Robolectric 测试时同时编译 [UpdateRoutesTest](../tests/android/UpdateRoutesTest.java) 并加入 `app.shiguanglin.local.UpdateRoutesTest`。离线测试覆盖并行查询、旧缓存、摘要冲突、超时、伪装文件、重定向、下载截断、校验失败、取消和允许的请求地址。Android 14 模拟器另以真实线上 1.6 安装包验证正常下载和两条首选线路不可用时的备用下载。
- 发布时仍使用同一仓库和正式版标签。上传完整 APK 并确认发布信息中含有 `state=uploaded`、文件大小和 `sha256` 摘要后再设为最新版。旧版升级到 1.7 之前使用旧代码，必要时可以手动中转下载并覆盖安装。

## 1.6 全屏拦截和排行榜

- [SessionTest](../tests/SessionTest.java) 检查正计时和倒计时切换应用后仍保持原截止时间，验证空名单、已允许应用、系统界面、休息、暂停和重启。旧的离开超时字段不再参与计时。
- [ForestScoreTest](../tests/ForestScoreTest.java) 覆盖北京时间跨午夜、闰日、跨年、去重、断签、当前未达标时保留昨日连续天数、过期和无效记录。
- [ForestBoardTest](../tests/android/ForestBoardTest.java) 覆盖提交正文和网址的公开字段、三榜排序、并列名次、截止日期、按账号去重、分页、关闭帖子、非法输入和部分页读取失败。按下方 Robolectric 说明加入这个测试源文件和 `app.shiguanglin.local.ForestBoardTest`，与原来的两个测试类一起运行。
- Android 14 专用模拟器覆盖升级 1.5，检查缺少两项或一项授权时无法启动。正计时打开名单外时钟，测试点空白、按返回键、侧滑返回，超过 10 秒仍可通过唯一按钮回到原会话。倒计时允许时钟，切换到通讯录触发拦截，锁屏撤下，解锁恢复，再切回时钟和系统设置检查放行。保持在拦截页直到倒计时完成，验证撤窗和种树。
- 签名版读取公开仓库真实空榜并检查分享预览。隔离包用六个模拟用户检查排序、详情、表单和目标网址，不对外发布成绩。对真实账号的发布、编辑和关闭仍需参榜者在 GitHub 确认。
- [排行榜规则及维护](BOARD.md) 说明帖子格式、跨日口径、更新和下榜。以下旧版本的测试结果仅反映当时的行为。

## 1.5 更新与验证

更新器只在打开“检查软件更新”时请求 [GitHub 最新正式版](https://api.github.com/repos/Napart7/ShiguangLin/releases/latest)。发布时使用 `v1.5` 或 `v1.5.1` 这样的标签，递增 `versionCode`，使 `versionName` 与标签对应。上传同签名的 `ShiguangLin.apk` 或带版本的 `ShiguangLin-1.5.apk`，同时存在时优先使用前者。

更新器从发布信息中读取文件大小与 SHA-256 摘要，限制下载大小为 128 MiB。下载后检查完整性、包名、版本、签名证书及最低系统版本。缺少摘要或校验失败时停止安装。校验通过后系统安装器使用临时只读 URI 访问私有缓存中的 APK。首次来源授权和最终安装确认由 Android 处理。

- [ReleaseVersionTest](../tests/ReleaseVersionTest.java) 覆盖多位数字、补丁版本、异常标签和安装包文件名。
- [SessionTest](../tests/SessionTest.java) 覆盖两种计时不可暂停、休息可暂停、没有白名单和监督时的锁屏及解锁倒计时。
- [UpdateCheckTest](../tests/android/UpdateCheckTest.java) 检查同包名、同签名且版本递增的升级，拒绝包名或签名不符、版本回退和系统版本过低的安装包。另验证安装器只能读取指定的缓存文件。
- 在 JDK 21 上使用 JUnit 4.13.2、Robolectric 4.14.1 和 Android 15 API 35 运行两个 Android 测试类。把编译后的应用和测试类、JUnit、Robolectric 及其依赖加入类路径，使用 `java --add-opens=java.base/java.io=ALL-UNNAMED -cp <测试类路径> org.junit.runner.JUnitCore app.shiguanglin.local.TreeDataTest app.shiguanglin.local.UpdateCheckTest`。该 JVM 参数用于 Robolectric 关闭文件描述符，仅测试时需要。
- Android 14 模拟器上，从 1.4.1 覆盖安装后恢复旧式暂停会话，检查严格专注、离开超时和设置页。使用真实发布接口检查当前版本，线上最新版本为 1.3，未触发下载或打开浏览器。
- 模拟器上验证正计时手动种树、1 分钟倒计时自动种树、休息暂停和继续，以及无白名单和监督时退到桌面后锁屏 12 秒再解锁。检查小屏竖屏及横屏的启动按钮、计时方式和时长调节。
- 在 1470 × 840 和 2160 × 1080 横屏下检查双栏布局。滚动树种和白名单选项后，时长与严格模式按钮仍可见。横屏开始倒计时，旋转回竖屏后海浪继续播放，计时结束后自动种树并停止播放。
- 通过 Android 媒体服务核对松涛 106 秒和海浪 81 秒跨越循环点后仍在播放。重复选择同一录音不重播，切换细雨时仅保留一个播放器，选择安静、休息和完成专注后释放播放器。模拟器未启用音频输出，另对本地录音文件进行了试听。
- 另用独立包名和临时签名的两个测试版本，通过本地输入流提供模拟发布元数据与 APK，验证下载写入、校验、首次来源授权和系统安装确认，完成 1.5 到 1.6 的测试升级。线上更高版本的实际下载仍待正式发布后验证。

## 1.4.1 验证范围

[GroveLayoutTest](../tests/GroveLayoutTest.java) 按 6 种画面宽度遍历每页 0 至 15 棵树的布局，检查记录顺序、行列间距、居中、边界和点击区域。Android 14 模拟器从 1.4 覆盖升级后，核对已命名的树、笔记和四季选择。

## 1.4 验证范围

- [SeasonTest](../tests/SeasonTest.java) 遍历 2024 至 2028 年每一天，覆盖自动、四个固定季节和异常值回退，并在上海和 UTC 时区检查闰日跨月。
- 在 Android 14 测试模拟器上覆盖安装 1.3 至 1.4，核对成活、枯萎、树名和笔记。切换四季、重启应用，再恢复自动模式。保持林地页面打开，分别将模拟器日期设为 3、6、9、12 月首日，并在手动春季时改成 7 月。
- 检查连续切换、点树查看详情、小屏布局、关闭和重新开启动效。关闭时对比两帧，确认林地静止。
- 核对安装包内的录音和本地资源一致，解码确认时长为 88 秒。通过模拟器的系统媒体服务检查循环、重复选择、暂停、继续、切换环境音和结束专注时的播放器数量。模拟器未启用音频输出。

## 1.3 验证范围

- Android 14 x86_64 模拟器上先用 1.2 完成专注，再覆盖安装 1.3，确认旧树、时长和记录仍在。
- 逐一切换 12 款新树，对比不同时间的表盘画面。检查暂停、关闭动效、后台完成、放弃专注、点树和点记录。检查小屏及横屏滚动操作。
- 测试完成页取名、跳过、取消修改、名称超长、清空恢复和改名后编辑笔记。独立的 `EntryTest` 检查 Unicode 字符计数与非法输入。
- [TreeDataTest](../tests/android/TreeDataTest.java) 使用 JUnit 4.13.2 和 Robolectric 4.14.1 的 Android 15 API 35 环境及原生 SQLite。将该测试与应用编译产物放在同一测试类路径，运行 `org.junit.runner.JUnitCore app.shiguanglin.local.TreeDataTest`。覆盖第 1 版数据库升级、第 2 版数据库重开、同树种记录隔离、20 种树的备份往返、旧六列记录、重复跳过和无效数据回滚。

数据库为 `grove.db`，升级时为旧表追加默认空字符串的 `name` 列。手动备份保留 `GROVE-1` 文件头。已命名记录在第七项写入树名，未命名记录沿用六项格式。还原以开始时间去重，现有记录优先。

## 1.2 验证范围

以下场景使用 Android 15 的 x86_64 模拟器验证。

| 场景 | 预期行为 |
| --- | --- |
| 1.1 升级至 1.2 | 同包名和签名，可以覆盖安装 |
| 普通模式切换应用 | 不显示监督弹窗 |
| 严格模式切到白名单应用 | 不显示弹窗，专注继续 |
| 严格模式切到名单外的普通应用 | 开启监督后显示返回提醒，点背景和返回键不直接关闭 |
| 点返回按钮或及时切回允许的应用 | 提醒撤下，继续原来的专注 |
| 锁屏、结束或超时 | 不在锁屏界面上显示提醒，结束后不遗留窗口 |
| 运行时撤销悬浮窗权限 | 撤下提醒，保留离开倒计时 |
| 手动检查更新 | 浏览器收到最新版本、具体版本、发布列表和仓库主页的 GitHub 链接 |

尚未在不同厂商的实体手机上逐一测试。模拟器未启用音频输出，环境音听感以实际设备为准。

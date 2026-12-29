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

插画已包含在 `res/drawable-nodpi`。需要重新绘图时先安装 Pillow 和 NumPy。运行 `python art.py` 生成经典树木和日间场景，运行 `python illustrations/render.py` 生成 12 款新树、独立动画图层、星夜与黄昏背景。原尺寸 PNG 会写入 `build/illustrations/trees`。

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

## 不依赖 Android 的计时测试

```powershell
$src = "src\app\shiguanglin\local"
New-Item -ItemType Directory -Force -Path build\tests | Out-Null
javac -encoding UTF-8 -d build\tests "$src\Session.java" "$src\Entry.java" tests\SessionTest.java tests\EntryTest.java
java -cp build\tests app.shiguanglin.local.SessionTest
java -cp build\tests app.shiguanglin.local.EntryTest
```

测试覆盖暂停与恢复、重启后的时钟换算、白名单切换、锁屏、提醒显示条件和截止时间。及时点击返回时，最多预留一秒完成系统切换。连续点击不能反复延长宽限，也不会延长原定专注时长。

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

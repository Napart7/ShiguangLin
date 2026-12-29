# 在 iPhone 上使用时光林

[用 Safari 打开](https://napart7.github.io/ShiguangLin/) · [下载 iPhone 1.7.0 测试包](https://github.com/Napart7/ShiguangLin/releases/download/iphone-v1.7.1/ShiguangLin-iPhone-1.7.1-Unsigned.ipa) · [查看发布和校验文件](https://github.com/Napart7/ShiguangLin/releases/tag/iphone-v1.7.1)

## 不用电脑，添加到主屏幕

1. 用 Safari 打开上面的网页，轻点分享，选择“添加到主屏幕”。如果出现“作为网页 App 打开”，请开启它。
2. 从主屏幕打开时光林，首次保持联网。在“设置”中看到“离线资源 · 已就绪”后，即可离线打开计时器、插画和环境音。查看排行榜需要网络。
3. 网页退到后台时，系统可能暂停播放或执行脚本。返回网页时根据截止时间补算，网页不提供后台定时通知。请勿在无痕浏览中保存长期记录，清除网站数据可能导致记录丢失。

## 用 Windows 或 Mac 安装 IPA

适用于 iOS 16 及以上的 iPhone。此测试包为未签名的 arm64 应用，使用 WebKit 运行包内界面。初次使用就能离线打开。已完成包结构和 WebKit 交互测试，尚未完成 iPhone 真机签名安装验证。

1. 从上方下载以 `Unsigned.ipa` 结尾的文件，在电脑上从 [Sideloadly 官网](https://sideloadly.io/) 获取工具，按官网要求安装设备驱动。通过 USB 连接并解锁自己的 iPhone，按系统提示信任这台电脑。
2. 在 Sideloadly 中选择这台手机，拖入 IPA。核对应用名称和设备后，使用你自己的 Apple 账号签名并安装，按工具提示完成验证。请自行核实第三方软件来源，账号、密码和验证码只在你信任的本地流程中使用，无需发给项目维护者。
3. 如果 iOS 提示开发者未受信任，在“设置 → 通用 → VPN 与设备管理”中仅信任你自己的开发者身份。如系统要求，在“设置 → 隐私与安全性 → 开发者模式”中开启并按提示重启确认。
4. 如果已经装好 [AltStore Classic](https://altstore.io/)，也可将 IPA 保存到“文件”，在 My Apps 中点加号选择文件，由 AltServer 配合签名安装。免费个人签名通常 7 天到期，请在到期前刷新。再次签名时保持相同账号和应用标识，更新前先导出记录。

## 专注、林地和数据

- 支持 1 至 180 分钟倒计时、最长 24 小时的正计时、休息暂停、20 种树、四季林地、树名、标签、笔记、统计及三段[离线环境音](AUDIO.md)。在 IPA 版的设置中可以申请计时结束通知。原生 IPA 配置了 iOS 后台音频会话，锁屏或切到其他应用时会尽量继续播放环境音。系统低电量模式、系统音频抢占和用户手动结束音频会话仍可能暂停播放。
- iOS 版没有安卓的跨应用全屏拦截和白名单。开始专注前可以点“严格专注 · 引导式访问”查看步骤。然后在“设置 → 辅助功能 → 引导式访问”开启该功能并设置密码。回到时光林开始专注，连按三次侧边按钮或主屏幕按钮，按系统提示开始。结束时使用自己设置的密码或生物识别。专注结束不会自动解除系统限制。
- 安卓、IPA 和主屏网页版分别保存记录。迁移时先在原版选择“设置 → 导出记录”，将明文文件保存到你信任的位置。再到目标版本的“设置 → 导入记录”选择文件。支持 `GROVE-1`，按开始时间合并，跳过重复记录。单次导入上限 8 MiB。请在卸载、清除网站数据或更换签名身份前备份。
- [公开排行榜](BOARD.md)与安卓共用，按北京时间每日满 60 分钟计算连续天数。iPhone 版在“统计 → 云端排行榜 → 查看我的成绩与参榜”中打开预填页，在 GitHub 确认发帖。再次发布后采用最新有效帖。应用只在主动参榜时把汇总内容加入预填网址，笔记和树名留在本机。网页托管方会收到正常的网页访问请求，查看榜单会访问 GitHub 的公开接口。

## 构建与验证

在仓库根目录执行以下命令。网页构建需要 Python 3、Pillow 和 FFmpeg。未安装系统 FFmpeg 时，脚本使用 imageio-ffmpeg。

```sh
python3 -m pip install Pillow imageio-ffmpeg
python3 ios/prepare.py
node --test tests/iphone.test.cjs
```

网页输出到 `build/iphone-site`。GitHub Pages 的发布源为 `codex/iphone-pages` 分支根目录，仅包含该目录的静态资源。更新源码后需重新构建并发布静态文件。离线缓存按资源内容划分版本。

macOS 的 Xcode 路径使用 `python3 ios/pack.py` 调用 iPhoneOS SDK。本次测试包在 Windows 交叉构建，使用 Zig 0.13.0 和 LLVM ld64.lld 19.1.7。运行 `python ios/pack.py <zig路径> <ld64.lld路径>`，输出 `dist/ShiguangLin-iPhone-1.7.1-Unsigned.ipa`。交叉构建使用项目声明的公开系统接口，运行时由 iOS 提供系统框架。脚本不包含开发者证书或描述文件。

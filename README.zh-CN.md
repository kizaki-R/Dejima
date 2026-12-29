# Dejima（出岛）

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**一桥之隔，两个世界**

[繁體中文](README.md)｜[English](README.en.md)｜**简体中文**

国行手机硬件不错，带到海外却常卡在系统：通知晚到或收不到，Google 功能不完整，长按电源键只能唤出品牌自家助理。Dejima 会找出这些限制，让你一项一项解开。动手前会先列出要改什么，改完也能还原。

> **目前是测试版（0.x）。** 使用前请先备份重要数据，并看过[测试情况](#测试情况)与[已知限制](#已知限制)。

一个 APK 有两种模式，随时可以切换：

| 模式 | 需要 | 可使用的内容 |
|---|---|---|
| Shizuku | [Shizuku](https://shizuku.rikka.app/)，不需要 ROOT | 后台限制、默认助理、私人 DNS、网络检查、预装 App 与大部分工具 |
| Root | ROOT（Magisk、KernelSU、APatch）与 LSPosed（API 101 以上） | Shizuku 模式的全部功能，再加上开机过程中的更改，以及直接修改系统行为 |

两者都没有时，仍可检查这部手机受到哪些限制。

需要 Android 10 以上。界面有繁体中文、简体中文与英文，风格有海洋（默认）、简约、极客、柔彩四种，各有浅色与深色。海洋的玻璃折射效果要 Android 13 以上才看得到。

## 开始使用

1. 从 [Releases](https://github.com/kizaki-R/Dejima/releases) 下载 `Dejima-版本.apk` 并安装。
2. 打开 Dejima，按照向导选择模式并完成设置。
3. 先看“体检”页，确认品牌与系统是否正确。
4. 一次只应用一项，确认没问题再应用下一项。

助理、长按电源键与圈定即搜需要 [Google](https://play.google.com/store/apps/details?id=com.google.android.googlequicksearchbox) App，文字转语音需要 Google 的[语音识别和语音合成](https://play.google.com/store/apps/details?id=com.google.android.tts)。要使用 Gemini，请再安装 [Gemini](https://play.google.com/store/apps/details?id=com.google.android.apps.bard)。

ColorOS 系列安装 Dejima 时可能显示“开发者身份未验证”。请点击说明文字里的“继续安装”，不是推荐 App 旁边的“安装”。

**卸载之前，请先到“设置”点击“全部还原”。** 原始值保存在 App 内，先卸载就无法自动恢复。

使用 Shizuku 时，部分品牌需要在开发者选项中多开一个开关：

| 系统 | 开关 |
|---|---|
| 小米 HyperOS | “USB 调试（安全设置）” |
| ColorOS | “禁止权限监控”。ColorOS 16 改名为“Disable system optimization”，在“App”区域的最后一项，手机语言切换成英文时才会显示，开启后可以切回中文 |

## 功能

| | Shizuku | ROOT | LSPosed |
|---|:-:|:-:|:-:|
| 让 Google Play 服务保持运行 | ✓ | ✓ | |
| 查看推送连接状态并重新连接 | ✓ | ✓ | |
| 允许所选 App 在后台运行 | ✓ | ✓ | |
| 让推送能唤醒所选 App | | | ✓ |
| 保护 Google 连接，避免被系统冻结 | ✓¹ | ✓¹ | ✓ |
| 避免系统在夜间关闭 Wi-Fi（荣耀、小米、ColorOS） | ✓ | ✓ | |
| 待机时更常检查推送连接 | ✓ | ✓ | |
| 检查 Google Play 服务的系统例外，并补上缺少的项目 | 仅检查 | ✓ | |
| 移除 Google App 用来判断的国行标记，让快速分享（Quick Share）等功能重新出现 | | ✓ | ✓ |
| 将 Google 设为助理 | ✓ | ✓ | ✓ |
| 长按电源键打开助理 | ✓ | ✓ | ✓ |
| 圈定即搜 | ✓ | ✓ | |
| 长按导航条启动圈定即搜（荣耀、小米、ColorOS） | ✓ | ✓ | ✓² |
| 唤出品牌自家助理时，改为打开 Gemini、ChatGPT 或其他助理 | ✓ | ✓ | |
| 停用品牌自家助理（小爱、小布、YOYO 等） | ✓⁵ | ✓ | |
| Google 文字转语音 | ✓ | ✓ | |
| 选择通行密钥（Passkey）时改用 Google 窗口（小米） | | | ✓ |
| 停用预装 App | ✓³ | ✓ | |
| 开机自动启动 Shizuku | | ✓ | |
| 对所选 App 隐藏开发者选项或无障碍服务 | ✓⁴ | ✓⁴ | ✓ |
| 隐藏常驻的 USB 调试与开发者选项通知 | ✓ | ✓ | |
| 私人 DNS、网络检查、时间服务器、键盘、单个 App 语言、平板显示 | ✓ | ✓ | |
| 不经品牌安装程序安装 APK | ✓ | ✓ | |

¹ 仅小米 HyperOS。<br>
² 仅荣耀。<br>
³ HyperOS 4 不允许通过 Shizuku 停用预装 App，因此改为冻结。<br>
⁴ 未使用 LSPosed 时，使用这些 App 期间整部手机都会关闭对应设置，屏幕关闭后恢复。<br>
⁵ 小米需使用 Root 模式。Shizuku 模式目前只有 realme GT7 Pro 的用户反馈可用，荣耀等其他品牌还没测过。

每项功能都会标示“已在此系统实测”、“Android 标准机制”、“可能可用，尚未实测”或“此系统不支持”。

## 测试情况

**Shizuku 与 Root 两种模式都在这四部国行手机上实测过：**

| 手机 | 系统 |
|---|---|
| 荣耀 WIN RT2 | MagicOS 11（Android 17） |
| 红米 K90 Ultra | HyperOS 4（Android 17） |
| realme GT6 | realme UI 7.0（ColorOS 系列，Android 16） |
| 一加 Ace 5 至尊版 | ColorOS 16（Android 16） |

将 Google 设为助理、长按电源键与导航条、隐藏开发者选项与开发者通知，四部都看到效果。移除国行标记四部都确认过，并在一加和 realme 上看到快速分享重新出现；实际传文件还没测。让推送唤醒 App，在荣耀、红米和 realme 上确认过。允许所选 App 在后台运行、取代品牌自家助理，目前只有红米确认过效果。停用品牌自家助理，在荣耀、红米和 realme 的 Root 模式下确认过。通行密钥改用 Google 窗口后，红米在 Discord 登录时窗口不再一闪就关，也找得到存好的密钥。

荣耀、红米和 realme 原本会在夜间关闭 Wi-Fi，应用“夜间不断网”后各测一晚，11 小时都没有断线。一加测试时本来就不会关。

“定时检查推送连接”在四部上都会执行，平均多耗电约 0～4 mA，各只测过一次。我们看过一次检查让中断的连接马上恢复，也看过一次没帮上忙，所以 App 里仍标示“可能可用”。

以上实测大多用开发版，正式安装包出自同一份代码。realme GT6 已用正式版复测过 Root 模式，其他三部还没有完整复测。

**用户在 Shizuku 模式下反馈：**

| 手机 | 系统 | 反馈可用 |
|---|---|---|
| OPPO Find X6 Pro | ColorOS 17（Android 17） | 助理、长按电源键、长按主屏幕键启动圈定即搜、隐藏无障碍服务 |
| 荣耀 WIN | MagicOS 11（Android 17） | 长按主屏幕键启动圈定即搜 |
| realme GT5 | realme UI 4.0（Android 13） | 助理、长按电源键、长按导航条与主屏幕键启动圈定即搜 |
| realme GT7 Pro | realme UI 6.0（Android 15） | 助理、停用小布、长按导航条启动圈定即搜 |

**vivo OriginOS、国际版系统与其他机型都还没有真机测过**，做法整理自他人的研究。有试过的话，欢迎反馈结果。

| 系统 | 可识别 | 品牌专属处理 |
|---|:-:|---|
| 小米 HyperOS | ✓ | 自启动、防止冻结、推送送达、夜间不断网、电源键、导航条、通行密钥 |
| OPPO、一加、realme（ColorOS 系列） | ✓ | 防止冻结、推送送达、夜间不断网、电源键、导航条 |
| 荣耀 MagicOS | ✓ | 防止冻结、推送送达、夜间不断网、助理、电源键、导航条 |
| vivo OriginOS | ✓ | 电源键（未实测） |
| 其他 | | 仅 Android 标准功能 |

## 已知限制

- OPPO Pad Mini 国行版（ColorOS 17）长按导航条没有反应，还在查原因。
- 在小爱的设置里切换“电源键唤醒”，会覆盖 Dejima 的“长按电源键”。遇到时请在 Dejima 重新应用这一项。
- 设置写进去却没有作用时，界面仍可能显示“已由 Dejima 应用”。请以实际效果为准。
- 荣耀的系统可能会停止常被推送唤醒的 App。重要的 App 请到系统的“应用启动管理”改为手动管理，三个项目都允许。
- 部分国行系统写死了网络检查的网址或时间服务器，遇到时就改不了。
- 使用 Shizuku 模式时，手机重启后要再启动一次 Shizuku，后台功能才会恢复。
- 使用 Shizuku 模式时，请让“USB 调试”保持打开。只打开无线调试的话，关闭它或离开当前的 Wi-Fi 后，Shizuku 会停止，圈定即搜等后台功能也会失效。
- Shizuku 通常需要开启开发者选项，有些银行 App 会因此无法使用。

## 安全机制

- 改设置之前先把原始值存下来，改完再读一次，确认真的写进去。
- 应用后你自己又改过的设置，还原时会先问，不会直接覆盖。
- ROOT 模块不修改任何系统文件，只在开机时用处理过的副本盖在上面。系统更新后对不上，就不会应用。
- 开机失败后，ROOT 模块与 LSPosed 部分会自动停用。
- 想自己关闭所有 Hook，请执行 `su -c 'setprop persist.dejima.off 1'` 并重启手机。
- 软重启（只重启 Android，不重启手机）后也要重新启动 Shizuku，因为旧的进程虽然还在，App 已经连不上。启用 ROOT 模块的“开机自动启动 Shizuku”就会自动处理。

修改系统一定有风险。使用 Root 模式前，请先确认你会在停用模块的状态下开机。

## 反馈问题

1. 打开 Dejima，把问题重现一次，等 3 秒。
2. 到“设置”>“反馈问题”生成报告，不需要连接电脑。
3. 把报告附在 [Issue](https://github.com/kizaki-R/Dejima/issues) 中。

报告会先移除账号、号码、IP 地址与你选择的 App，但发送前还是请自己看一遍。

## 隐私

Dejima 不收集任何数据，只有在你点击“检查更新”时才会联网，向 GitHub 查询最新版本。问题报告是一份文本文件，由你自行保存、检查与分享。

## 构建

需要 JDK 21 与 Android SDK。

```sh
./gradlew :app:assembleDebug
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug
```

正式版默认不签名。设置下列环境变量后才会签名：`DEJIMA_KEYSTORE_PATH`、`DEJIMA_KEYSTORE_PASSWORD`、`DEJIMA_KEY_ALIAS`、`DEJIMA_KEY_PASSWORD`。

项目架构与新增机型的方式见 [CONTRIBUTING.md](CONTRIBUTING.md)（英文）。

## 许可

[GPL-3.0](LICENSE)。Dejima 建立在许多项目的研究成果上，完整名单见 [NOTICE](NOTICE)。本项目与 Google 及各手机厂商无关。

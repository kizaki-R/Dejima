# Dejima（出岛）

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**一桥之隔，两个世界**

[繁體中文](README.md)｜[English](README.en.md)｜**简体中文**

国行手机硬件不错，但系统在海外处处受限：通知延迟或收不到、Google 功能缺失、电源键只能唤出品牌自家助理。Dejima 会找出这些限制并逐项解除，每项更改都会先让你看过，也都能还原。

> **目前是测试版（0.x）。** 使用前请先看[测试情况](#测试情况)与[已知限制](#已知限制)，并备份重要数据。

一个 APK 有两种模式，随时可以切换：

| 模式 | 需要 | 可使用的内容 |
|---|---|---|
| Shizuku | [Shizuku](https://shizuku.rikka.app/)，不需要 ROOT | 后台限制、默认助理、私人 DNS、网络检查、预装 App 与大部分工具 |
| Root | ROOT（Magisk、KernelSU、APatch）与 LSPosed（API 101 以上） | 包含 Shizuku 模式的功能，另可在开机过程中进行更改，并直接修改系统行为 |

两者都没有时，仍可检查这部手机受到哪些限制。

需要 Android 10 以上。界面支持繁体中文、简体中文与英文，并有海洋（默认）、简约、极客、柔彩四种风格，各有浅色与深色。海洋的玻璃折射效果需要 Android 13，较旧的版本会以普通样式显示。

## 开始使用

1. 从 [Releases](https://github.com/kizaki-R/Dejima/releases) 下载 `Dejima-版本.apk` 并安装。
2. 打开 Dejima，按照向导选择模式并完成设置。
3. 先看“体检”页，确认品牌与系统是否正确。
4. 一次只应用一项，确认没问题再应用下一项。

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
| 移除 Google App 用来判断的国行标记 | | ✓ | ✓ |
| 将 Google 设为助理 | ✓ | ✓ | ✓ |
| 长按电源键打开助理 | ✓ | ✓ | ✓ |
| 圈定即搜 | ✓ | ✓ | |
| 长按导航条启动圈定即搜（荣耀、小米、ColorOS） | ✓ | ✓ | ✓² |
| 唤出品牌自家助理时，改为打开 Gemini、ChatGPT 或其他助理 | ✓ | ✓ | |
| Google 文字转语音 | ✓ | ✓ | |
| 停用预装 App | ✓³ | ✓ | |
| 开机自动启动 Shizuku | | ✓ | |
| 对所选 App 隐藏开发者选项或无障碍服务 | ✓⁴ | ✓⁴ | ✓ |
| 隐藏常驻的 USB 调试与开发者选项通知 | ✓ | ✓ | |
| 私人 DNS、网络检查、时间服务器、键盘、单个 App 语言、平板显示 | ✓ | ✓ | |
| 不经品牌安装程序安装 APK | ✓ | ✓ | |

¹ 仅小米 HyperOS。<br>
² 仅荣耀。<br>
³ HyperOS 4 不允许通过 Shizuku 停用预装 App，因此改为冻结。<br>
⁴ 未使用 LSPosed 时，使用这些 App 期间整部手机都会关闭对应设置，屏幕关闭后恢复。

每项功能都会标示“已在此系统实测”、“Android 标准机制”、“可能可用，尚未实测”或“此系统不支持”。

## 测试情况

以下国行手机的 Shizuku 与 Root 模式都已真机测试：

| 手机 | 系统 |
|---|---|
| 荣耀 WIN RT2 | MagicOS 11（Android 17） |
| 红米 K90 Ultra | HyperOS 4（Android 17） |
| realme GT6 | realme UI 7.0（ColorOS 系列，Android 16） |
| 一加 Ace 5 至尊版 | ColorOS 16（Android 16） |

- **四部都看到效果**：将 Google 设为助理、长按电源键与导航条、隐藏开发者选项与开发者通知。
- **夜间不断网**：荣耀、红米、realme 原本会在夜间关闭 Wi-Fi，应用后各测一晚，11 小时都没有断线。一加测试时原本就不会关闭。
- **移除国行标记、让推送唤醒 App**：荣耀、红米、realme 已确认。
- **待机时检查推送连接**：四部都会定时检查，平均多耗电约 0～4 mA（各只测过一次）。实际看过一次检查让中断的连接马上恢复，也看过一次没有帮助，因此仍标示为“可能可用”。
- **允许所选 App 在后台运行、取代品牌自家助理**：只在红米确认过效果。
- **Root 模式**：以上是用开发版测试，签名后的正式安装包尚未在有 ROOT 的真机上确认。

**vivo OriginOS、国际版系统与其他机型都还没有真机测过。** 这些做法整理自他人的研究。欢迎反馈结果。

| 系统 | 可识别 | 品牌专属处理 |
|---|:-:|---|
| 小米 HyperOS | ✓ | 自启动、防止冻结、推送送达、夜间不断网、电源键、导航条 |
| OPPO、一加、realme（ColorOS 系列） | ✓ | 防止冻结、推送送达、夜间不断网、电源键、导航条 |
| 荣耀 MagicOS | ✓ | 防止冻结、推送送达、夜间不断网、助理、电源键、导航条 |
| vivo OriginOS | ✓ | 电源键（未实测） |
| 其他 | | 仅 Android 标准功能 |

## 已知限制

- **平板**：一部 OPPO 平板（ColorOS 17）长按导航条没有反应，原因仍在调查。
- **状态显示**：设置已写入但没有实际作用时，界面仍可能显示“已由 Dejima 应用”，请以实际效果为准。
- **荣耀**：系统可能会停止常被推送唤醒的 App。请到系统的“应用启动管理”将重要的 App 改为手动管理，并允许三个项目。
- **网络检查与时间服务器**：部分国行系统写死了网址或服务器，此时无法更改。
- **Shizuku 模式**：手机重启后，需要再启动一次 Shizuku，后台功能才会恢复。
- **开发者选项**：Shizuku 通常需要开启开发者选项，有些银行 App 会因此无法使用。

## 安全机制

- 更改前先将原始值写入存储空间，更改后再读回确认。
- 若某项设置之后被你自己改过，还原时会先询问，不会直接覆盖。
- ROOT 模块不修改任何系统文件，只在开机时以处理过的副本覆盖其上；系统更新后若不相符就不会应用。
- 开机失败后，ROOT 模块与 LSPosed 部分会自动停用。
- 若要自行关闭所有 Hook，请执行 `su -c 'setprop persist.dejima.off 1'` 并重启手机。
- 软重启（只重启 Android，不重启手机）后，请重新启动 Shizuku。旧的 Shizuku 进程虽然还在，但已没有 App 能连上。若已启用 ROOT 模块的“开机自动启动 Shizuku”，则会自动处理。

修改系统必然有风险。请先备份，并了解如何在停用模块的状态下开机。

## 反馈问题

1. 打开 Dejima，重现一次问题，等待 3 秒。
2. 到“设置”>“反馈问题”生成报告，不需要连接电脑。
3. 检查内容后，附在 [Issue](https://github.com/kizaki-R/Dejima/issues) 中。

报告会先移除账号、号码、IP 地址与你选择的 App，发送前仍请自行检查。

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

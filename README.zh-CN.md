# Dejima（出岛）

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**一桥之隔，两个世界**

[繁體中文](README.md)｜[English](README.en.md)｜**简体中文**

Dejima 让国行 Android 手机在海外能正常作为主力机使用。国行系统常见的问题包括通知延迟或丢失、Google 功能不完整，以及长按电源键只能启动品牌内置的助理。Dejima 会检查这些限制，并逐项提供解决方法。

每次更改前都会列出将运行的步骤，并保留原始值以供还原。

> **当前为测试版（0.x）。** 使用前请先备份重要数据，并阅读[测试状况](docs/zh-CN/systems.md#测试状况)与[已知限制](#已知限制)。

## 文档

| 文档 | 内容 |
|---|---|
| [功能比较](docs/zh-CN/features.md) | 每项功能在 Shizuku、Root 与 LSPosed 下的做法、差异与实测结果 |
| [各系统的专属做法](docs/zh-CN/systems.md) | HyperOS、MagicOS、ColorOS 等系统的特殊处理、手动步骤与测试状况 |
| [CONTRIBUTING](CONTRIBUTING.md) | 项目架构、新增机型的方式与贡献规则（英文） |

## 模式

同一个 APK 提供两种模式，可随时切换：

| | Shizuku | Root |
|---|---|---|
| 需要 | [Shizuku](https://shizuku.rikka.app/) | Magisk、KernelSU 或 APatch；部分功能需要 LSPosed（API 101 以上） |
| 可用范围 | 后台与通知、助理、圈定即搜、通行密钥与大部分工具 | Shizuku 模式的全部功能，以及移除国行标记、开机自动启动 Shizuku 等 |
| 重启后 | 须重新启动 Shizuku，后台功能才会恢复 | 自动恢复 |

两者皆未设置时，仍可检查手机受到哪些限制。

**系统需求**：Android 10 以上。界面提供繁体中文、简体中文与英文，以及海洋、简约、极客、极客・玻璃、柔彩五种主题，各有浅色与深色。

## 开始使用

1. 从 [Releases](https://github.com/kizaki-R/Dejima/releases) 下载 `Dejima-版本.apk` 并安装。
2. 打开 Dejima，按照向导选择模式并完成准备步骤。HyperOS 与 ColorOS 需要额外打开一项开发者选项，请参阅[各系统的专属做法](docs/zh-CN/systems.md)。
3. 在“体检”确认品牌与系统识别正确。
4. 一次应用一项功能，确认运行正常后再继续。

部分功能需要下列 App：

| 功能 | 需要的 App |
|---|---|
| 助理、长按电源键、圈定即搜 | [Google](https://play.google.com/store/apps/details?id=com.google.android.googlequicksearchbox) |
| 使用 Gemini | [Gemini](https://play.google.com/store/apps/details?id=com.google.android.apps.bard) |
| Google 语音输出 | [语音识别和语音合成](https://play.google.com/store/apps/details?id=com.google.android.tts) |

**卸载前，请先在“设置”选择“全部还原”。** 原始值保存在 Dejima，卸载后无法自动恢复。

## 功能

✓ 可用　△ 仅部分系统或部分内容　✕ 不可用。实测结果与各系统的差异请参阅[功能比较](docs/zh-CN/features.md)。

| 功能 | Shizuku | Root | 使用 LSPosed 时 |
|---|:-:|:-:|---|
| **通知** | | | |
| 保持 Google 服务运行 | ✓ | ✓ | |
| 检查通知连接状态并重新连接 | ✓ | ✓ | |
| 允许所选 App 在后台运行 | ✓ | ✓ | |
| 收到通知时启动已停止的 App | ✓ | ✓ | 不受系统的自启动列表影响 |
| 保护 Google 连接 | △ HyperOS | △ HyperOS | 另支持 MagicOS、ColorOS |
| 夜间保持 Wi-Fi 连接 | ✓ | ✓ | |
| 定时检查通知连接 | ✓ | ✓ | |
| **Google** | | | |
| Google 服务完整性与系统豁免 | △ 仅检查 | ✓ | |
| 移除国行标记 | ✕ | ✓ | 不需要 Root 模块 |
| 将 Google 设为助理 | ✓ | ✓ | MagicOS 可保留 YOYO |
| 长按电源键启动助理 | ✓ | ✓ | ColorOS 不再短暂显示小布 |
| 圈定即搜 | ✓ | ✓ | |
| 长按导航条启动圈定即搜 | ✓ | ✓ | MagicOS 可直接调整系统界面 |
| 取代内置助理 | ✓ | ✓ | |
| 停用内置助理 | △ HyperOS 除外 | ✓ | |
| 使用 Google 语音输出 | ✓ | ✓ | |
| 使用 Google 通行密钥（国行 HyperOS） | ✓ | ✓ | 登录时改用 Google 的窗口 |
| **系统** | | | |
| 开机自动启动 Shizuku | ✕ | ✓ | |
| 隐藏开发者选项 | ✓ | ✓ | 仅影响所选 App |
| 隐藏无障碍服务 | ✓ | ✓ | 仅影响所选 App |
| 停用预装 App | ✓ | ✓ | |
| **工具** | | | |
| 隐藏开发者通知 | ✓ | ✓ | |
| 私人 DNS、时间服务器、网络连接检查 | ✓ | ✓ | |
| 使用 Gboard、隐藏输入法、单个 App 语言 | ✓ | ✓ | |
| 暂时使用平板显示 | ✓ | ✓ | |
| 安装 APK | ✓ | ✓ | |

App 会在每项功能标示其在当前系统上的支持程度：“已在此系统实测”、“Android 标准机制”、“可能可用，尚未实测”或“此系统不支持”。

## 已知限制

- 设置已写入但未产生作用时，画面仍可能显示“已由 Dejima 应用”，请以实际效果为准。
- 使用 Shizuku 模式时，请保持“USB 调试”打开，否则离开当前的 Wi-Fi 后后台功能可能中断。
- Shizuku 通常需要打开开发者选项，部分 App 可能因此拒绝运行。
- 部分国行系统的网络检查地址与时间服务器为固定值，无法更改。
- MagicOS 的“应用启动管理”与 ColorOS 的“自动启动”、“允许完全后台行为”必须由用户手动设置。
- 在小爱的设置中更改“电源键唤醒”，会覆盖 Dejima 的“长按电源键启动助理”。
- OPPO Pad Mini 国行（ColorOS 17）长按导航条没有反应，原因尚在调查。

## 安全机制

- 更改前先保存原始值，写入后再次读取以确认结果。
- 应用后若由用户自行更改设置，还原前会先询问，不会直接覆盖。
- Root 模块不修改系统文件，仅在开机时以处理过的副本覆盖。系统更新后内容不符时，不会应用。
- 检测到开机失败时，Root 模块与 LSPosed 功能会自动停用。
- 如需手动停用所有 LSPosed 功能，请运行 `su -c 'setprop persist.dejima.off 1'` 并重启。

修改系统必然存在风险。使用 Root 模式前，请先确认已了解如何在停用模块的状态下开机。

## 反馈问题

1. 打开 Dejima，重现问题后等待 3 秒。
2. 在“设置”的“反馈问题”生成报告，不需要连接电脑。
3. 将报告附在 [Issue](https://github.com/kizaki-R/Dejima/issues)。

报告会预先移除账号、号码、IP 地址与所选的 App。发送前仍请自行检查内容。

## 隐私

Dejima 不收集任何数据。仅在选择“检查更新”时连接至 GitHub 查询最新版本。问题报告为文本文件，由用户自行保存、检查与分享。

## 构建

需要 JDK 21 与 Android SDK。

```sh
./gradlew :app:assembleDebug
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug
```

正式版默认不签名，设置下列环境变量后才会签名：`DEJIMA_KEYSTORE_PATH`、`DEJIMA_KEYSTORE_PASSWORD`、`DEJIMA_KEY_ALIAS`、`DEJIMA_KEY_PASSWORD`。

## 许可

[GPL-3.0](LICENSE)。Dejima 以多个项目的研究成果为基础，完整名单请参阅 [NOTICE](NOTICE)。本项目与 Google 及各手机厂商无关。

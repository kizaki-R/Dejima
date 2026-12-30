# 贡献说明

[English](CONTRIBUTING.md)｜[繁體中文](CONTRIBUTING.zh-TW.md)｜**简体中文**

## 反馈你的手机使用情况

这是目前最有帮助的贡献。请使用“Phone report / 機型回報”模板创建 [Issue](https://github.com/kizaki-R/Dejima/issues)，在 Dejima“设置”的“反馈问题”中生成报告，检查内容后附上。报告会预先移除账号、号码、App 名称与个人设置，但仍请自行确认。

请说明功能是否经过实际测试。“开关显示为已应用”与“关闭屏幕一小时后仍收到消息”是两种不同的结果。

## 新增或修正系统

`rom-rules/rom_profiles.json` 记录各品牌的识别方式：

| 字段 | 说明 |
|---|---|
| `match` | 用于识别品牌的系统属性，符合其中一项即可 |
| `versionProps` | 读取版本的位置，采用最先符合的项目 |
| `regionRules` | 用于区分国行与国际版的属性。请选择能反映所安装系统的属性，而非硬件型号 |
| `assistantPackages` | 品牌内置的助理，须附上来源 |
| `settingsScreens` | 品牌自有的后台限制设置页面，须附上来源。Dejima 会提供第一个存在的页面 |
| `protectedPackages` | 不得停用的软件包，在所有手机上都会受到保护 |

提交 Pull Request 时，请附上规则所依据的 `getprop` 输出，并移除序列号。

`rom-rules/preinstalled_apps.json` 由其他项目的列表生成。如需禁止停用某个软件包，请加入 `protectedPackages`。没有来源时，请勿新增可停用的项目。

## 项目架构

| 模块 | 用途 |
|---|---|
| `core/core-module-api` | 定义功能、应用方式与单个设置项（`Cell`） |
| `core/core-safety` | 记录原始值、写入、读回确认与还原，并移除报告中的个人数据 |
| `core/core-privilege` | Shizuku、Root、命令与当前状态 |
| `core/core-rom` | 识别系统 |
| `core/core-rootmodule` | Magisk、KernelSU 与 APatch 模块 |
| `core/core-prefs` | App 与 Hook 共用的数据 |
| `features` | 所有功能，以声明方式编写 |
| `xposed` | 在系统内运行的 Hook |
| `app` | 用户界面 |

## 修改规则

- 功能只声明目标值，仅由 `ChangeEngine` 写入系统。
- 命令一律以参数列表表示，不得用设置值拼接 Shell 命令。
- Hook 使用方法前必须先检查其签名，不符时不做任何操作。发生错误时，必须保持系统未经修改时的行为。
- 与通知相关的 Hook，只能放行由真正的 Google Play 服务发送、且目标为用户所选 App 的通知。
- 只有在真机上确认过的系统，才能将功能标示为已实测。
- 所有文字都必须加入 `values`、`values-zh-rTW` 与 `values-zh-rCN`。
- `README.md` 为繁体中文，修改时请一并更新 `README.en.md` 与 `README.zh-CN.md`。本文档的三种语言版本也须同步更新。
- `docs/` 以相同的三种语言提供功能比较与各系统的说明。做法、结果或测试机型有变更时，请更新所有语言的两份文档。只有在真机上看到效果时，才能标示 ✓。
- 采用其他项目的研究成果时，请注明来源与许可证。不得复制未提供许可证，或许可证与 GPL-3.0 不兼容的代码。

## 发布

以下内容供维护者参考。

版本号由三个数字组成，`1.0.0` 之前均为测试版。一般更新增加最后一个数字，何时增加中间的数字由维护者决定。发布标题须加上“Beta”，例如“Dejima 0.4.5 Beta”，但请勿在 GitHub 勾选“pre-release”，否则 App 找不到更新。App 只能识别 `v0.2.0` 这类标签，不支持 `-beta.1` 等附加文字。

发布前先更新 `app/build.gradle.kts` 中的版本号，推送后等待 CI 通过，再推送相同版本的标签。APK 目前由维护者在本地构建、签名与检查，并连同 SHA-256 文件手动发布。`release.yml` 可由标签自动完成相同流程，目前已停用。App 依据这两个文件的名称查找更新，因此文件名不得更改。

## 提交 Pull Request 之前

```sh
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug :app:verifyXposedApkRelease :features:assembleDebugAndroidTest :xposed:assembleDebugAndroidTest
```

`features` 与 `xposed` 另有设备测试。这些测试会更改实际设置，请只在模拟器上运行。Hook 测试会在该 Android 版本的系统代码中查找所有目标，运行时需要 `am instrument --no-hidden-api-checks`。

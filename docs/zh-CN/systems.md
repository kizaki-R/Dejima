# 各系统的专属做法与测试状况

[← 回到 README](../../README.zh-CN.md)｜[功能比较](features.md)｜[繁體中文](../zh-TW/systems.md)｜[English](../en/systems.md)｜**简体中文**

各品牌对 Android 的修改不同，同一项功能可能需要不同的做法。本页说明各系统的特殊处理、需要手动完成的步骤，以及实测范围。

- [共通事项](#共通事项)
- [小米 HyperOS](#小米-hyperos)
- [荣耀 MagicOS](#荣耀-magicos)
- [ColorOS（OPPO、一加、realme）](#colorosoppo一加realme)
- [vivo OriginOS](#vivo-originos)
- [国际版与其他系统](#国际版与其他系统)
- [测试状况](#测试状况)

## 共通事项

| 情况 | 说明 |
|---|---|
| 使用 Shizuku 模式 | 请保持“USB 调试”打开。只打开无线调试时，关闭无线调试或离开当前的 Wi-Fi 会使 Shizuku 停止，后台功能随之中断 |
| 重启或软重启后 | Shizuku 模式须重新启动 Shizuku，后台功能才会恢复。Root 模式会自动恢复，并可使用[开机自动启动 Shizuku](features.md#开机自动启动-shizuku) |
| 更新 Dejima 后 | 使用 LSPosed 功能时，更新的内容在下次重启后生效。更新后请等待约 1 分钟再重启 |

## 小米 HyperOS

**准备步骤**：在开发者选项打开“USB 调试（安全设置）”。

| 项目 | HyperOS 的行为 | Dejima 的做法 |
|---|---|---|
| 后台运行 | App 离开画面数秒后即被冻结，标准的电池优化豁免无法避免 | 加入系统的后台无限制列表 |
| 自启动 | 未允许时，App 无法在后台由通知启动 | 由 Dejima 代为设置 |
| 夜间 Wi-Fi | “夜间休眠省电”会关闭 Wi-Fi | 关闭该设置 |
| 长按电源键 | 使用小米专用的设置，忽略 Android 标准设置 | 写入小米专用的设置 |
| 长按导航条 | 国行缺少圈定即搜所需的系统服务 | 读取触控位置后启动圈定即搜 |
| 停用小爱或预装 App | 系统拒绝 Shizuku 停用 | 小爱需要 Root；预装 App 在 Shizuku 模式改为冻结 |
| 通行密钥 | 国行的登录窗口会立即关闭 | 登记辅助服务，或以 LSPosed 改用 Google 的窗口 |
| 时间服务器 | 固定使用 `pool.ntp.org` | 不需要更改 |
| 安装 APK | 首次安装必须经过系统的安全检查 | 交由系统的安装画面接续 |

**注意**：在小爱的设置中更改“电源键唤醒”，会覆盖 Dejima 的“长按电源键启动助理”，此时请重新应用。

## 荣耀 MagicOS

| 项目 | MagicOS 的行为 | Dejima 的做法 |
|---|---|---|
| 助理 | YOYO 会立即改回助理设置 | Shizuku 与 Root 停用 YOYO；LSPosed 阻止改回，可保留 YOYO |
| 夜间 Wi-Fi | “休眠时始终保持网络连接”关闭时会中断 Wi-Fi | 打开该设置 |
| 长按电源键 | 使用 Android 标准设置 | 写入标准设置 |
| 长按导航条 | 国行关闭系统内置的圈定即搜 | 手势导航读取系统记录，三键导航读取触控位置；LSPosed 直接调整系统界面 |
| 冻结与连接限制 | 待机时可能限制 Google Play 服务 | 需要 LSPosed |

**手动步骤**：系统会停止经常由通知唤醒的 App。重要的 App 请在“应用启动管理”改为手动管理，并允许全部三个项目。Shizuku 与 Root 均无法代为设置。

## ColorOS（OPPO、一加、realme）

**准备步骤**

1. 在开发者选项打开“停用权限监控”。ColorOS 16 将其改名为“Disable system optimization”，位于“App”区块的最后一项，仅在手机语言为英文时显示；打开后可以切换回中文。
2. 安装 Dejima 时若显示“开发者身份未验证”，请选择说明文字中的“继续安装”，而非推荐 App 旁的“安装”。

| 项目 | ColorOS 的行为 | Dejima 的做法 |
|---|---|---|
| 后台运行 | 不参考 Android 标准的电池优化豁免 | 标准设置，并须手动允许（见下方） |
| 助理 | 可能冻结 Google App，造成助理没有反应 | 启动助理前先将其唤醒 |
| 夜间 Wi-Fi | “睡眠待机优化”会关闭 Wi-Fi | 关闭该设置 |
| 长按电源键 | 固定启动小布，忽略标准设置 | 后台监听电源键；LSPosed 直接调整系统行为 |
| 长按导航条 | 没有可用的系统设置 | 读取触控位置后启动圈定即搜 |
| 停用小布或预装 App | 允许 Shizuku 停用 | 直接停用 |
| 安装 APK | 首次安装必须由用户确认 | 交由系统的安装画面接续 |

**手动步骤**：接收通知的 App 请在系统设置打开“自动启动”与“允许完全后台行为”。这两项由系统保护，Shizuku 无法代为设置。

**已知问题**：OPPO Pad Mini 国行（ColorOS 17）长按导航条没有反应，原因尚在调查。

## vivo OriginOS

尚无真机测试。做法依据公开研究整理，长按电源键需要 LSPosed。

## 国际版与其他系统

国际版系统与其他品牌使用 Android 标准功能，不应用国行系统的专属做法。不适用的功能列在各标签页的“不适用于这部手机”。

## 测试状况

### 由开发者实测

| 手机 | 系统 | Shizuku | Root | LSPosed |
|---|---|:-:|:-:|:-:|
| 荣耀 WIN RT2 | MagicOS 11（Android 17） | ✓ | ✓ | ✓ |
| 红米 K90 Ultra | HyperOS 4（Android 17） | ✓ | ✓ | ✓ |
| realme GT6 | realme UI 7.0（ColorOS 系列，Android 16） | ✓ | ✓ | ✓ |
| 一加 Ace 5 至尊版 | ColorOS 16（Android 16） | ✓ | ✓ | ✓ |

四台均为国行手机。✓ 表示已在该模式进行测试，不代表每项功能都已确认；逐项结果见[功能比较](features.md)。

### 由用户反馈（Shizuku 模式）

| 手机 | 系统 | 反馈可用的功能 |
|---|---|---|
| OPPO Find X6 Pro | ColorOS 17（Android 17） | 助理、长按电源键、长按主屏幕键启动圈定即搜、隐藏无障碍服务 |
| 荣耀 WIN | MagicOS 11（Android 17） | 长按主屏幕键启动圈定即搜 |
| realme GT5 | realme UI 4.0（Android 13） | 助理、长按电源键、长按导航条与主屏幕键启动圈定即搜 |
| realme GT7 Pro | realme UI 6.0（Android 15） | 助理、停用小布、长按导航条启动圈定即搜 |
| REDMI K80 Ultra | HyperOS 3（Android 16） | 助理、长按电源键 |
| Redmi K50 Ultra | HyperOS 3（Android 15） | 助理、长按导航条启动圈定即搜 |
| Xiaomi 14 | HyperOS 4（Android 17） | 助理、长按电源键、长按导航条启动圈定即搜 |

其他机型尚无真机测试，欢迎通过 [Issue](https://github.com/kizaki-R/Dejima/issues) 反馈结果。

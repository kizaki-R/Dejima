# Dejima（出島）

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**一橋之隔，兩個世界**

**繁體中文**｜[English](README.en.md)｜[简体中文](README.zh-CN.md)

Dejima 讓陸版 Android 手機在海外能正常作為主力機使用。陸版系統常見的問題包括通知延遲或遺失、Google 功能不完整，以及長按電源鍵只能啟動品牌內建的助理。Dejima 會檢查這些限制，並逐項提供解決方法。

每次變更前都會列出將執行的步驟，並保留原始值以供還原。

> **目前為測試版（0.x）。** 使用前請先備份重要資料，並閱讀[測試狀況](docs/zh-TW/systems.md#測試狀況)與[已知限制](#已知限制)。

## 文件

| 文件 | 內容 |
|---|---|
| [功能比較](docs/zh-TW/features.md) | 每項功能在 Shizuku、Root 與 LSPosed 下的做法、差異與實測結果 |
| [各系統的專屬做法](docs/zh-TW/systems.md) | HyperOS、MagicOS、ColorOS 等系統的特殊處理、手動步驟與測試狀況 |
| [CONTRIBUTING](CONTRIBUTING.md) | 專案架構、新增機型的方式與貢獻規則（英文） |

## 模式

同一個 APK 提供兩種模式，可隨時切換：

| | Shizuku | Root |
|---|---|---|
| 需要 | [Shizuku](https://shizuku.rikka.app/) | Magisk、KernelSU 或 APatch；部分功能需要 LSPosed（API 101 以上） |
| 可用範圍 | 背景與通知、助理、圈選搜尋、密碼金鑰與大部分工具 | Shizuku 模式的全部功能，以及移除陸版標記、開機自動啟動 Shizuku 等 |
| 重新開機後 | 須重新啟動 Shizuku，背景功能才會恢復 | 自動恢復 |

兩者皆未設定時，仍可檢查手機受到哪些限制。

**系統需求**：Android 10 以上。介面提供繁體中文、簡體中文與英文，以及海洋、簡約、極客、極客・玻璃、柔彩五種主題，各有淺色與深色。

## 開始使用

1. 從 [Releases](https://github.com/kizaki-R/Dejima/releases) 下載 `Dejima-版本.apk` 並安裝。
2. 開啟 Dejima，依照嚮導選擇模式並完成準備步驟。HyperOS 與 ColorOS 需要額外開啟一項開發者選項，請參閱[各系統的專屬做法](docs/zh-TW/systems.md)。
3. 在「體檢」確認品牌與系統辨識正確。
4. 一次套用一項功能，確認運作正常後再繼續。

部分功能需要下列 App：

| 功能 | 需要的 App |
|---|---|
| 助理、長按電源鍵、圈選搜尋 | [Google](https://play.google.com/store/apps/details?id=com.google.android.googlequicksearchbox) |
| 使用 Gemini | [Gemini](https://play.google.com/store/apps/details?id=com.google.android.apps.bard) |
| Google 語音輸出 | [語音辨識及合成](https://play.google.com/store/apps/details?id=com.google.android.tts) |

**解除安裝前，請先在「設定」選擇「全部還原」。** 原始值儲存於 Dejima，解除安裝後無法自動復原。

## 功能

✓ 可用　△ 僅部分系統或部分內容　✕ 不可用。實測結果與各系統的差異請參閱[功能比較](docs/zh-TW/features.md)。

| 功能 | Shizuku | Root | 使用 LSPosed 時 |
|---|:-:|:-:|---|
| **通知** | | | |
| 維持 Google 服務運作 | ✓ | ✓ | |
| 檢查通知連線狀態並重新連線 | ✓ | ✓ | |
| 允許所選 App 在背景執行 | ✓ | ✓ | |
| 收到通知時啟動已停止的 App | ✓ | ✓ | 不受系統的自啟動清單影響 |
| 保護 Google 連線 | △ HyperOS | △ HyperOS | 另支援 MagicOS、ColorOS |
| 夜間維持 Wi-Fi 連線 | ✓ | ✓ | |
| 定時檢查通知連線 | ✓ | ✓ | |
| **Google** | | | |
| Google 服務完整性與系統豁免 | △ 僅檢查 | ✓ | |
| 移除陸版標記 | ✕ | ✓ | 不需要 Root 模組 |
| 將 Google 設為助理 | ✓ | ✓ | MagicOS 可保留 YOYO |
| 長按電源鍵啟動助理 | ✓ | ✓ | ColorOS 不再短暫顯示小布 |
| 圈選搜尋 | ✓ | ✓ | |
| 長按導航條啟動圈選搜尋 | ✓ | ✓ | MagicOS 可直接調整系統介面 |
| 取代內建助理 | ✓ | ✓ | |
| 停用內建助理 | △ HyperOS 除外 | ✓ | |
| 使用 Google 語音輸出 | ✓ | ✓ | |
| 使用 Google 密碼金鑰（陸版 HyperOS） | ✓ | ✓ | 登入時改用 Google 的視窗 |
| **系統** | | | |
| 開機自動啟動 Shizuku | ✕ | ✓ | |
| 隱藏開發者選項 | ✓ | ✓ | 僅影響所選 App |
| 隱藏無障礙服務 | ✓ | ✓ | 僅影響所選 App |
| 停用預載 App | ✓ | ✓ | |
| **工具** | | | |
| 隱藏開發者通知 | ✓ | ✓ | |
| 私人 DNS、時間伺服器、網路連線檢查 | ✓ | ✓ | |
| 使用 Gboard、隱藏輸入法、個別 App 語言 | ✓ | ✓ | |
| 暫時使用平板顯示 | ✓ | ✓ | |
| 安裝 APK | ✓ | ✓ | |

App 會在每項功能標示其在目前系統上的支援程度：「已在此系統實測」、「Android 標準機制」、「可能可用，尚未實測」或「此系統不支援」。

## 已知限制

- 設定已寫入但未產生作用時，畫面仍可能顯示「已由 Dejima 套用」，請以實際效果為準。
- 使用 Shizuku 模式時，請保持「USB 偵錯」開啟，否則離開目前的 Wi-Fi 後背景功能可能中斷。
- Shizuku 通常需要開啟開發者選項，部分 App 可能因此拒絕執行。
- 部分陸版系統的網路檢查位址與時間伺服器為固定值，無法變更。
- MagicOS 的「應用啟動管理」與 ColorOS 的「自動啟動」、「允許完全背景行為」必須由使用者手動設定。
- 在小愛的設定中變更「電源鍵喚醒」，會覆寫 Dejima 的「長按電源鍵啟動助理」。
- OPPO Pad Mini 陸版（ColorOS 17）長按導航條沒有反應，原因尚在調查。

## 安全機制

- 變更前先儲存原始值，寫入後再次讀取以確認結果。
- 套用後若由使用者自行變更設定，還原前會先詢問，不會直接覆寫。
- Root 模組不修改系統檔案，僅在開機時以處理過的副本覆蓋。系統更新後內容不符時，不會套用。
- 偵測到開機失敗時，Root 模組與 LSPosed 功能會自動停用。
- 如需手動停用所有 LSPosed 功能，請執行 `su -c 'setprop persist.dejima.off 1'` 並重新開機。

修改系統必然存在風險。使用 Root 模式前，請先確認已了解如何在停用模組的狀態下開機。

## 回報問題

1. 開啟 Dejima，重現問題後等待 3 秒。
2. 在「設定」的「回報問題」產生報告，不需要連接電腦。
3. 將報告附於 [Issue](https://github.com/kizaki-R/Dejima/issues)。

報告會預先移除帳號、號碼、IP 位址與所選的 App。傳送前仍請自行檢查內容。

## 隱私

Dejima 不收集任何資料。僅在選擇「檢查更新」時連線至 GitHub 查詢最新版本。問題報告為文字檔，由使用者自行儲存、檢查與分享。

## 建置

需要 JDK 21 與 Android SDK。

```sh
./gradlew :app:assembleDebug
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug
```

正式版預設不簽章，設定下列環境變數後才會簽章：`DEJIMA_KEYSTORE_PATH`、`DEJIMA_KEYSTORE_PASSWORD`、`DEJIMA_KEY_ALIAS`、`DEJIMA_KEY_PASSWORD`。

## 授權

[GPL-3.0](LICENSE)。Dejima 以多個專案的研究成果為基礎，完整名單請參閱 [NOTICE](NOTICE)。本專案與 Google 及各手機廠商無關。

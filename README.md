# Dejima（出島）

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**一橋之隔，兩個世界**

**繁體中文**｜[English](README.en.md)｜[简体中文](README.zh-CN.md)

陸版手機硬體不錯，但系統在海外處處受限：通知延遲或收不到、Google 功能缺漏、電源鍵只能叫出品牌自家助理。Dejima 會找出這些限制並逐項解除，每項變更都會先讓你看過，也都能還原。

> **目前是測試版（0.x）。** 使用前請先看[測試狀況](#測試狀況)與[已知限制](#已知限制)，並備份重要資料。

一個 APK 有兩種模式，隨時可以切換：

| 模式 | 需要 | 可使用的內容 |
|---|---|---|
| Shizuku | [Shizuku](https://shizuku.rikka.app/)，不需要 ROOT | 背景限制、預設助理、私人 DNS、網路檢查、預載 App 與大部分工具 |
| Root | ROOT（Magisk、KernelSU、APatch）與 LSPosed（API 101 以上） | 包含 Shizuku 模式的功能，另可在開機過程中進行變更，並直接修改系統行為 |

兩者都沒有時，仍可檢查這支手機受到哪些限制。

需要 Android 10 以上。介面支援繁體中文、簡體中文與英文，並有海洋（預設）、簡約、極客、柔彩四種風格，各有淺色與深色。海洋的玻璃折射效果需要 Android 13，較舊的版本會以一般樣式顯示。

## 開始使用

1. 從 [Releases](https://github.com/kizaki-R/Dejima/releases) 下載 `Dejima-版本.apk` 並安裝。
2. 開啟 Dejima，依照嚮導選擇模式並完成設定。
3. 先看「體檢」頁，確認品牌與系統是否正確。
4. 一次只套用一項，確認沒問題再套用下一項。

**解除安裝前，請先到「設定」按「全部還原」。** 原始值儲存在 App 內，先移除就無法自動復原。

使用 Shizuku 時，部分品牌需要在開發者選項中多開一個開關：

| 系統 | 開關 |
|---|---|
| 小米 HyperOS | 「USB 偵錯（安全設定）」 |
| ColorOS | 「停用權限監控」。ColorOS 16 改名為「Disable system optimization」，在「App」區塊的最後一項，手機語言切換成英文時才會顯示，開啟後可以切回中文 |

## 功能

| | Shizuku | ROOT | LSPosed |
|---|:-:|:-:|:-:|
| 讓 Google Play 服務保持運作 | ✓ | ✓ | |
| 查看推播連線狀態並重新連線 | ✓ | ✓ | |
| 允許所選 App 在背景執行 | ✓ | ✓ | |
| 讓推播能喚醒所選 App | | | ✓ |
| 保護 Google 連線，避免被系統凍結 | ✓¹ | ✓¹ | ✓ |
| 避免系統在半夜關閉 Wi-Fi（榮耀、小米、ColorOS） | ✓ | ✓ | |
| 待機時更常檢查推播連線 | ✓ | ✓ | |
| 檢查 Google Play 服務的系統例外，並補上缺少的項目 | 僅檢查 | ✓ | |
| 移除 Google App 用來判斷的陸版標記 | | ✓ | ✓ |
| 將 Google 設為助理 | ✓ | ✓ | ✓ |
| 長按電源鍵開啟助理 | ✓ | ✓ | ✓ |
| 圈選搜尋 | ✓ | ✓ | |
| 長按導航條啟動圈選搜尋（榮耀、小米、ColorOS） | ✓ | ✓ | ✓² |
| 叫出品牌自家助理時，改為開啟 Gemini、ChatGPT 或其他助理 | ✓ | ✓ | |
| Google 文字轉語音 | ✓ | ✓ | |
| 停用預載 App | ✓³ | ✓ | |
| 開機自動啟動 Shizuku | | ✓ | |
| 對所選 App 隱藏開發者選項或無障礙服務 | ✓⁴ | ✓⁴ | ✓ |
| 隱藏常駐的 USB 偵錯與開發者選項通知 | ✓ | ✓ | |
| 私人 DNS、網路檢查、時間伺服器、鍵盤、個別 App 語言、平板顯示 | ✓ | ✓ | |
| 不經品牌安裝程式安裝 APK | ✓ | ✓ | |

¹ 僅小米 HyperOS。<br>
² 僅榮耀。<br>
³ HyperOS 4 不允許透過 Shizuku 停用預載 App，因此改為凍結。<br>
⁴ 未使用 LSPosed 時，使用這些 App 期間整支手機都會關閉對應設定，螢幕關閉後恢復。

每項功能都會標示「已在此系統實測」、「Android 標準機制」、「可能可用，尚未實測」或「此系統不支援」。

## 測試狀況

以下陸版手機的 Shizuku 與 Root 模式都已實機測試：

| 手機 | 系統 |
|---|---|
| 榮耀 WIN RT2 | MagicOS 11（Android 17） |
| 紅米 K90 Ultra | HyperOS 4（Android 17） |
| realme GT6 | realme UI 7.0（ColorOS 系列，Android 16） |
| 一加 Ace 5 至尊版 | ColorOS 16（Android 16） |

- **四台都看到效果**：將 Google 設為助理、長按電源鍵與導航條、隱藏開發者選項與開發者通知。
- **半夜不斷網**：榮耀、紅米、realme 原本會在半夜關閉 Wi-Fi，套用後各測一晚，11 小時都沒有斷線。一加測試時原本就不會關閉。
- **移除陸版標記、讓推播喚醒 App**：榮耀、紅米、realme 已確認。
- **待機時檢查推播連線**：四台都會定時檢查，平均多耗電約 0～4 mA（各只測過一次）。實際看過一次檢查讓中斷的連線馬上恢復，也看過一次沒有幫助，因此仍標示為「可能可用」。
- **允許所選 App 在背景執行、取代品牌自家助理**：只在紅米確認過效果。
- **Root 模式**：以上是用開發版測試，簽章後的正式安裝檔尚未在有 ROOT 的實機上確認。

**vivo OriginOS、國際版系統與其他機型都還沒有實機測過。** 這些做法整理自他人的研究。歡迎回報結果。

| 系統 | 可辨識 | 品牌專屬處理 |
|---|:-:|---|
| 小米 HyperOS | ✓ | 自啟動、防止凍結、推播送達、半夜不斷網、電源鍵、導航條 |
| OPPO、一加、realme（ColorOS 系列） | ✓ | 防止凍結、推播送達、半夜不斷網、電源鍵、導航條 |
| 榮耀 MagicOS | ✓ | 防止凍結、推播送達、半夜不斷網、助理、電源鍵、導航條 |
| vivo OriginOS | ✓ | 電源鍵（未實測） |
| 其他 | | 僅 Android 標準功能 |

## 已知限制

- **平板**：一台 OPPO 平板（ColorOS 17）長按導航條沒有反應，原因仍在調查。
- **狀態顯示**：設定已寫入但沒有實際作用時，畫面仍可能顯示「已由 Dejima 套用」，請以實際效果為準。
- **榮耀**：系統可能會停止常被推播喚醒的 App。請到系統的「應用啟動管理」將重要的 App 改為手動管理，並允許三個項目。
- **網路檢查與時間伺服器**：部分陸版系統寫死了網址或伺服器，此時無法變更。
- **Shizuku 模式**：手機重新開機後，需要再啟動一次 Shizuku，背景功能才會恢復。
- **開發者選項**：Shizuku 通常需要開啟開發者選項，有些銀行 App 會因此無法使用。

## 安全機制

- 變更前先將原始值寫入儲存空間，變更後再讀回確認。
- 若某項設定之後被你自己改過，還原時會先詢問，不會直接覆蓋。
- ROOT 模組不修改任何系統檔案，只在開機時以處理過的副本覆蓋其上；系統更新後若不相符就不會套用。
- 開機失敗後，ROOT 模組與 LSPosed 部分會自動停用。
- 若要自行關閉所有 Hook，請執行 `su -c 'setprop persist.dejima.off 1'` 並重新開機。
- 軟重啟（只重啟 Android，不重開手機）後，請重新啟動 Shizuku。舊的 Shizuku 程序雖然還在，但已沒有 App 能連上。若已啟用 ROOT 模組的「開機自動啟動 Shizuku」，則會自動處理。

修改系統必然有風險。請先備份，並了解如何在停用模組的狀態下開機。

## 回報問題

1. 開啟 Dejima，重現一次問題，等待 3 秒。
2. 到「設定」>「回報問題」產生報告，不需要接電腦。
3. 檢查內容後，附在 [Issue](https://github.com/kizaki-R/Dejima/issues) 中。

報告會先移除帳號、號碼、IP 位址與你選擇的 App，傳送前仍請自行檢查。

## 隱私

Dejima 不收集任何資料，只有在你按下「檢查更新」時才會連線，向 GitHub 查詢最新版本。問題報告是一份文字檔，由你自行儲存、檢查與分享。

## 建置

需要 JDK 21 與 Android SDK。

```sh
./gradlew :app:assembleDebug
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug
```

正式版預設不簽章。設定下列環境變數後才會簽章：`DEJIMA_KEYSTORE_PATH`、`DEJIMA_KEYSTORE_PASSWORD`、`DEJIMA_KEY_ALIAS`、`DEJIMA_KEY_PASSWORD`。

專案架構與新增機型的方式見 [CONTRIBUTING.md](CONTRIBUTING.md)（英文）。

## 授權

[GPL-3.0](LICENSE)。Dejima 建立在許多專案的研究成果上，完整名單見 [NOTICE](NOTICE)。本專案與 Google 及各手機廠商無關。

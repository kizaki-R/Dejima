# Dejima（出島）

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**一橋之隔，兩個世界**

[English](README.md)

陸版手機硬體不錯，但系統在海外處處受限：通知延遲或收不到、Google 功能缺漏、電源鍵只能叫出品牌自家助理。Dejima 會找出這些限制並逐項解除，每項變更都會先讓你看過，也都能還原。

一個 APK 有兩種模式，隨時可以切換：

| 模式 | 需要 | 可使用的內容 |
|---|---|---|
| Shizuku | [Shizuku](https://shizuku.rikka.app/)，不需要 ROOT | 背景限制、預設助理、私人 DNS、網路檢查、預載 App 與大部分工具 |
| Root | ROOT（Magisk、KernelSU、APatch）與 LSPosed（API 101 以上） | 包含 Shizuku 模式的功能，另可在開機過程中進行變更，並直接修改系統行為 |

兩者都沒有時，仍可檢查這支手機受到哪些限制。

需要 Android 10 以上。

介面有四種風格，各有淺色與深色：海洋（預設）、簡約、極客、柔彩，可在設定中切換。海洋的玻璃折射效果需要 Android 13，較舊的版本會以一般樣式顯示。

## 功能

| | Shizuku | ROOT | LSPosed |
|---|:-:|:-:|:-:|
| 讓 Google Play 服務保持運作 | ✓ | ✓ | |
| 查看推播連線狀態並重新連線 | ✓ | ✓ | |
| 允許所選 App 在背景執行 | ✓ | ✓ | |
| 讓推播能喚醒所選 App | | | ✓ |
| 待機時維持推播連線 | | | ✓ |
| 避免系統在半夜關閉 Wi-Fi（榮耀、小米、ColorOS） | ✓ | ✓ | |
| 待機時更常檢查推播連線 | ✓ | ✓ | |
| 檢查 Google Play 服務的系統例外，並補上缺少的項目 | 僅檢查 | ✓ | |
| 移除 Google App 用來判斷的陸版標記 | | ✓ | ✓ |
| 將 Google 設為助理，電源鍵也能使用 | ✓ | ✓ | ✓ |
| 圈選搜尋 | ✓ | ✓ | |
| 長按導航條啟動圈選搜尋（榮耀、小米） | ✓ | ✓ | ✓ |
| 叫出品牌自家助理時，改為開啟 Gemini、ChatGPT 或其他助理 | ✓ | ✓ | |
| Google 文字轉語音 | ✓ | ✓ | |
| 停用預載 App | ✓ | ✓ | |
| 開機自動啟動 Shizuku | | ✓ | |
| 對所選 App 隱藏開發者選項或無障礙服務 | ✓¹ | ✓¹ | ✓ |
| 私人 DNS、網路檢查、時間伺服器、鍵盤、個別 App 語言、平板顯示 | ✓ | ✓ | |
| 不經品牌安裝程式安裝 APK | ✓ | ✓ | |

¹ 未使用 LSPosed 時，使用這些 App 期間整支手機都會關閉對應設定，螢幕關閉後恢復。

每項功能都會標示它是 Android 標準機制、可能可用，還是此系統不支援。

## 測試狀況

目前是早期版本。Android 標準功能與 ROOT 模組已在 Android 模擬器（13 與 16）上測試。不分品牌的 LSPosed 功能也已在模擬器上測試（Android 16、KernelSU、LSPosed 2.2.1）。榮耀 WIN RT2（MagicOS 11）實機已試過需要 Shizuku 的部分、ROOT 模組，以及數項 LSPosed 功能：移除陸版標記、維持 Google 為助理、長按導航條與電源鍵、隱藏開發者選項。紅米 K90 Ultra（陸版 HyperOS 4）實機只試過 Shizuku 模式：將 Google 設為助理、長按導航條與電源鍵、取代品牌自家助理、隱藏開發者通知與開發者選項、個別 App 的背景執行與語言，以及網路相關工具。HyperOS 4 不允許透過 Shizuku 停用預載 App，因此在該系統上改為凍結。**整夜維持推播連線，以及多數其他品牌專屬的部分，尚未在實機上確認。** 這些做法整理自他人的研究，App 內會標示「可能可用，尚未實測」。歡迎回報結果。

| 系統 | 可辨識 | 品牌專屬處理 |
|---|:-:|---|
| 小米 HyperOS | ✓ | 自啟動、防止凍結、推播送達、電源鍵、導航條 |
| OPPO、一加、realme（ColorOS 系列） | ✓ | 防止凍結、推播送達、電源鍵 |
| vivo OriginOS | ✓ | 電源鍵 |
| 榮耀 MagicOS | ✓ | 防止凍結、助理、導航條 |
| 其他 | | 僅 Android 標準功能 |

## 安全機制

- 變更前先將原始值寫入儲存空間，變更後再讀回確認。
- 若某項設定之後被你自己改過，還原時會先詢問，不會直接覆蓋。
- ROOT 模組不修改任何系統檔案，只在開機時以處理過的副本覆蓋其上；系統更新後若不相符就不會套用。
- 開機失敗後，ROOT 模組與 LSPosed 部分會自動停用。
- 原始值儲存在 App 內，解除安裝前請先到「設定」全部還原。
- 若要自行關閉所有 Hook，請執行 `su -c 'setprop persist.dejima.off 1'` 並重新開機。
- 軟重啟（只重啟 Android，不重開手機）後，請重新啟動 Shizuku。舊的 Shizuku 程序雖然還在，但已沒有 App 能連上。若已啟用 ROOT 模組的「開機自動啟動 Shizuku」，則會自動處理。

修改系統必然有風險。請先備份，並了解如何在停用模組的狀態下開機。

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

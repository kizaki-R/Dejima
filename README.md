# Dejima（出島）

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="brand/lockup/lockup-on-dark.png">
  <img src="brand/lockup/lockup-on-light.png" alt="Dejima" width="360">
</picture>

**一橋之隔，兩個世界**

**繁體中文**｜[English](README.en.md)｜[简体中文](README.zh-CN.md)

陸版手機硬體不錯，帶到海外卻常卡在系統：通知晚到或收不到，Google 功能不完整，長按電源鍵只叫得出品牌自家助理。Dejima 會找出這些限制，讓你一項一項解開。動手前會先列出要改什麼，改完也能還原。

> **目前是測試版（0.x）。** 使用前請先備份重要資料，並看過[測試狀況](#測試狀況)與[已知限制](#已知限制)。

一個 APK 有兩種模式，隨時可以切換：

| 模式 | 需要 | 可使用的內容 |
|---|---|---|
| Shizuku | [Shizuku](https://shizuku.rikka.app/)，不需要 ROOT | 背景限制、預設助理、私人 DNS、網路檢查、預載 App 與大部分工具 |
| Root | ROOT（Magisk、KernelSU、APatch）與 LSPosed（API 101 以上） | Shizuku 模式的全部功能，再加上開機過程中的變更，以及直接修改系統行為 |

兩者都沒有時，仍可檢查這支手機受到哪些限制。

需要 Android 10 以上。介面有繁體中文、簡體中文與英文，風格有海洋（預設）、簡約、極客、柔彩四種，各有淺色與深色。海洋的玻璃折射效果要 Android 13 以上才看得到。

## 開始使用

1. 從 [Releases](https://github.com/kizaki-R/Dejima/releases) 下載 `Dejima-版本.apk` 並安裝。
2. 開啟 Dejima，依照嚮導選擇模式並完成設定。
3. 先看「體檢」頁，確認品牌與系統是否正確。
4. 一次只套用一項，確認沒問題再套用下一項。

助理、長按電源鍵與圈選搜尋需要 [Google](https://play.google.com/store/apps/details?id=com.google.android.googlequicksearchbox) App，文字轉語音需要 Google 的[語音辨識及合成](https://play.google.com/store/apps/details?id=com.google.android.tts)。要使用 Gemini，請再安裝 [Gemini](https://play.google.com/store/apps/details?id=com.google.android.apps.bard)。

ColorOS 系列安裝 Dejima 時可能顯示「開發者身分未驗證」。請按說明文字裡的「繼續安裝」，不是推薦 App 旁邊的「安裝」。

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
| 移除 Google App 用來判斷的陸版標記，讓快速分享（Quick Share）等功能重新出現 | | ✓ | ✓ |
| 將 Google 設為助理 | ✓ | ✓ | ✓ |
| 長按電源鍵開啟助理 | ✓ | ✓ | ✓ |
| 圈選搜尋 | ✓ | ✓ | |
| 長按導航條啟動圈選搜尋（榮耀、小米、ColorOS） | ✓ | ✓ | ✓² |
| 叫出品牌自家助理時，改為開啟 Gemini、ChatGPT 或其他助理 | ✓ | ✓ | |
| 停用品牌自家助理（小愛、小布、YOYO 等） | ✓⁵ | ✓ | |
| Google 文字轉語音 | ✓ | ✓ | |
| 選取密碼金鑰（Passkey）時改用 Google 視窗（小米） | | | ✓ |
| 停用預載 App | ✓³ | ✓ | |
| 開機自動啟動 Shizuku | | ✓ | |
| 對所選 App 隱藏開發者選項或無障礙服務 | ✓⁴ | ✓⁴ | ✓ |
| 隱藏常駐的 USB 偵錯與開發者選項通知 | ✓ | ✓ | |
| 私人 DNS、網路檢查、時間伺服器、鍵盤、個別 App 語言、平板顯示 | ✓ | ✓ | |
| 不經品牌安裝程式安裝 APK | ✓ | ✓ | |

¹ 僅小米 HyperOS。<br>
² 僅榮耀。<br>
³ HyperOS 4 不允許透過 Shizuku 停用預載 App，因此改為凍結。<br>
⁴ 未使用 LSPosed 時，使用這些 App 期間整支手機都會關閉對應設定，螢幕關閉後恢復。<br>
⁵ 小米需使用 Root 模式。Shizuku 模式目前只有 realme GT7 Pro 的使用者回報可用，榮耀等其他品牌還沒測過。

每項功能都會標示「已在此系統實測」、「Android 標準機制」、「可能可用，尚未實測」或「此系統不支援」。

## 測試狀況

**Shizuku 與 Root 兩種模式都在這四台陸版手機上實測過：**

| 手機 | 系統 |
|---|---|
| 榮耀 WIN RT2 | MagicOS 11（Android 17） |
| 紅米 K90 Ultra | HyperOS 4（Android 17） |
| realme GT6 | realme UI 7.0（ColorOS 系列，Android 16） |
| 一加 Ace 5 至尊版 | ColorOS 16（Android 16） |

將 Google 設為助理、長按電源鍵與導航條、隱藏開發者選項與開發者通知，四台都看到效果。移除陸版標記四台都確認過，並在一加和 realme 上看到快速分享重新出現；實際傳檔還沒測。讓推播喚醒 App，在榮耀、紅米和 realme 上確認過。允許所選 App 在背景執行、取代品牌自家助理，目前只有紅米確認過效果。停用品牌自家助理，在榮耀、紅米和 realme 的 Root 模式下確認過。密碼金鑰改用 Google 視窗後，紅米在 Discord 登入時視窗不再一閃就關，也找得到存好的金鑰。

榮耀、紅米和 realme 原本會在半夜關閉 Wi-Fi，套用「半夜不斷網」後各測一晚，11 小時都沒有斷線。一加測試時本來就不會關。

「定時檢查推播連線」在四台上都會執行，平均多耗電約 0～4 mA，各只測過一次。我們看過一次檢查讓中斷的連線馬上恢復，也看過一次沒幫上忙，所以 App 裡仍標示「可能可用」。

以上實測大多用開發版，正式安裝檔出自同一份程式。realme GT6 已用正式版複測過 Root 模式，其他三台還沒有完整複測。

**使用者在 Shizuku 模式下回報：**

| 手機 | 系統 | 回報可用 |
|---|---|---|
| OPPO Find X6 Pro | ColorOS 17（Android 17） | 助理、長按電源鍵、長按主畫面鍵開圈選搜尋、隱藏無障礙服務 |
| 榮耀 WIN | MagicOS 11（Android 17） | 長按主畫面鍵開圈選搜尋 |
| realme GT5 | realme UI 4.0（Android 13） | 助理、長按電源鍵、長按導航條與主畫面鍵開圈選搜尋 |
| realme GT7 Pro | realme UI 6.0（Android 15） | 助理、停用小布、長按導航條開圈選搜尋 |

**vivo OriginOS、國際版系統與其他機型都還沒有實機測過**，做法整理自他人的研究。有試過的話，歡迎回報結果。

| 系統 | 可辨識 | 品牌專屬處理 |
|---|:-:|---|
| 小米 HyperOS | ✓ | 自啟動、防止凍結、推播送達、半夜不斷網、電源鍵、導航條、密碼金鑰 |
| OPPO、一加、realme（ColorOS 系列） | ✓ | 防止凍結、推播送達、半夜不斷網、電源鍵、導航條 |
| 榮耀 MagicOS | ✓ | 防止凍結、推播送達、半夜不斷網、助理、電源鍵、導航條 |
| vivo OriginOS | ✓ | 電源鍵（未實測） |
| 其他 | | 僅 Android 標準功能 |

## 已知限制

- OPPO Pad Mini 陸版（ColorOS 17）長按導航條沒有反應，還在查原因。
- 在小愛的設定裡切換「電源鍵喚醒」，會蓋掉 Dejima 的「長按電源鍵」。遇到時請在 Dejima 重新套用這一項。
- 設定寫進去卻沒有作用時，畫面仍可能顯示「已由 Dejima 套用」。請以實際效果為準。
- 榮耀的系統可能會停止常被推播喚醒的 App。重要的 App 請到系統的「應用啟動管理」改為手動管理，三個項目都允許。
- 部分陸版系統寫死了網路檢查的網址或時間伺服器，遇到時就改不了。
- 使用 Shizuku 模式時，手機重新開機後要再啟動一次 Shizuku，背景功能才會恢復。
- 使用 Shizuku 模式時，請讓「USB 偵錯」保持開啟。只開無線偵錯的話，關閉它或離開目前的 Wi-Fi 後，Shizuku 會停止，圈選搜尋等背景功能也會失效。
- Shizuku 通常需要開啟開發者選項，有些銀行 App 會因此無法使用。

## 安全機制

- 改設定之前先把原始值存下來，改完再讀一次，確認真的寫進去。
- 套用後你自己又改過的設定，還原時會先問，不會直接蓋掉。
- ROOT 模組不修改任何系統檔案，只在開機時用處理過的副本蓋在上面。系統更新後對不上，就不會套用。
- 開機失敗後，ROOT 模組與 LSPosed 部分會自動停用。
- 想自己關閉所有 Hook，請執行 `su -c 'setprop persist.dejima.off 1'` 並重新開機。
- 軟重啟（只重啟 Android，不重開手機）後也要重新啟動 Shizuku，因為舊的程序雖然還在，App 已經連不上。啟用 ROOT 模組的「開機自動啟動 Shizuku」就會自動處理。

修改系統一定有風險。使用 Root 模式前，請先確認你會在停用模組的狀態下開機。

## 回報問題

1. 開啟 Dejima，把問題重現一次，等 3 秒。
2. 到「設定」>「回報問題」產生報告，不需要接電腦。
3. 把報告附在 [Issue](https://github.com/kizaki-R/Dejima/issues) 中。

報告會先移除帳號、號碼、IP 位址與你選擇的 App，但傳之前還是請自己看一遍。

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

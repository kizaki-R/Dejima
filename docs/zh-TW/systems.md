# 各系統的專屬做法與測試狀況

[← 回到 README](../../README.md)｜[功能比較](features.md)｜**繁體中文**｜[English](../en/systems.md)｜[简体中文](../zh-CN/systems.md)

各品牌對 Android 的修改不同，同一項功能可能需要不同的做法。本頁說明各系統的特殊處理、需要手動完成的步驟，以及實測範圍。

- [共通事項](#共通事項)
- [小米 HyperOS](#小米-hyperos)
- [榮耀 MagicOS](#榮耀-magicos)
- [ColorOS（OPPO、一加、realme）](#colorosoppo一加realme)
- [vivo OriginOS](#vivo-originos)
- [國際版與其他系統](#國際版與其他系統)
- [測試狀況](#測試狀況)

## 共通事項

| 情況 | 說明 |
|---|---|
| 使用 Shizuku 模式 | 請保持「USB 偵錯」開啟。只開啟無線偵錯時，關閉無線偵錯或離開目前的 Wi-Fi 會使 Shizuku 停止，背景功能隨之中斷 |
| 重新開機或軟重啟後 | Shizuku 模式須重新啟動 Shizuku，背景功能才會恢復。Root 模式會自動恢復，並可使用[開機自動啟動 Shizuku](features.md#開機自動啟動-shizuku) |
| 更新 Dejima 後 | 使用 LSPosed 功能時，更新的內容於下次重新開機後生效。更新後請等待約 1 分鐘再重新開機 |

## 小米 HyperOS

**準備步驟**：在開發者選項開啟「USB 偵錯（安全設定）」。

| 項目 | HyperOS 的行為 | Dejima 的做法 |
|---|---|---|
| 背景執行 | App 離開畫面數秒後即被凍結，標準的電池最佳化豁免無法避免 | 加入系統的背景無限制清單 |
| 自啟動 | 未允許時，App 無法在背景由通知啟動 | 由 Dejima 代為設定 |
| 夜間 Wi-Fi | 「夜間休眠省電」會關閉 Wi-Fi | 關閉該設定 |
| 長按電源鍵 | 使用小米專用的設定，忽略 Android 標準設定 | 寫入小米專用的設定 |
| 長按導覽列 | 陸版缺少畫圈搜尋所需的系統服務 | 讀取觸控位置後啟動畫圈搜尋 |
| 停用小愛或預載 App | 系統拒絕 Shizuku 停用 | 小愛需要 Root；預載 App 在 Shizuku 模式改為凍結 |
| 密碼金鑰 | 陸版的登入視窗會立即關閉 | 登記輔助服務，或以 LSPosed 改用 Google 的視窗 |
| 時間伺服器 | 固定使用 `pool.ntp.org` | 不需要變更 |
| 安裝 APK | 首次安裝必須經過系統的安全檢查 | 交由系統的安裝畫面接續 |

**注意**：在小愛的設定中變更「電源鍵喚醒」，會覆寫 Dejima 的「長按電源鍵啟動助理」，此時請重新套用。

## 榮耀 MagicOS

| 項目 | MagicOS 的行為 | Dejima 的做法 |
|---|---|---|
| 助理 | YOYO 會立即改回助理設定 | Shizuku 與 Root 停用 YOYO；LSPosed 阻止改回，可保留 YOYO |
| 夜間 Wi-Fi | 「休眠時始終保持網路連接」關閉時會中斷 Wi-Fi | 開啟該設定 |
| 長按電源鍵 | 使用 Android 標準設定 | 寫入標準設定 |
| 長按導覽列 | 陸版關閉系統內建的畫圈搜尋 | 手勢導航讀取系統紀錄，三鍵導航讀取觸控位置；LSPosed 直接調整系統介面 |
| 凍結與連線限制 | 待機時可能限制 Google Play 服務 | 需要 LSPosed |

**手動步驟**：系統會停止經常由通知喚醒的 App。重要的 App 請在「應用啟動管理」改為手動管理，並允許全部三個項目。Shizuku 與 Root 均無法代為設定。

## ColorOS（OPPO、一加、realme）

**準備步驟**

1. 在開發者選項開啟「停用權限監控」。ColorOS 16 將其改名為「Disable system optimization」，位於「App」區塊的最後一項，僅在手機語言為英文時顯示；開啟後可以切換回中文。
2. 安裝 Dejima 時若顯示「開發者身分未驗證」，請選擇說明文字中的「繼續安裝」，而非推薦 App 旁的「安裝」。

| 項目 | ColorOS 的行為 | Dejima 的做法 |
|---|---|---|
| 背景執行 | 不參考 Android 標準的電池最佳化豁免 | 標準設定，並須手動允許（見下方） |
| 助理 | 可能凍結 Google App，造成助理沒有反應 | 啟動助理前先將其喚醒 |
| 夜間 Wi-Fi | 「睡眠待機最佳化」會關閉 Wi-Fi | 關閉該設定 |
| 長按電源鍵 | 固定啟動小布，忽略標準設定 | 背景監聽電源鍵；LSPosed 直接調整系統行為 |
| 長按導覽列 | 沒有可用的系統設定 | 讀取觸控位置後啟動畫圈搜尋 |
| 停用小布或預載 App | 允許 Shizuku 停用 | 直接停用 |
| 安裝 APK | 首次安裝必須由使用者確認 | 交由系統的安裝畫面接續 |

**手動步驟**：接收通知的 App 請在系統設定開啟「自動啟動」與「允許完全背景行為」。這兩項由系統保護，Shizuku 無法代為設定。

**已知問題**：OPPO Pad Mini 陸版（ColorOS 17）長按導覽列沒有反應，原因尚在調查。

## vivo OriginOS

尚無實機測試。做法依據公開研究整理，長按電源鍵需要 LSPosed。

## 國際版與其他系統

國際版系統與其他品牌使用 Android 標準功能，不套用陸版系統的專屬做法。不適用的功能列於各分頁的「不適用於這支手機」。

## 測試狀況

### 由開發者實測

| 手機 | 系統 | Shizuku | Root | LSPosed |
|---|---|:-:|:-:|:-:|
| 榮耀 WIN RT2 | MagicOS 11（Android 17） | ✓ | ✓ | ✓ |
| 紅米 K90 Ultra | HyperOS 4（Android 17） | ✓ | ✓ | ✓ |
| realme GT6 | realme UI 7.0（ColorOS 系列，Android 16） | ✓ | ✓ | ✓ |
| 一加 Ace 5 至尊版 | ColorOS 16（Android 16） | ✓ | ✓ | ✓ |

四台均為陸版手機。✓ 表示已在該模式進行測試，不代表每項功能都已確認；逐項結果見[功能比較](features.md)。

### 由使用者回報（Shizuku 模式）

| 手機 | 系統 | 回報可用的功能 |
|---|---|---|
| OPPO Find X6 Pro | ColorOS 17（Android 17） | 助理、長按電源鍵、長按主畫面鍵啟動畫圈搜尋、隱藏無障礙服務 |
| 榮耀 WIN | MagicOS 11（Android 17） | 長按主畫面鍵啟動畫圈搜尋 |
| realme GT5 | realme UI 4.0（Android 13） | 助理、長按電源鍵、長按導覽列與主畫面鍵啟動畫圈搜尋 |
| realme GT7 Pro | realme UI 6.0（Android 15） | 助理、停用小布、長按導覽列啟動畫圈搜尋 |
| REDMI K80 Ultra | HyperOS 3（Android 16） | 助理、長按電源鍵 |
| Redmi K50 Ultra | HyperOS 3（Android 15） | 助理、長按導覽列啟動畫圈搜尋 |
| Xiaomi 14 | HyperOS 4（Android 17） | 助理、長按電源鍵、長按導覽列啟動畫圈搜尋 |

其他機型尚無實機測試，歡迎透過 [Issue](https://github.com/kizaki-R/Dejima/issues) 回報結果。

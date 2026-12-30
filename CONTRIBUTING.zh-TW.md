# 貢獻說明

[English](CONTRIBUTING.md)｜**繁體中文**｜[简体中文](CONTRIBUTING.zh-CN.md)

## 回報你的手機使用情況

這是目前最有幫助的貢獻。請使用「Phone report / 機型回報」範本建立 [Issue](https://github.com/kizaki-R/Dejima/issues)，在 Dejima「設定」的「回報問題」產生報告，檢查內容後附上。報告會預先移除帳號、號碼、App 名稱與個人設定，但仍請自行確認。

請說明功能是否經過實際測試。「開關顯示為已套用」與「關閉螢幕一小時後仍收到訊息」是兩種不同的結果。

## 新增或修正系統

`rom-rules/rom_profiles.json` 記錄各品牌的辨識方式：

| 欄位 | 說明 |
|---|---|
| `match` | 用來辨識品牌的系統屬性，符合其中一項即可 |
| `versionProps` | 讀取版本的位置，採用最先符合的項目 |
| `regionRules` | 用來區分陸版與國際版的屬性。請選擇能反映所安裝系統的屬性，而非硬體型號 |
| `assistantPackages` | 品牌內建的助理，須附上來源 |
| `settingsScreens` | 品牌自有的背景限制設定頁面，須附上來源。Dejima 會提供第一個存在的頁面 |
| `protectedPackages` | 不得停用的套件，在所有手機上都會受到保護 |

提交 Pull Request 時，請附上規則所依據的 `getprop` 輸出，並移除序號。

`rom-rules/preinstalled_apps.json` 由其他專案的清單產生。如需禁止停用某個套件，請加入 `protectedPackages`。沒有來源時，請勿新增可停用的項目。

## 專案架構

| 模組 | 用途 |
|---|---|
| `core/core-module-api` | 定義功能、套用方式與單一設定項目（`Cell`） |
| `core/core-safety` | 記錄原始值、寫入、讀回確認與還原，並移除報告中的個人資料 |
| `core/core-privilege` | Shizuku、Root、指令與目前狀態 |
| `core/core-rom` | 辨識系統 |
| `core/core-rootmodule` | Magisk、KernelSU 與 APatch 模組 |
| `core/core-prefs` | App 與 Hook 共用的資料 |
| `features` | 所有功能，以宣告方式撰寫 |
| `xposed` | 在系統內執行的 Hook |
| `app` | 使用者介面 |

## 修改規則

- 功能只宣告目標值，僅由 `ChangeEngine` 寫入系統。
- 指令一律以參數清單表示，不得以設定值拼接 Shell 指令。
- Hook 使用方法前必須先檢查其簽章，不符時不做任何動作。發生錯誤時，必須維持系統未經修改時的行為。
- 與通知相關的 Hook，只能放行由真正的 Google Play 服務傳送、且目標為使用者所選 App 的通知。
- 只有在實體手機上確認過的系統，才能將功能標示為已實測。
- 所有文字都必須加入 `values`、`values-zh-rTW` 與 `values-zh-rCN`。
- `README.md` 為繁體中文，修改時請一併更新 `README.en.md` 與 `README.zh-CN.md`。本文件的三種語言版本也須同步更新。
- `docs/` 以相同的三種語言提供功能比較與各系統的說明。做法、結果或測試機型有變更時，請更新所有語言的兩份文件。只有在實體手機上看到效果時，才能標示 ✓。
- 採用其他專案的研究成果時，請註明來源與授權。不得複製未提供授權，或授權與 GPL-3.0 不相容的程式碼。

## 發布

以下內容供維護者參考。

版本號由三個數字組成，`1.0.0` 之前皆為測試版。一般更新增加最後一個數字，何時增加中間的數字由維護者決定。發布標題須加上「Beta」，例如「Dejima 0.4.5 Beta」，但請勿在 GitHub 勾選「pre-release」，否則 App 找不到更新。App 只能辨識 `v0.2.0` 這類標籤，不支援 `-beta.1` 等附加文字。

發布前先更新 `app/build.gradle.kts` 中的版本號，推送後等待 CI 通過，再推送相同版本的標籤。APK 目前由維護者在本機建置、簽章與檢查，並連同 SHA-256 檔案手動發布。`release.yml` 可由標籤自動完成相同流程，目前已停用。App 依這兩個檔案的名稱尋找更新，因此檔名不得變更。

## 提交 Pull Request 之前

```sh
./gradlew test testDebugUnitTest :app:lintDebug :app:verifyXposedApkDebug :app:verifyXposedApkRelease :features:assembleDebugAndroidTest :xposed:assembleDebugAndroidTest
```

`features` 與 `xposed` 另有裝置測試。這些測試會變更實際設定，請只在模擬器上執行。Hook 測試會在該 Android 版本的系統程式碼中查找所有目標，執行時需要 `am instrument --no-hidden-api-checks`。

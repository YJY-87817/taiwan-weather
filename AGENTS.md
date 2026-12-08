# AGENTS.md

## Agent 工作方式

本文件是提供給 Codex 與其他程式代理的 repository 層級指示。若使用者或更高層級指示與本文件衝突，遵循較高優先級指示。

### 開始工作前
- 先閱讀 `README.md`、`CLAUDE.md`、`docs/CODE_REVIEW.md`、`SECURITY.md`、Gradle 設定、資料層、ViewModel、Compose UI 與相關測試。
- 本專案為 Kotlin／Jetpack Compose Android App，資料來源為中央氣象署開放資料，背景工作使用 WorkManager。
- 修改前先確認 API dataset、欄位定義、時間語意與資料流；不可自行編造觀測值、預報欄位或特報狀態。
- 檢查 Git 狀態與呼叫流程，不覆蓋使用者未提交的修改。

### 實作原則
- 解析資料時正確處理缺值、欄位型別、測站與鄉鎮對應；不得將缺值偽裝成 0 或有效觀測。
- 區分觀測時間、預報有效時間、特報有效區間、颱風分析時間與地震發生／發布時間，正確處理時區及跨日。
- 授權碼依既有方式儲存在 App 私有空間並使用 Android Keystore；不可寫入 log、APK 或明文備份。
- 定位只在使用者授權且功能需要時執行；背景通知不得描述為即時災防警報或地震速報。
- WorkManager 與 Coroutine 須處理取消、重試、去重、生命週期、網路及電池限制。

### Code Review 與驗證
- 審查完整 PR Diff 與 parser、ViewModel、UI 狀態，先讀 `docs/CODE_REVIEW.md`。
- Critical／High findings 是合併阻擋項，修正後重新驗證。
- 建議驗證：
  ```bash
  ./gradlew lintDebug
  ./gradlew testDebugUnitTest
  ./gradlew assembleDebug
  ```
- 修改定位、通知、Widget、Keystore 或 WorkManager 時，需列出 Android 實機驗證情境；未實測不得標示通過。

### 提交規則
- PR 使用 `.github/PULL_REQUEST_TEMPLATE.md`。
- 每次 commit 前執行可用的 `/code-review`；若環境沒有此指令，明確說明並手動依 `docs/CODE_REVIEW.md` 審查。
- 不提交 CWA 授權碼、release signing key、release keystore、個資、位置紀錄或正式環境設定。專案既有的 `app/debug.keystore` 是公開 debug signing key，為維持本機與 CI debug APK 簽章一致，允許保留與提交；不得將此例外延伸至任何 release signing credential。

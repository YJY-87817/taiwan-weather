# CLAUDE.md

## 專案工作規則

- 專案為 Kotlin／Jetpack Compose Android App；先讀 `README.md`、Gradle 設定、資料層、ViewModel、Compose UI 及既有測試。
- 保持資料來源為中央氣象署開放資料；不自行編造觀測值、預報欄位、特報狀態或資料集對應。
- 先確認資料模型與解析器如何處理缺值、欄位型別、測站、鄉鎮及時間，再調整 UI。
- 區分觀測時間、預報有效時間、特報有效區間、颱風分析時間及地震發生／發布時間；時間顯示使用正確時區。
- 授權碼須留在 App 私有空間並透過 Android Keystore 加密；不寫入 log、APK、備份或遠端服務。
- 定位只在使用者授權且功能需要時執行；背景通知依最後選取地點，不可描述為即時災防警報或地震速報。
- WorkManager 工作需考慮重試、唯一工作、網路限制與電池限制；Coroutine 必須尊重取消及生命週期。
- 修改通知、Widget、背景工作、權限或 Keystore 時，補測試並明確列出需實機驗證的 Android 情境。
- 變更前檢查 `git status` 與資料流，不覆蓋使用者的未提交修改。

## Commit 與 PR 流程

1. 審查前先閱讀 `docs/CODE_REVIEW.md`，檢查完整 Diff、API parser、ViewModel 與 UI 狀態。
2. 每次 commit 前執行 `/code-review`；若目前環境沒有此指令，明確說明並逐項手動套用 `docs/CODE_REVIEW.md`，不可聲稱已執行。
3. Critical／High 問題先修正；不要為了讓測試通過而放寬權限或吞掉資料錯誤。
4. 執行 lint、unit test 與 APK build；實機專屬功能需將未驗證部分標示為 Not Tested。
5. PR 使用 `.github/PULL_REQUEST_TEMPLATE.md`；不得把 debug signing key 當成正式發行簽章。

## 驗證命令

```bash
./gradlew lintDebug
./gradlew testDebugUnitTest
./gradlew assembleDebug
```
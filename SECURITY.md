# SECURITY.md

## 安全性政策

本專案為 Kotlin／Jetpack Compose Android App，使用中央氣象署開放資料、定位、通知、Widget 與 WorkManager。位置、授權碼及本機資料需採最小必要原則處理。

## 安全審查重點

### API 金鑰與機密
- CWA 授權碼不得硬編碼於原始碼、提交至 Git、寫入 log、Analytics 或可公開取得的 APK 資源。
- 依專案既有設計將授權碼存於 App 私有空間並以 Android Keystore 保護；不得自行改為明文偏好設定。
- 不提交 release signing key、release keystore、密碼或 CI secrets。專案既有的 `app/debug.keystore` 是公開 debug signing key，允許為維持本機與 CI debug APK 簽章一致而提交；此例外不適用於任何 release signing credential。

### 位置與個人資料
- 只在功能需要且使用者授權時取得位置；拒絕權限或關閉定位服務時提供合理替代方式。
- 不持續收集或傳送背景位置；不得將精確位置寫入一般 log 或不必要的分析事件。
- 收藏地點、最近地點與通知設定需留在必要範圍，不外洩使用者個人資料。

### 網路與資料可信度
- HTTPS 連線；不關閉憑證驗證以繞過連線錯誤。
- API 回應、外部資料與 deep link 均視為不可信輸入，驗證型別、範圍、長度及預期資料集。
- 網路錯誤或過期快取不可偽裝成即時觀測、官方警報或地震速報。
- 不把伺服器回傳文字直接當成 HTML 或可執行內容。

### Android 權限與背景執行
- 僅宣告功能所需權限；定位、通知等權限需在正確時機說明用途。
- 遵守 Android 版本權限差異，尤其 Android 13+ 通知權限。
- WorkManager 工作需尊重取消、網路／電池限制及唯一工作政策；不得用背景工作繞過使用者權限。
- Widget 與通知不得洩漏不必要的敏感位置或個人資訊。

### 依賴與發行
- 檢查 Gradle 依賴來源、版本與已知漏洞；正式簽章與 debug signing 分離。
- 發行 APK／AAB 不得包含授權碼、release 私鑰、測試帳號或開發環境資料。

## 弱點回報

請勿在公開 Issue、PR 或討論中張貼可利用的弱點細節、授權碼、簽章金鑰或精確個資。請透過 [GitHub 私密弱點回報](https://github.com/YJY-87817/taiwan-weather/security/advisories/new) 提交安全性問題。若該功能尚未啟用或連結不可用，請勿改以公開貼文揭露細節；請先透過 GitHub repository 維護者頁面聯絡維護者，請其啟用 Private vulnerability reporting 或提供私密回報管道。

## 審查依據

Code Review 依 `docs/CODE_REVIEW.md`；此文件不取代 Android 權限審核、正式簽章管理或實機安全測試。

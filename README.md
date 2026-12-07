# 台灣天氣

使用[中央氣象署開放資料](https://opendata.cwa.gov.tw/)的 Android 天氣 App，提供臺灣各鄉鎮的即時天氣、預報與天氣特報。

## 功能

- **即時天氣：** 溫度、濕度、風、氣壓、雨量和紫外線，並標示來源測站與觀測時間。點「本日雨量」可展開過去 1、3、24 小時和 3 天的累積雨量。
- **預報：** 未來 3 天的氣溫趨勢與預報（近期逐時，之後每 3 小時），以及未來 1 週的每日預報。
- **天氣特報：** 顯示所在縣市目前的警特報、有效時間和完整內容。
- **日出日落：** 所在縣市今天的日出、日落時刻。
- **地震報告：** 所在縣市最近 3 則有感地震的時間、規模和震度，點開可看震央、深度、各縣市震度，並連到氣象署的報告頁。這是地震發生後才發布的報告，不是地震速報。
- **地點：** 可用手機定位或手動選擇縣市鄉鎮，也能收藏常用地點。
- **通知：** 在首頁最下方的「通知設定」開啟。可以在所在縣市有新的天氣特報、或特報延長與更新時通知，也可以在所在縣市的震度達到 3 級、4 級或 5 弱以上時通知地震（預設關閉）。通知的是 App 最後顯示的地點，不會在背景定位。背景大約每 15 分鐘以上檢查一次，通知可能比氣象署發布晚，不是即時警報，也不是地震速報；緊急災害請以政府的災防告警細胞廣播為準。
- **桌面小工具：** 2×2 的「目前天氣」小工具，顯示 App 最後顯示地點的氣溫、天氣、今日高低溫、觀測時間，有特報時加上標記，點一下打開 App。大約每 30 分鐘更新一次，打開 App 看天氣時也會一起更新。深淺色跟手機系統，Android 12 以上會用桌布的顏色。
- **外觀：** 標題列的日／月按鈕可以切換淺色和深色，App 會記住你的選擇。
- **離線：** 連不上氣象署時顯示上次儲存的資料，並標示儲存時間。

目前只有 debug 版，還沒有正式版簽章。

開啟通知時，Android 13 以上會詢問通知權限。背景檢查和小工具更新用 WorkManager，它會另外加上喚醒裝置、讀取網路狀態、開機後重新排程和前景服務這幾個一般權限，都不會跳出詢問。

## 安裝與設定

1. 到[氣象資料開放平台](https://opendata.cwa.gov.tw/)登入會員，取得授權碼。
2. 在 Android 8.0 以上的手機安裝 APK。
3. 開啟 App，輸入授權碼並按「驗證並儲存」。

之後要更換授權碼，可以點首頁最下方的「授權碼設定」。

所有 debug 版都用專案裡的同一把金鑰（`app/debug.keystore`）簽章，新版可以直接覆蓋安裝舊版。這把金鑰是公開的，只用來讓 debug 版能互相更新，不是正式版簽章。

授權碼只會存在手機上的 App 私有空間，以 Android 系統金鑰庫的金鑰加密，並排除在雲端備份和換機轉移之外。如果系統金鑰失效（例如重設手機的鎖定方式），App 會請你重新輸入授權碼。授權碼不會打包進 APK，所以 APK 可以分享，每位使用者輸入自己的授權碼即可。

## 從原始碼建置

需要 JDK 17 以上和 Android SDK Platform 37。安裝 Android Studio 就兩者都有（JDK 在安裝目錄的 `jbr`），可以直接用它開啟專案，或在指令列建置。

Windows：

```bash
JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ./gradlew.bat assembleDebug
```

macOS 和 Linux（`java` 已是 17 以上時不必設定 `JAVA_HOME`）：

```bash
./gradlew assembleDebug
```

APK 會產生在 `app/build/outputs/apk/debug/app-debug.apk`。

如果沒有用 Android Studio 開啟過專案，請先建立 `local.properties` 指定 SDK 位置，或設定 `ANDROID_HOME` 環境變數。這個檔案不會納入版本控制：

```properties
sdk.dir=C\:\\Users\\<使用者名稱>\\AppData\\Local\\Android\\Sdk
```

macOS 的預設位置是 `~/Library/Android/sdk`，Linux 是 `~/Android/Sdk`。

執行單元測試和 lint（macOS 和 Linux 把 `./gradlew.bat` 換成 `./gradlew`）：

```bash
JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ./gradlew.bat testDebugUnitTest lintDebug
```

每次推送和 PR 都會在 GitHub Actions 跑同樣的檢查，報告可以在該次執行的 Artifacts 下載。

## 使用的資料集

| 資料集 | 用途 |
|---|---|
| `O-A0003-001` | 10 分鐘綜觀氣象觀測 |
| `O-A0001-001` | 全測站逐時觀測，用來判斷所在鄉鎮及補足測站 |
| `F-D0047-001`～`F-D0047-087` | 各縣市鄉鎮預報；3 天與 1 週各一個資料集 |
| `W-C0033-001` | 各縣市目前的警特報 |
| `W-C0033-002` | 警特報的完整內容 |
| `O-A0002-001` | 雨量站的累積雨量；雨量站清單下載一次後保存 30 天 |
| `A-B0062-001` | 各縣市日出日落時刻 |
| `E-A0015-001` | 顯著有感地震報告 |
| `E-A0016-001` | 小區域有感地震報告 |

## 專案結構

```text
app/src/main/java/tw/personal/cwaweather/
├── MainActivity.kt        進入點與定位權限
├── WeatherViewModel.kt    畫面狀態與載入流程
├── data/                  API、回應解析、離線快取、地點與授權碼儲存
└── ui/WeatherScreen.kt    Jetpack Compose 畫面
app/src/test/              單元測試與真實 API 回應樣本
```

## 資料來源

天氣資料來源為交通部中央氣象署。

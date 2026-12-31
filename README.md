# Web2APK

![Version](https://img.shields.io/badge/version-v6.0.0-111827?style=flat-square)
![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-0F766E?style=flat-square)
![Tech](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-2563EB?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-4B5563?style=flat-square)

> Turn any website into a signed, installable Android `.apk` or Google Play `.aab` directly on your phone — with persistent background web push notifications and a built-in message sender, no computer or Android Studio required.  
> 直接在 Android 手機上將任何網站打包成可安裝的已簽章 `.apk` 或 Google Play `.aab` — 內建關掉 App 仍持續推播的背景網頁訊息與發訊息程式，無需電腦或 Android Studio。

[English](#english) | [繁體中文](#繁體中文)

---

## English

### Overview

**Web2APK** (`v6.0.0`) is an on-device Android app builder written in Kotlin and Jetpack Compose. It packages any website URL into:

- A standalone, 4-byte aligned, cryptographically signed (**JAR v1 + APK Signature Scheme v2**) `.apk` ready for direct installation on Android 7.0+
- A Google Play–spec, protobuf-encoded, JAR-signed **Android App Bundle (`.aab`)** built directly on your phone

No PC, no cloud compilation server, and no account sign-in required.

---

### What's New in v6.0.0

- **On-Device Android App Bundle (`.aab`) Export**: Build, save, and share Google Play–ready `.aab` bundles (`BundleConfig.pb`, protobuf `base/manifest/AndroidManifest.xml`, `base/resources.pb`, `classes.dex`, icons, and JAR signature) directly on-device.
- **Persistent Background Web Push (Works When App Is Closed)**: Generated apps continue checking your web message endpoint and delivering high-priority Android notifications even after the user closes/swipes away the app or reboots the device.
- **Built-in Web Message Sender & Endpoint Tester**: Test-fetch your JSON message endpoint live or send push messages (`HTTP POST`) straight from Web2APK Studio.
- **Web Push JS Bridge (`window.Web2ApkPush`) + Web `Notification` Polyfill**: Let web pages trigger instant native notifications or configure background polling dynamically.

---

### Features

- **On-Device Signed `.apk` & `.aab` Packaging**
  - **Signed APK**: Patches binary `AndroidManifest.xml` (AXML) and `resources.arsc` on-device with your custom app name, package ID, version code/name, screen orientation, icons, and config, then produces a 4-byte aligned `.apk` signed with **JAR v1 + APK Signature Scheme v2**.
  - **Google Play AAB**: Patches AAPT2 protobuf `AndroidManifest.xml` and `resources.pb`, generates `BundleConfig.pb`, bundles `base/` module assets, and signs the `.aab` with JAR signatures verified by `jarsigner` and `aapt2`.
- **Background Web Messages (Survives App Close & Reboot)**
  - Uses Android's persistent **`JobScheduler` (`setPersisted(true)`)** paired with **`AlarmManager.setAndAllowWhileIdle`** and a **`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`** receiver so background polling stays alive after closing the app or restarting the phone.
  - Supports custom polling intervals (`15m`, `30m`, `60m`, `120m`), optional `Authorization` / custom headers, `ETag` (`If-None-Match`) bandwidth optimization, message ID deduplication, and notification tap deep-linking straight to the message's `url`.
- **Built-in Web Message Sender & API Tester**
  - Open **Builder → WebView → Send / Test Web Message** to verify your server's JSON endpoint via `HTTP GET` or dispatch a message payload (`{id, title, body, url, timestamp}`) via `HTTP POST`.
- **Automatic Website Icon Fetching**
  - Automatically detects and downloads `apple-touch-icon`, favicons, or `og:image` from the target URL and embeds them as square and round launcher icons (with manual image upload override).
- **Chrome-less Fullscreen & `DisplayCutout` Safe Area**
  - Generated apps launch without an extra top toolbar or progress bar and hide the system status bar while automatically applying `DisplayCutout` safe-area padding so punch-hole cameras and notches never overlap page content.
- **Smart In-App External URL Popup**
  - Links to external domains and `window.open()` / `target="_blank"` popups open inside an in-app modal overlay with a top-right **`✕`** close button.
  - When an external flow (such as OAuth sign-in or payment checkout) redirects back to your app's own domain, cookies are flushed automatically, the popup closes, and the callback URL opens seamlessly in the main page.
- **Android Runtime Permissions & JavaScript Bridges**
  - Toggle **Camera**, **Location**, **Microphone**, and **File Uploads** per project.
  - Automatically requests enabled permissions on launch, handles WebView `WebRTC` (`getUserMedia`) and `HTML5 Geolocation` prompts, and exposes native JS APIs to your webpage.
- **9-Language Instant Switcher + Follow System**
  - Full localization for **English, 繁體中文, 简体中文, 日本語, 한국어, Español, Français, Deutsch, Português**, plus automatic system language detection with instant in-app switching.
- **Live Preview, GitHub Auto-Update & Zero-Login Local Storage**
  - Interactive in-app WebView simulator with splash replay and popup testing, built-in GitHub Releases update checker, and private on-device Room (SQLite) storage with zero sign-in required.

---

### Web Message JSON Format & JS Bridges

#### 1. Server JSON Response Format (`GET` Endpoint)

Your endpoint can return a single JSON object, a JSON array, or an object wrapping `messages`, `notifications`, or `items`:

```json
{
  "messages": [
    {
      "id": "msg_1001",
      "title": "New Order Received",
      "body": "Tap to view order #1001 in the app.",
      "url": "https://your-site.com/orders/1001"
    }
  ]
}
```

#### 2. Web Push JS Bridge (`window.Web2ApkPush`)

```js
// Trigger an immediate native Android notification
window.Web2ApkPush?.notify("Hello", "Instant alert from your website", location.href);

// Configure background polling endpoint dynamically at runtime
window.Web2ApkPush?.configure("https://your-site.com/api/messages.json", "Bearer token", 15);

// Trigger an immediate background check
window.Web2ApkPush?.checkNow();

// Toggle background web push
window.Web2ApkPush?.setEnabled(true);
const enabled = window.Web2ApkPush?.isEnabled();
```

#### 3. Permissions JS Bridge (`window.Web2ApkPermissions`)

```js
window.Web2ApkPermissions?.requestAllPermissions();
window.Web2ApkPermissions?.requestCamera();
window.Web2ApkPermissions?.requestMicrophone();
window.Web2ApkPermissions?.requestLocation();
window.Web2ApkPermissions?.requestNotifications();
const granted = window.Web2ApkPermissions?.hasPermission("android.permission.CAMERA");
```

---

### Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3
- **APK / AAB Packaging Engine**: Custom on-device AXML & `resources.arsc` patcher, pure-Kotlin AAPT2 Protobuf editor (`AndroidManifest.xml`, `resources.pb`, `BundleConfig.pb`), 4-byte aligned packager, pure-Kotlin RSA-2048 JAR v1 & APK Signature Scheme v2 signer
- **Background Push Runtime**: `JobScheduler` (`setPersisted(true)`), `AlarmManager`, `BroadcastReceiver` (`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`), `NotificationManager`
- **Local Storage**: Android Jetpack Room (SQLite) with KSP and non-destructive schema migrations

---

### Getting Started

#### Download Prebuilt Artifacts
Download `Web2APK.apk` (direct Android install) or `Web2APK.aab` (App Bundle) from **GitHub Releases** or the repository root, and install `Web2APK.apk` on any Android 7.0+ (API 24+) device.

#### Build & Verify from Source

```bash
# Build debug APK (app/build/outputs/apk/debug/app-debug.apk)
./gradlew :app:assembleDebug

# Build debug Android App Bundle (app/build/outputs/bundle/debug/app-debug.aab)
./gradlew :app:bundleDebug

# Run unit & APK/AAB verification tests (apksigner + jarsigner + aapt2)
./gradlew :app:testDebugUnitTest
```

---

### License

This project is licensed under the [MIT License](LICENSE).

---

## 繁體中文

### 簡介

**Web2APK**（`v6.0.0`）是一款使用 Kotlin 與 Jetpack Compose 開發的裝置端 Android 應用打包工具，能直接在手機上將任何網站網址封裝為：

- 已完成 4-byte 對齊與 **JAR v1 + APK Signature Scheme v2** 簽章的獨立可安裝 `.apk`
- 符合 Google Play 規範、採用 Protobuf 編碼並完成 JAR 簽章的 **Android App Bundle（`.aab`）**

全程本機運算、免電腦、免雲端編譯、無需登入帳號。

---

### v6.0.0 更新亮點

- **裝置端直接匯出 Google Play `.aab` 檔案**：內建純 Kotlin Protobuf 打包引擎，可直接在手機上產生、儲存與分享包含 `BundleConfig.pb`、`base/manifest/AndroidManifest.xml`、`base/resources.pb` 與簽章的 `.aab`。
- **關閉 App 後仍持續推播的背景網頁訊息**：透過持久 `JobScheduler`、`AlarmManager` 與開機廣播自動續跑，即使使用者滑掉關閉 App 或重新開機，仍會定時拉取網頁訊息並發送系統通知。
- **內建「網頁發訊息程式」與 API 測試工具**：可於 Web2APK 內直接測試讀取訊息 JSON 端點（`GET`），或直接撰寫標題、內容與跳轉網址發送推播訊息（`POST`）。
- **新增 `window.Web2ApkPush` JS 橋接與 Web `Notification` 支援**：網頁端可隨時呼叫原生通知或動態設定背景推播端點。

---

### 核心功能

- **裝置端直接生成 `.apk` 與 `.aab`**
  - **已簽章 APK**：即時寫入自訂 App 名稱、Package ID、版本號、螢幕方向與網站設定，完成 4-byte 對齊與 **v1 / v2 簽章**，支援 Android 7.0 以上直接安裝。
  - **Google Play AAB**：即時改寫 Protobuf 格式的 Manifest 與 `resources.pb`、生成 `BundleConfig.pb` 並完成 JAR 簽章，通過官方 `jarsigner` 與 `aapt2` 驗證。
- **背景網頁訊息推播（關掉 App 不中斷）**
  - 採用 Android 系統持久排程 **`JobScheduler`（`setPersisted(true)`）**、**`AlarmManager.setAndAllowWhileIdle`** 與 **`BOOT_COMPLETED`／`MY_PACKAGE_REPLACED`** 開機與更新自動恢復機制。
  - 支援自訂檢查週期（15／30／60／120 分鐘）、選填 `Authorization` 驗證標頭、`ETag` 省流量比對、訊息 ID 去重，點擊通知可直接開啟該訊息指定網址。
- **內建網頁發訊息程式**
  - 於 **建置器 → 網頁引擎 → 開啟發訊息程式 / 測試推播** 即可驗證 API JSON 格式是否正確，或直接發送新訊息至你的網頁訊息端點。
- **自動擷取網站圖示作為桌面 Icon**
  - 輸入網址後自動擷取 `apple-touch-icon`、Favicon 或 `og:image`，嵌入成為方形與圓形桌面圖示，也支援手動上傳圖片覆蓋。
- **無頂欄全螢幕與挖孔螢幕安全區自適應**
  - 生成的 App 頂部完全無工具列與載入條，啟動時自動隱藏狀態列，並透過 `DisplayCutout` 自動套用安全邊距，確保前鏡頭挖孔與瀏海不遮擋頁面內容。
- **智慧外部連結彈出視窗**
  - 開啟外部網域或 `window.open()`／`target="_blank"` 新視窗時，於 App 內彈出專屬視窗並附帶右上角 **`✕`** 關閉鈕；若導回原 App 網域（如 OAuth 登入或金流回調），會自動同步 Cookie、關閉彈窗並在主頁面載入回調網址。
- **執行期權限與 JS 橋接**
  - 每個專案可獨立開關**相機**、**定位**、**麥克風**與**檔案上傳**，啟動與 WebRTC／GPS 請求時自動申請權限，並提供 `window.Web2ApkPermissions` 與 `window.Web2ApkPush` 介面。
- **9 國語言即時切換與跟隨系統**
  - 支援 **English、繁體中文、简体中文、日本語、한국어、Español、Français、Deutsch、Português** 及跟隨系統語系，免重啟即時切換。
- **即時預覽、GitHub 自動檢查更新與免登入本機儲存**
  - 內建 WebView 模擬器、GitHub Releases 新版檢查，所有專案與建置紀錄皆以 Room（SQLite）安全保存於本機裝置。

---

### 網頁訊息 API 格式與 JS 介面

#### 1. 伺服器回傳 JSON 格式（`GET` 端點）

支援單筆物件、陣列，或以 `messages`／`notifications`／`items` 包裝的陣列：

```json
{
  "messages": [
    {
      "id": "msg_1001",
      "title": "收到新通知",
      "body": "點擊立即開啟最新網頁訊息。",
      "url": "https://your-site.com/inbox"
    }
  ]
}
```

#### 2. 網頁呼叫推播與權限 JS 橋接

```js
// 立即發送一則原生 Android 通知
window.Web2ApkPush?.notify("哈囉", "這是來自網頁的即時通知", location.href);

// 動態設定背景輪詢端點與間隔（分鐘）
window.Web2ApkPush?.configure("https://your-site.com/api/messages.json", "Bearer token", 15);

// 立即檢查一次遠端訊息
window.Web2ApkPush?.checkNow();

// 主動申請裝置權限（含通知權限）
window.Web2ApkPermissions?.requestNotifications();
window.Web2ApkPermissions?.requestAllPermissions();
```

---

### 開發與建置

#### 直接下載使用
前往 **GitHub Releases**（或專案根目錄）下載 `Web2APK.apk` 直接安裝於 Android 7.0（API 24）以上裝置；根目錄亦同步提供 `Web2APK.aab`。

#### 從原始碼編譯與測試

```bash
# 編譯 Debug APK
./gradlew :app:assembleDebug

# 編譯 Debug AAB（Android App Bundle）
./gradlew :app:bundleDebug

# 執行單元測試與 APK / AAB 簽章驗證測試（apksigner + jarsigner + aapt2）
./gradlew :app:testDebugUnitTest
```

---

### 授權條款

本專案採用 [MIT License](LICENSE) 開源授權。

# Web2APK

![Version](https://img.shields.io/badge/version-v7.0.0-111827?style=flat-square)
![Platform](https://img.shields.io/badge/Android-7.0%2B%20(API%2024%2B)-0F766E?style=flat-square)
![Tech](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-2563EB?style=flat-square)
![License](https://img.shields.io/badge/license-MIT-4B5563?style=flat-square)

> Turn any website — or a grouped bundle of related websites — into a signed, installable Android `.apk` or Google Play `.aab` directly on your phone, with offline site icons, Android launcher shortcuts, persistent background web push, and a built-in message sender — no computer or Android Studio required.  
> 直接在 Android 手機上將單一網站或多個同類別網站群組打包成可安裝的已簽章 `.apk` 或 Google Play `.aab` — 內建離線網站圖示、動態桌面捷徑、關掉 App 仍持續推播的背景網頁訊息與發訊息程式，無需電腦或 Android Studio。

[English](#english) | [繁體中文](#繁體中文)

---

## English

### Overview

**Web2APK** (`v7.0.0`) is an on-device Android app builder written in Kotlin and Jetpack Compose. It packages any website URL — or a grouped bundle of related websites — into:

- A standalone, 4-byte aligned, cryptographically signed (**JAR v1 + APK Signature Scheme v2**) `.apk` ready for direct installation on Android 7.0+
- A Google Play–spec, protobuf-encoded, JAR-signed **Android App Bundle (`.aab`)** built directly on your phone

No PC, no cloud compilation server, and no account sign-in required.

---

### What's New in v7.0.0

- **Grouped Multi-Site Bundle Apps (Issue #1)**: Combine up to 12 related URLs into a single signed `.apk` or `.aab` with single-add, bulk multi-line URL paste, and a `"Site Bundle"` starter template.
- **Per-Site Icon Fetching, Offline Embedding & 2×2 Bundle Collage Icon**: Automatically fetch each site's icon, embed them offline inside generated `.apk` (`assets/site_icons/`) and `.aab` (`base/assets/site_icons/`), and optionally generate a 2×2 collage launcher icon with one tap.
- **Floating Site Hub & Android Dynamic Launcher Shortcuts**: Switch between bundled sites seamlessly via an unobtrusive floating pill and 2-column Site Hub sheet, long-press launcher shortcuts (`ShortcutManager`, API 25+), or the `window.Web2ApkSites` JS bridge.
- **Multi-Domain Smart Routing**: Automatically keeps your primary domain, all grouped site domains, full-URL bottom nav domains, and custom allowed domains in-app while routing external links cleanly to the smart popup or system browser.

---

### Features

- **On-Device Signed `.apk` & `.aab` Packaging**
  - **Signed APK**: Patches binary `AndroidManifest.xml` (AXML) and `resources.arsc` on-device with your custom app name, package ID, version code/name, screen orientation, icons, bundled site icons, and config, then produces a 4-byte aligned `.apk` signed with **JAR v1 + APK Signature Scheme v2**.
  - **Google Play AAB**: Patches AAPT2 protobuf `AndroidManifest.xml` and `resources.pb`, generates `BundleConfig.pb`, bundles `base/` module assets (including offline `base/assets/site_icons/`), and signs the `.aab` with JAR signatures verified by `jarsigner` and `aapt2`.
- **Grouped Multi-Site Bundle Mode & Floating Site Hub**
  - Group up to **12 related URLs** under a single category/app using single-add, **Bulk Paste URLs** (one URL per line), or the **"Site Bundle"** starter blueprint.
  - Switch sites smoothly inside the fullscreen WebView via an unobtrusive floating Site Hub pill and 2-column native icon sheet, or jump straight to any site via **Android dynamic launcher shortcuts** (`ShortcutManager`, API 25+) on icon long-press.
- **Automatic Website & Per-Site Icon Fetching + 2×2 Collage Icon**
  - Automatically detects and downloads `apple-touch-icon`, favicons, or `og:image` for both your main app and every bundled site, embedding them offline inside the generated `.apk` and `.aab`.
  - Generate a **2×2 Bundle Collage** launcher icon from your grouped site icons in one tap (or override with any custom image).
- **Multi-Domain Smart Routing & In-App External URL Popup**
  - Automatically keeps your primary domain, all grouped site domains, full-URL bottom navigation domains, and optional **Extra In-App Domains** inside the main WebView.
  - External links and `window.open()` / `target="_blank"` popups open inside an in-app modal overlay with a top-right **`✕`** close button (or the system browser). When an external flow (such as OAuth sign-in or checkout) redirects back to any in-scope domain, cookies flush automatically, the popup closes, and the callback URL loads seamlessly in the main page.
- **Background Web Messages (Survives App Close & Reboot)**
  - Uses Android's persistent **`JobScheduler` (`setPersisted(true)`)** paired with **`AlarmManager.setAndAllowWhileIdle`** and a **`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`** receiver so background polling stays alive after closing the app or restarting the phone.
  - Supports custom polling intervals (`15m`, `30m`, `60m`, `120m`), optional `Authorization` / custom headers, `ETag` (`If-None-Match`) bandwidth optimization, message ID deduplication, and notification tap deep-linking straight to the message's `url`.
- **Built-in Web Message Sender & API Tester**
  - Open **Builder → WebView → Send / Test Web Message** to verify your server's JSON endpoint via `HTTP GET` or dispatch a message payload (`{id, title, body, url, timestamp}`) via `HTTP POST`.
- **Chrome-less Fullscreen & `DisplayCutout` Safe Area**
  - Generated apps launch without an extra top toolbar or progress bar and hide the system status bar while automatically applying `DisplayCutout` safe-area padding so punch-hole cameras and notches never overlap page content.
- **Android Runtime Permissions & JavaScript Bridges**
  - Toggle **Camera**, **Location**, **Microphone**, and **File Uploads** per project.
  - Automatically requests enabled permissions on launch, handles WebView `WebRTC` (`getUserMedia`) and `HTML5 Geolocation` prompts, and exposes `window.Web2ApkPermissions`, `window.Web2ApkPush`, and `window.Web2ApkSites` to your webpage.
- **9-Language Instant Switcher + Follow System**
  - Full localization for **English, 繁體中文, 简体中文, 日本語, 한국어, Español, Français, Deutsch, Português**, plus automatic system language detection with instant in-app switching.
- **Live Preview, GitHub Auto-Update & Zero-Login Local Storage**
  - Interactive in-app WebView simulator with Site Hub sheet preview, splash replay, and popup testing; built-in GitHub Releases update checker; and private on-device Room (SQLite) storage with non-destructive migrations (`v1 → v2 → v3`) and zero sign-in required.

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

#### 4. Grouped Sites JS Bridge (`window.Web2ApkSites`)

```js
// Read bundled sites as JSON array
const sites = JSON.parse(window.Web2ApkSites?.getSitesJson() || "[]");

// Open the native Site Hub sheet or switch to a site by index
window.Web2ApkSites?.openHub();
window.Web2ApkSites?.openSite(1);
```

---

### Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3
- **APK / AAB Packaging Engine**: Custom on-device AXML & `resources.arsc` patcher, pure-Kotlin AAPT2 Protobuf editor (`AndroidManifest.xml`, `resources.pb`, `BundleConfig.pb`), offline per-site asset bundler (`assets/site_icons/`), 4-byte aligned packager, pure-Kotlin RSA-2048 JAR v1 & APK Signature Scheme v2 signer
- **Generated App Runtime**: Fullscreen WebView, multi-domain routing, Floating Site Hub overlay, `ShortcutManager` dynamic launcher shortcuts (API 25+), `JobScheduler` (`setPersisted(true)`), `AlarmManager`, `BroadcastReceiver` (`BOOT_COMPLETED` / `MY_PACKAGE_REPLACED`), `NotificationManager`
- **Local Storage**: Android Jetpack Room (SQLite) with KSP and non-destructive schema migrations (`v1 → v2 → v3`)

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

**Web2APK**（`v7.0.0`）是一款使用 Kotlin 與 Jetpack Compose 開發的裝置端 Android 應用打包工具，能直接在手機上將單一網站或多個同類別網站群組封裝為：

- 已完成 4-byte 對齊與 **JAR v1 + APK Signature Scheme v2** 簽章的獨立可安裝 `.apk`
- 符合 Google Play 規範、採用 Protobuf 編碼並完成 JAR 簽章的 **Android App Bundle（`.aab`）**

全程本機運算、免電腦、免雲端編譯、無需登入帳號。

---

### v7.0.0 更新亮點

- **多網站群組打包模式（Issue #1）**：可將最多 12 個同類別網站整合進同一個已簽章 `.apk` 與 `.aab`，支援單筆新增、多行批次貼上網址與「多網站群組」範本。
- **自動抓取各站圖示、離線封裝與一鍵 2×2 群組圖示**：自動下載各網站圖示並離線封裝進 `.apk`／`.aab`，更可一鍵合成 2×2 拼貼桌面圖示。
- **懸浮網站切換器與 Android 動態桌面捷徑**：全螢幕 WebView 內建低干擾懸浮切換鈕與雙欄 Site Hub 選單，支援長按 App 圖示快速直達各子站（`ShortcutManager`）及 `window.Web2ApkSites` JS 橋接。
- **多網域智慧路由**：自動將主站、群組內所有子站、底部導覽完整網址與自訂白名單網域保留在 App 內瀏覽，其餘外部連結由智慧彈窗或系統瀏覽器處理。

---

### 核心功能

- **裝置端直接生成 `.apk` 與 `.aab`**
  - **已簽章 APK**：即時寫入自訂 App 名稱、Package ID、版本號、螢幕方向、群組離線圖示與網站設定，完成 4-byte 對齊與 **v1 / v2 簽章**，支援 Android 7.0 以上直接安裝。
  - **Google Play AAB**：即時改寫 Protobuf 格式的 Manifest 與 `resources.pb`、封裝離線 `base/assets/site_icons/`、生成 `BundleConfig.pb` 並完成 JAR 簽章，通過官方 `jarsigner` 與 `aapt2` 驗證。
- **多網站群組打包模式與懸浮 Site Hub**
  - 單一 App 最多可整合 **12 個同類別網站**，支援單筆新增、**多行批次貼上網址**與「多網站群組」範本。
  - 全螢幕 WebView 內建低干擾懸浮切換鈕與原生雙欄 Site Hub 選單，並自動註冊 **Android 動態桌面捷徑**（`ShortcutManager`，Android 7.1+），長按 App 圖示即可直達指定網站。
- **自動擷取主站與各子站圖示＋一鍵 2×2 拼貼群組圖示**
  - 自動擷取主站與群組內每個網站的 `apple-touch-icon`、Favicon 或 `og:image`，離線封裝進 `.apk`／`.aab`，並可一鍵合成 **2×2 拼貼桌面圖示**（亦支援手動上傳覆蓋）。
- **多網域智慧路由與外部連結彈出視窗**
  - 自動將主站網域、群組內所有子站網域、底部導覽完整網址與選填的 **額外允許內開網域** 保留於 App 內瀏覽。
  - 外部連結與 `window.open()`／`target="_blank"` 新視窗可由 App 內彈窗（附右上角 **`✕`** 關閉鈕）或系統瀏覽器開啟；若導回任一允許網域（如 OAuth 登入或金流回調），會自動同步 Cookie、關閉彈窗並在主頁面載入回調網址。
- **背景網頁訊息推播（關掉 App 不中斷）**
  - 採用 Android 系統持久排程 **`JobScheduler`（`setPersisted(true)`）**、**`AlarmManager.setAndAllowWhileIdle`** 與 **`BOOT_COMPLETED`／`MY_PACKAGE_REPLACED`** 開機與更新自動恢復機制。
  - 支援自訂檢查週期（15／30／60／120 分鐘）、選填 `Authorization` 驗證標頭、`ETag` 省流量比對、訊息 ID 去重，點擊通知可直接開啟該訊息指定網址。
- **內建網頁發訊息程式**
  - 於 **建置器 → 網頁引擎 → 開啟發訊息程式 / 測試推播** 即可驗證 API JSON 格式是否正確，或直接發送新訊息至你的網頁訊息端點。
- **無頂欄全螢幕與挖孔螢幕安全區自適應**
  - 生成的 App 頂部完全無工具列與載入條，啟動時自動隱藏狀態列，並透過 `DisplayCutout` 自動套用安全邊距，確保前鏡頭挖孔與瀏海不遮擋頁面內容。
- **執行期權限與 JS 橋接**
  - 每個專案可獨立開關**相機**、**定位**、**麥克風**與**檔案上傳**，啟動與 WebRTC／GPS 請求時自動申請權限，並提供 `window.Web2ApkPermissions`、`window.Web2ApkPush` 與 `window.Web2ApkSites` 介面。
- **9 國語言即時切換與跟隨系統**
  - 支援 **English、繁體中文、简体中文、日本語、한국어、Español、Français、Deutsch、Português** 及跟隨系統語系，免重啟即時切換。
- **即時預覽、GitHub 自動檢查更新與免登入本機儲存**
  - 內建 WebView 模擬器（支援互動式懸浮 Site Hub 預覽）、GitHub Releases 新版檢查，所有專案與建置紀錄皆以 Room（SQLite）無損升級（`v1 → v2 → v3`）安全保存於本機裝置。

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

#### 2. 網頁呼叫推播、權限與群組網站 JS 橋接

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

// 讀取群組網站清單、開啟原生 Site Hub 或切換至指定子站
const sites = JSON.parse(window.Web2ApkSites?.getSitesJson() || "[]");
window.Web2ApkSites?.openHub();
window.Web2ApkSites?.openSite(1);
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

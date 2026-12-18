# Web2APK

> Turn any website into a signed, installable Android `.apk` directly on your phone — no computer or Android Studio required.  
> 直接在 Android 手機上將任何網站打包成可安裝的已簽章 `.apk`，無需電腦或 Android Studio。

[English](#english) | [繁體中文](#繁體中文)

---

## English

### Overview

**Web2APK** is an Android app builder written in Kotlin and Jetpack Compose that packages any website URL into a standalone, 4-byte aligned, cryptographically signed (JAR v1 + APK Signature Scheme v2) `.apk` directly on-device.

### Features

- **On-Device Signed APK Generation**
  - Patches `AndroidManifest.xml` (AXML) and `resources.arsc` on-device with your custom app name, package ID, version code/name, orientation, and embedded settings.
  - Produces a 4-byte aligned `.apk` signed with **JAR v1 + APK Signature Scheme v2**, ready for direct installation on Android 7.0+.
- **Automatic Website Icon Fetching**
  - Automatically detects and fetches `apple-touch-icon`, favicons, or `og:image` from the target URL and embeds them as the generated app's square & round launcher icons (with custom icon upload override).
- **Chrome-less & Status-Bar-Free Fullscreen Experience**
  - Generated apps have no top toolbar or loading bar and automatically hide the Android system status/notification bar on launch (with display cutout/notch support).
- **Smart In-App External URL Popup**
  - Opening links to other domains or `window.open()` / `target="_blank"` popups opens an in-app modal popup window with a top-right **`✕`** button to jump straight back to the app.
  - When the popup redirects back to your app's own domain (e.g., OAuth login or payment callbacks), cookies are flushed automatically, the popup closes, and the returned URL loads directly in the main app page.
- **Android Runtime Permissions & JS Bridge**
  - Toggle **Camera**, **Location**, **Microphone**, and **File Uploads** per project.
  - Generated apps automatically request enabled permissions on launch, dynamically handle WebView `WebRTC` (`getUserMedia`) and `HTML5 Geolocation` prompts, and expose `window.Web2ApkPermissions` to web pages:
    ```js
    window.Web2ApkPermissions?.requestAllPermissions();
    window.Web2ApkPermissions?.requestCamera();
    window.Web2ApkPermissions?.requestMicrophone();
    window.Web2ApkPermissions?.requestLocation();
    window.Web2ApkPermissions?.requestNotifications();
    const granted = window.Web2ApkPermissions?.hasPermission('android.permission.CAMERA');
    ```
- **Live Preview & Zero-Login Local Storage**
  - Built-in live Android WebView simulator with splash screen replay and external popup testing.
  - Opens directly into your workspace with no sign-in required — all projects and build history are stored privately on-device with Room (SQLite).

### Tech Stack

- **Language & UI**: Kotlin, Jetpack Compose, Material Design 3
- **APK Packaging Engine**: Custom on-device AXML & `resources.arsc` patcher, 4-byte `zipalign`-compatible packager, pure-Kotlin RSA-2048 JAR v1 & APK Signature Scheme v2 signer
- **Local Storage**: Android Jetpack Room (SQLite) with KSP

### Getting Started

#### Install Prebuilt APK
Download `Web2APK.apk` from the **Releases** page (or the root `Web2APK.apk` artifact) and install it on any Android 7.0+ (API 24+) device.

#### Build from Source
```bash
# Build debug APK
./gradlew :app:assembleDebug

# Run unit & APK verification tests (apksigner + aapt2)
./gradlew :app:testDebugUnitTest
```

The generated debug APK will be located at `app/build/outputs/apk/debug/app-debug.apk`.

### License

This project is licensed under the [MIT License](LICENSE).

---

## 繁體中文

### 簡介

**Web2APK** 是一款使用 Kotlin 與 Jetpack Compose 開發的 Android 應用打包工具，能直接在手機上將任意網站網址打包成已完成 4-byte 對齊與 v1 / v2 簽章、可直接安裝的獨立 `.apk` 應用程式。

### 核心功能

- **裝置端直接生成可安裝 APK**
  - 於本機端即時寫入自訂 App 名稱、Package ID、版本號、螢幕方向與 WebView 設定，並完成 **JAR v1 + APK Signature Scheme v2** 簽章，支援 Android 7.0 以上直接安裝與分享。
- **自動擷取網站圖示作為 App Icon**
  - 輸入網址後自動抓取目標網站的 `apple-touch-icon`、Favicon 或 `og:image`，嵌入成為生成 App 的桌面圖示，也支援手動更換自訂圖片。
- **無頂欄、無系統狀態列全螢幕體驗**
  - 生成的 App 頂部完全乾淨無工具列與進度條，開啟時自動隱藏系統狀態列／訊息欄並相容瀏海與挖孔螢幕。
- **智慧外部連結彈出視窗**
  - 開啟其他網域連結或 `window.open()`／`target="_blank"` 新視窗時，會跳出 App 內專屬彈窗，右上角附有 **`✕`** 按鈕可立即關閉跳回 App。
  - 若彈出視窗導回原 App 網域（例如第三方 OAuth 登入或付款回調），會自動同步 Cookie、關閉彈窗並直接以 App 主頁載入導回網址。
- **Android 執行期權限與網頁橋接**
  - 支援為每個專案獨立設定**相機**、**定位**、**麥克風**與**檔案上傳**權限。
  - 生成的 App 會於啟動時自動申請已啟用的權限、即時處理 WebView 的 WebRTC 與 HTML5 定位請求，並提供 `window.Web2ApkPermissions` 供網頁主動呼叫權限申請（含通知權限）。
- **即時預覽與免登入本機儲存**
  - 內建即時 WebView 模擬器可測試畫面、啟動頁與外連彈窗效果。
  - 打開 App 直接進入主畫面、無須登入帳號，所有專案與建置紀錄皆透過 Room（SQLite）安全保存於本機裝置。

### 開發與建置

#### 直接安裝
前往 **Releases** 頁面下載 `Web2APK.apk`（或專案根目錄的 `Web2APK.apk`），於 Android 7.0（API 24）以上裝置安裝即可使用。

#### 從原始碼編譯
```bash
# 編譯 Debug APK
./gradlew :app:assembleDebug

# 執行單元測試與 APK 簽章驗證測試
./gradlew :app:testDebugUnitTest
```

編譯完成後的 APK 位於 `app/build/outputs/apk/debug/app-debug.apk`。

### 授權條款

本專案採用 [MIT License](LICENSE) 開源授權。

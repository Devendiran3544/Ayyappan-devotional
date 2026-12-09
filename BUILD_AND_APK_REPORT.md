# Build & APK Verification Report — Sabarimala Yatra Guide

## 1. Environment
- **Workspace:** `E:\SabarimalaYatraGuide`
- **Gradle / AGP / Kotlin:** Gradle `8.11.1`, AGP `8.5.2`, Kotlin `1.9.24`
- **JDK:** OpenJDK 21 (`C:\Program Files\Android\Android Studio\jbr`)
- **Android SDK:** `compileSdk = 34`, `minSdk = 24`, `targetSdk = 34`

## 2. Build Result
- **Command:** `gradle testDebugUnitTest lintDebug assembleDebug --no-daemon --console=plain --offline`
- **Result:** `BUILD SUCCESSFUL in 6m 6s` (`51 actionable tasks: 17 executed, 34 up-to-date`)

## 3. APK Artifact & Verification
- **APK File Path:** `E:\SabarimalaYatraGuide\app\build\outputs\apk\debug\app-debug.apk`
- **Size:** `22,535,946` bytes
- **`aapt2 dump badging`:**
  - `package`: `com.sabarimala.yatraguide`
  - `versionCode`: `6`
  - `versionName`: `2.4.0`
  - `minSdkVersion`: `24`
  - `targetSdkVersion`: `34`
  - `application-label`: `சபரிமலை யாத்திரை`
- **`apksigner verify --verbose`:**
  - Result: `Verifies`
  - `Verified using v2 scheme (APK Signature Scheme v2): true`
  - `Number of signers: 1`

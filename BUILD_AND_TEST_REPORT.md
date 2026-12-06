# Build & Test Report — Sabarimala Yatra Guide V2.4.0

## 1. Environment & Toolchain Verified
- **Project Root:** `E:\SabarimalaYatraGuide`
- **Build System:** Gradle `8.11.1`, AGP `8.5.2`, Kotlin `1.9.24`
- **JDK / SDK:** OpenJDK 21 (Android Studio JBR), `compileSdk = 34`, `minSdk = 24`, `targetSdk = 34`
- **Application Metadata (`aapt2 dump badging`):**
  - `package`: `com.sabarimala.yatraguide`
  - `versionCode`: `6`
  - `versionName`: `2.4.0`
  - `application-label`: `சபரிமலை யாத்திரை`

## 2. Gradle Verification Results
Command executed: `gradle testDebugUnitTest lintDebug assembleDebug --no-daemon --console=plain` (exit code `0`)

### Unit Tests (`testDebugUnitTest` — 38 / 38 Passed, 0 Failures, 0 Errors, 0 Skipped)
- `com.sabarimala.yatraguide.AstronomicalCalculatorTest`: 6 passed
- `com.sabarimala.yatraguide.PanchangamRepositoryTest`: 3 passed
- `com.sabarimala.yatraguide.PlaybackStateMapperTest`: 3 passed
- `com.sabarimala.yatraguide.SabariPortalParserTest`: 4 passed
- `com.sabarimala.yatraguide.SecurityValidatorTest`: 5 passed
- `com.sabarimala.yatraguide.SongLibraryRepositoryTest`: 2 passed
- `com.sabarimala.yatraguide.TamilCalendarMappingTest`: 3 passed
- `com.sabarimala.yatraguide.TrustedUpdatesRepositoryTest`: 2 passed
- `com.sabarimala.yatraguide.V24MusicCatalogAndDownloadTest`: 4 passed
- `com.sabarimala.yatraguide.V24UiContractTest`: 1 passed
- `com.sabarimala.yatraguide.YatraPreferencesStoreTest`: 5 passed

### Lint (`lintDebug`)
- **Result:** Passed (`0` Errors, `0` Fatal, `10` Warnings)
- **HTML Report:** `app/build/reports/lint-results-debug.html`

## 3. APK Packaging & Signature Verification
- **Primary Output:** `E:\SabarimalaYatraGuide\app\build\outputs\apk\debug\app-debug.apk` (`22,419,806` bytes)
- **Copied Release Artifact:** `E:\SabarimalaYatraGuide\SabarimalaYatraGuide-v2.4.0.apk` (`22,419,806` bytes)
- **`apksigner verify --verbose`:** `Verifies` (APK Signature Scheme v2 = `true`, Number of signers = `1`)

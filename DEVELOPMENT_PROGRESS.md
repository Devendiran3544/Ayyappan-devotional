# Development Progress — Sabarimala Yatra Guide V2.3.0

## Completed in V2.3.0 (Official Sabari Portal Integration)
- [x] Built `SabariPortalParser.kt` & `SabariPortalClient.kt` for defensive, zero-dependency HTTPS parsing of `https://sabariportaldcpta.in/index.php`.
- [x] Upgraded `TrustedUpdatesRepository.kt` with `SabariPortalLiveProvider` (live sync + persistent offline cache + zero-fabrication fallback).
- [x] Added background `networkExecutor` and `refreshUpdatesFeedAsync()` / `window.onNativeUpdatesFeed` bridge to `MainActivity.kt`.
- [x] Upgraded Guide tab with complete 13-step `poojatiming.php` schedule + live offline IST Active/Next Pooja tracker.
- [x] Added official `forest_route_advisory.php` forest checkpoint entry timings & Pamba cleanliness rules to Routes.
- [x] Added official District Administration 24x7 helplines (`sabari_contacts.php`, including `1077`, Police, Health, Fire, KSRTC Nilakkal, TDB Accommodation) + 512-contact directory & Lost/Found links to SOS tab.
- [x] Added Sabari Portal Official Travel & Map Tools (KSRTC Live Transit, 2026–27 Train Timetables, Facilities Map, Highway Service Map, Lost & Found) to Travel tab.
- [x] Added `SabariPortalParserTest.kt` (9 JUnit 4 suites / 30 `@Test` methods total).
- [x] Updated `app/build.gradle.kts` (`v2.3.0`, `versionCode = 5`), `.github/workflows/build-apk.yml`, `SABARI_PORTAL_INTEGRATION.md`, `BUILD_AND_TEST_REPORT.md`, and `README.md`.

## Pending (Requires Android SDK / Gradle Environment)
- [ ] Run `gradle testDebugUnitTest assembleDebug` via GitHub Actions or local Android Studio to execute all 9 JUnit 4 suites and package `SabarimalaYatraGuide-v2.3.0.apk`.

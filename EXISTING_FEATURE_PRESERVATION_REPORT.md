# Existing Feature Preservation Report — Sabarimala Yatra Guide

## Baseline Comparison (Pre-Integration vs Post-Integration)
- **Baseline Branch:** `backup/v2.4.0-pre-api-hub`
- **App Identity:** `com.sabarimala.yatraguide`, `versionCode = 6`, `versionName = "2.4.0"`, `minSdk = 24`, `targetSdk = 34`
- **Permissions (`AndroidManifest.xml`):** Unchanged (`INTERNET`, `ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK`, `POST_NOTIFICATIONS`).
- **Gradle Dependencies (`app/build.gradle.kts`):** Unchanged (no unnecessary dependencies added).

| Feature / Module | Baseline Component | Preservation Status | Verification |
|---|---|---|---|
| Sabari Portal Live Operations & Crowd/Wait Pulse | `SabariPortalClient.kt`, `SabariPortalParser.kt`, `TrustedUpdatesRepository.kt` | **Preserved intact as primary updates source** | `SabariPortalParserTest` (4/4), `TrustedUpdatesRepositoryTest` (2/2), `#guideLivePulseCard` & `#sabariPulseContainer` present |
| Official Booking & External Portals (`sabarimalaonline.org`, `sabariportaldcpta.in`) | `OfficialPilgrimReferences`, `#tab-guide`, `#tab-travel`, `SecurityValidator.isSafeHttpsUrl` | **Preserved intact** | All booking & portal tools preserved in UI; HTTPS-only bridge unchanged |
| Tamil Calendar & Offline Astronomical Panchangam | `AstronomicalCalculator.kt`, `PanchangamRepository.kt`, `TamilCalendarNames.kt`, `SabarimalaEventsCatalog.kt` | **Preserved intact** | `AstronomicalCalculatorTest` (6/6), `PanchangamRepositoryTest` (3/3), `TamilCalendarMappingTest` (3/3) |
| Daily Pooja Schedule & Live IST Ritual Status | `#fullPoojaTimeline`, `#livePoojaBanner`, `renderLivePoojaStatus()` | **Preserved intact** | Preserved untouched in `index.html` |
| Ayyappan Tamil Devotional Music (V2.4 + 6 Categories + Media3) | `DevotionalPlaybackService.kt`, `SongLibraryRepository.kt`, `DownloadPermissionValidator.kt`, `LicensedAudioDownloadManager.kt`, `ayyappan_catalog_v24.json` | **Preserved intact** | `SongLibraryRepositoryTest` (2/2), `PlaybackStateMapperTest` (3/3), `V24MusicCatalogAndDownloadTest` (4/4), `V24UiContractTest` (1/1) |
| Saranam Chant Topbar Toggle & Tamil TTS | `#chantBtn`, `#saranamChantAudio`, `speakTamil()` | **Preserved intact** | UI hooks & bridge preserved cleanly |
| Notifications & Reminder Channels | `YatraNotificationManager.kt` (5 channels, Android 13 runtime permission) | **Preserved intact (FCM optional)** | `YatraPreferencesStoreTest` (5/5), channels & test notification bridge untouched |
| 108 Japa Counter, Irumudi Checklist, Routes Calculator, Helplines & SOS Dialer | `#japaBtn`, `#checklistContainer`, `calcRoute()`, `helplines`, `openDialer()` | **Preserved intact** | Preserved untouched; verified via `ApiHubZeroRegressionTest` & `SecurityValidatorTest` (5/5) |
| 4 Visual Themes, Accessibility Text Scale & Language Toggle (`ta`/`en`) | `data-theme`, `data-font`, `toggleLang()`, `YatraPreferencesStore.kt` | **Preserved intact & extended to new cards** | All preference keys backward-compatible (`ApiHubZeroRegressionTest`) |

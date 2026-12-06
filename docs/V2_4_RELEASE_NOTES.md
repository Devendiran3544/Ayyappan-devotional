# Release Notes — Sabarimala Yatra Guide V2.4.0 (`versionCode = 6`)

## Summary
Upgrades Sabarimala Yatra Guide from V2.3.0 to **V2.4.0** by integrating a full **Ayyappan Tamil Devotional Music** module alongside all existing temple portal live status, Panchangam, chanting, notifications, travel, and SOS features.

## What's New in V2.4.0
- **6 Ayyappan Music Categories** (`assets/songs/ayyappan_catalog_v24.json`):
  1. Pushpavanam Kuppusamy
  2. K.J. Yesudas Ayyappan Devotional Songs
  3. Srihari Ayyappan Songs
  4. Old Tamil Ayyappan Movie Songs (*Swami Ayyappan* 1975, *Saranam Ayyappa* 1990, *Pistha* 1997)
  5. New Tamil Ayyappan Movie Songs (*Malikappuram* Tamil 2023)
  6. Other Tamil Ayyappan Devotional Songs (*Pallikattu*, *Kanni Moola Ganapathy*, *S.P.B.*, official Sabari Portal chant MP3)
- **Home Featured Music Section & Enhanced Material 3 Music Hub**:
  - Added Featured Ayyappan Music card on the Guide/Home screen with category quick-jump chips.
  - Enhanced song detail sheet showing title, singer, album, movie, year, thumbnail, verified duration, license status, and lyrics.
  - Multi-field search across title, singer, album, movie, year, raga, and lyrics, plus category and source filters.
- **Compliant YouTube Embedded Player**:
  - Uses official `youtube-nocookie.com/embed/...` playback when online, clear offline network warning, automatic pause on background (`onStop`), and external YouTube fallback if embed is disabled by uploader.
- **Compliant Download Manager & Media3 Offline Player**:
  - Enforced by `DownloadPermissionValidator` so YouTube links can never be downloaded.
  - Supports downloading explicitly licensed HTTPS MP3 sources (`sabariportaldcpta.in/audio/saranam.mp3`), progress tracking, cancel, duplicate detection, error retry, and storage management, alongside existing SAF local MP3 import and Media3 ExoPlayer background controls.

## Modified & Added Files
- `app/build.gradle.kts` — bumped `versionCode = 6`, `versionName = "2.4.0"`.
- `app/src/main/java/com/sabarimala/yatraguide/model/MusicCategory.kt` (new)
- `app/src/main/java/com/sabarimala/yatraguide/model/SongItem.kt`
- `app/src/main/java/com/sabarimala/yatraguide/util/SecurityValidator.kt`
- `app/src/main/java/com/sabarimala/yatraguide/data/DownloadPermissionValidator.kt` (new)
- `app/src/main/java/com/sabarimala/yatraguide/data/LicensedAudioDownloadManager.kt` (new)
- `app/src/main/java/com/sabarimala/yatraguide/data/YatraPreferencesStore.kt`
- `app/src/main/java/com/sabarimala/yatraguide/data/SongLibraryRepository.kt`
- `app/src/main/java/com/sabarimala/yatraguide/audio/DevotionalPlaybackService.kt`
- `app/src/main/java/com/sabarimala/yatraguide/MainActivity.kt`
- `app/src/main/assets/songs/ayyappan_catalog_v24.json` (new)
- `app/src/main/assets/index.html`
- `app/src/test/java/com/sabarimala/yatraguide/V24MusicCatalogAndDownloadTest.kt` (new)
- `app/src/test/java/com/sabarimala/yatraguide/V24UiContractTest.kt` (new)
- `app/src/test/java/com/sabarimala/yatraguide/SecurityValidatorTest.kt`
- `app/src/test/java/com/sabarimala/yatraguide/YatraPreferencesStoreTest.kt`
- `docs/V2_4_AYYAPPAN_MUSIC_ARCHITECTURE.md` (new)
- `docs/V2_4_RELEASE_NOTES.md` (new)
- `README.md`

# Sabarimala Yatra Guide (சபரிமலை யாத்திரை வழிகாட்டி) — Version 2.4.0

## What's New in V2.4.0 (Ayyappan Tamil Devotional Music Module)
- **6 Ayyappan Music Categories (`assets/songs/ayyappan_catalog_v24.json`):** Pushpavanam Kuppusamy, K.J. Yesudas, Srihari, Old Tamil Ayyappan Movie Songs, New Tamil Ayyappan Movie Songs, and Other Tamil Ayyappan Devotional Songs.
- **Compliant YouTube Embedded Player + Media3 Offline Playback:** YouTube songs stream online via official `youtube-nocookie.com/embed/...` modal with network-required detection, external watch fallback, and foreground-only lifecycle rules (downloads blocked by `DownloadPermissionValidator`). Offline bundled/imported/licensed tracks play via Media3 ExoPlayer with lock-screen and headset controls.
- **Compliant Download Manager (`LicensedAudioDownloadManager`):** Permits offline MP3 downloads exclusively for verified licensed HTTPS non-YouTube sources (`sabariportaldcpta.in/audio/saranam.mp3`), with progress, cancel, duplicate check, retry, and storage management.
- **Architecture & Catalogue Guide:** See [V2_4_AYYAPPAN_MUSIC_ARCHITECTURE.md](docs/V2_4_AYYAPPAN_MUSIC_ARCHITECTURE.md) and [V2_4_RELEASE_NOTES.md](docs/V2_4_RELEASE_NOTES.md).

## What's New in V2.3.0 (Official Sabari Portal Integration)
- **Sabari Portal Live Operations Pulse (`sabariportaldcpta.in`):** Background HTTPS sync + defensive HTML parser + offline cache with timestamp (Darshan Wait Time, Crowd Status, Weather/Rain Advisory, Pamba Reservoir %, Route Flow Checkpoints, and Portal Announcements — zero fabrication when offline).
- **Full Pooja Schedule + Live IST Ritual Tracker:** Complete 13-ritual daily schedule (`poojatiming.php`) with automatic live IST active/next ritual indicator.
- **Forest Route Entry Timings (`forest_route_advisory.php`):** Exact entry cutoffs for Valadi→Sathram, Sathram/Pullumedu, Azhuthakkadavu, Mukkuzhy, and Urakkuzhi→Sathram Exit + Pamba cleanliness advisory.
- **Official District Admin Helplines (`sabari_contacts.php`):** Added `1077`, Sannidhanam/Pamba Police, Pamba Emergency Health/Hospital, Pamba Fire, KSRTC Nilakkal, TDB Accommodation + 1-tap 512-Contact Directory & Lost/Found portal.
- **Sabari Portal Travel & Map Tools:** 1-tap official links to KSRTC Live Transit, 2026–27 Train Timetables, Pilgrim Facilities Map, Highway Service Map, and Lost & Found Tracker.
- **All V2.2 Features Preserved:** Audited offline Tamil Calendar & Panchangam (ICRC Lahiri + Meeus), Media3 audio-only background player with 6 devotional `.wav` tracks, playlists/favorites/queue/local MP3 import, Tamil TTS chant, 5 notification channels, SecurityValidator hardening, 9 JUnit 4 suites (30 tests), and 4 accessible themes.

## Build Installable Debug APK
- **GitHub Actions:** Push extracted ZIP (including `.github/workflows/build-apk.yml`) → **Actions** tab → download **`SabarimalaYatraGuide-V2.3-APK`** (`SabarimalaYatraGuide-v2.3.0.apk`).
- **Local / Android Studio (JDK 17 + Gradle 8.7 + Android SDK 34):**
  ```bash
  gradle testDebugUnitTest assembleDebug --stacktrace
  ```

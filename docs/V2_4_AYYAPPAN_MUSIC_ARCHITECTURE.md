# Sabarimala Yatra Guide V2.4 — Ayyappan Music Architecture & Source Rules

## 1. Architecture Overview
Sabarimala Yatra Guide follows a clean hybrid layered architecture inside `com.sabarimala.yatraguide`:

- **Models (`model/`)**
  - `MusicCategory.kt`: Six canonical Tamil devotional music categories (`PUSHPAVANAM_KUPPUSAMY`, `KJ_YESUDAS`, `SRIHARI`, `OLD_MOVIE`, `NEW_MOVIE`, `OTHER_DEVOTIONAL`).
  - `SongItem.kt`: Metadata-rich domain model (`SongSourceType`: `ASSET`, `LOCAL_URI`, `YOUTUBE_EMBED`, `LICENSED_STREAM`, `DOWNLOADED_FILE`), singer/album/movie/year fields, YouTube video ID/embed resolvers, and defensive permission sanitization (`sanitizedDownloadPermission()`).
- **Data & Validators (`data/`, `util/`)**
  - `DownloadPermissionValidator.kt`: Strict copyright & licensing guard. Blocks all YouTube URLs/IDs from download, blocks unlicensed streams, and permits downloads only for `LICENSED_STREAM` items with explicit `isDownloadAllowed = true` and a safe HTTPS non-YouTube URL.
  - `LicensedAudioDownloadManager.kt`: Background HTTPS downloader writing atomically to `filesDir/devotional_audio/` with live progress callbacks, duplicate detection, cancellation (`AtomicBoolean`), error retry, and device storage management.
  - `SongLibraryRepository.kt`: Merges offline bundled assets (`assets/songs/catalog.json`), the V2.4 curated catalogue (`assets/songs/ayyappan_catalog_v24.json`), downloaded licensed files (`YatraPreferencesStore`), and user-imported SAF local files. Exposes multi-field search (title, singer, album, movie, year, raga, lyrics) and category/source filtering.
  - `SecurityValidator.kt`: Validates 11-character YouTube video IDs, safe `youtube-nocookie.com/embed/...` / `youtube.com/embed/...` URLs, and blocks YouTube domains from download transport.
- **Playback (`audio/`, `MainActivity.kt`)**
  - `DevotionalPlaybackService.kt`: Android Media3 `MediaSessionService` + audio-only `ExoPlayer` for offline-playable sources (`ASSET`, `LOCAL_URI`, `DOWNLOADED_FILE`) and explicitly permitted direct HTTPS streams, with lock-screen/Bluetooth controls, audio focus, sleep timer, and resume persistence. YouTube tracks are strictly excluded from the Media3 offline queue.
  - Compliant YouTube Embed Modal (`assets/index.html` + `MainActivity.kt`): Streams verified YouTube songs online via official `youtube-nocookie.com/embed/<id>` IFrame inside a foreground modal with network-required detection, external watch fallback, mutual audio exclusion (pauses Media3 when YouTube opens), and lifecycle compliance (`onStop()` pauses the YouTube embed).

## 2. Music Source & Copyright Rules
1. **YouTube Streams (`YOUTUBE_EMBED`)**:
   - Played exclusively via official embedded YouTube playback or the YouTube Watch link.
   - **Never** downloaded, extracted, converted to MP3, cached for offline replay, or played in background via workarounds.
   - No download button is rendered in UI, and `DownloadPermissionValidator` rejects any YouTube ID or host at the native layer.
2. **Offline Audio (`ASSET`, `LOCAL_URI`, `DOWNLOADED_FILE`)**:
   - Supports user-imported audio via Android Storage Access Framework (`OpenMultipleDocuments`) and explicitly permitted/licensed public audio URLs (`LICENSED_STREAM` with `isDownloadAllowed = true`).

## 3. How to Add More Songs to the Catalogue
Edit `app/src/main/assets/songs/ayyappan_catalog_v24.json`:

1. Choose one of the 6 category keys:
   - `pushpavanam_kuppusamy`
   - `kj_yesudas`
   - `srihari`
   - `old_movie`
   - `new_movie`
   - `other_devotional`
2. Verify the YouTube video exists via `https://www.youtube.com/oembed?url=https://www.youtube.com/watch?v=<11-char-id>&format=json`.
3. Append a JSON entry with:
   - `"sourceType": "YOUTUBE_EMBED"`
   - `"youtubeVideoId": "<11-char-id>"`
   - `"uriString": "https://www.youtube.com/watch?v=<11-char-id>"`
   - `"isDownloadAllowed": false`
   - `"titleTa"`, `"titleEn"`, `"singer"`, `"album"`, `"movie"`, `"year"`, `"lyricsTa"`, `"licenseNote"`.
4. Only use `"sourceType": "LICENSED_STREAM"` and `"isDownloadAllowed": true` for direct HTTPS audio files (never YouTube) where redistribution/offline download permission is explicitly verified.
5. Run `./gradlew testDebugUnitTest` (or `V24MusicCatalogAndDownloadTest`) to confirm schema validity and rule compliance.

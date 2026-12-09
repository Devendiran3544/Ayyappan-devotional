# API Integration Report — Sabarimala Yatra Guide (API HUB Services)

## 1. Overview & Backup Checkpoint
- **Project:** Sabarimala Yatra Guide (`com.sabarimala.yatraguide`, `versionCode = 6`, `versionName = "2.4.0"`)
- **API Directory Reference:** `https://github.com/Devendiran3544/API-HUB`
- **Backup Checkpoint Branch:** `backup/v2.4.0-pre-api-hub` created prior to integration.
- **Networking & Persistence Strategy:** Preserved existing `HttpURLConnection` + `ExecutorService` (`networkExecutor`) background pattern and `YatraPreferencesStore` (`KeyValueStorage`) JSON caching without adding third-party networking/database dependencies or breaking existing schemas.

---

## 2. Integrated APIs & Exact Endpoints

### A. Open-Meteo — Pilgrimage Weather Forecast & Advisories (LIVE + CACHED)
- **Status:** Integrated
- **Exact Endpoint:**
  `https://api.open-meteo.com/v1/forecast?latitude=9.4331,9.4139,9.3831,9.4831&longitude=77.0803,77.0689,76.9686,76.8461&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max&forecast_days={days}&timezone=Asia%2FKolkata`
- **Locations Covered:** Sannidhanam (`9.4331, 77.0803`), Pamba (`9.4139, 77.0689`), Nilakkal (`9.3831, 76.9686`), Erumeli (`9.4831, 76.8461`)
- **Authentication Required:** None (free non-commercial API)
- **Implemented Features:**
  - Current temperature, feels-like temperature, humidity, precipitation mm, wind speed, WMO weather condition/icon
  - Configurable forecast horizon (`3`, `5`, `7` days; bounded `1..14`, persisted in `YatraPreferencesStore`)
  - Forecast-derived advisories (heavy rain `>=70%` / `>=25mm`, moderate rain `>=45%` / `>=10mm`, cool mountain night `<=15°C`, windy ridge `>=35 km/h`)
  - Local cache + `lastUpdatedEpochMs` + graceful offline/malformed fallback
- **Source Files:**
  - `app/src/main/java/com/sabarimala/yatraguide/model/WeatherModels.kt`
  - `app/src/main/java/com/sabarimala/yatraguide/data/OpenMeteoWeatherRepository.kt`

### B. OpenStreetMap — Interactive Pilgrimage Corridor Map (LIVE TILES + OFFLINE VECTOR FALLBACK)
- **Status:** Integrated
- **Tile Endpoint:** `https://tile.openstreetmap.org/{z}/{x}/{y}.png` (visible viewport tiles only when active on `#tab-travel` and online; zoom clamped `10..15`)
- **Map Deep-Link Endpoint:** `https://www.openstreetmap.org/?mlat={lat}&mlon={lon}#map={z}/{lat}/{lon}`
- **Authentication Required:** None
- **Implemented Features:**
  - Interactive drag-to-pan & zoom `+`/`-` map centered on Erumeli → Nilakkal → Pamba → Sannidhanam corridor
  - Marker pins with role/elevation details and SVG corridor polyline overlay
  - Automatic offline vector grid fallback when offline or if tiles fail
  - Identifying `User-Agent` suffix (`SabarimalaYatraGuide/2.5`) on WebView and clickable `© OpenStreetMap contributors` attribution
- **Source Files:**
  - `app/src/main/java/com/sabarimala/yatraguide/model/GeoSearchModels.kt`
  - `app/src/main/java/com/sabarimala/yatraguide/util/SecurityValidator.kt`
  - `app/src/main/assets/index.html` (`#osmPilgrimageMapCard`)

### C. OpenStreetMap Nominatim — Location Search & Reverse Geocoding (LIVE + THROTTLED + CACHED)
- **Status:** Integrated
- **Exact Endpoints:**
  - Forward Search: `https://nominatim.openstreetmap.org/search?q={query}&format=jsonv2&limit=5&addressdetails=1&countrycodes=in`
  - Reverse Geocode: `https://nominatim.openstreetmap.org/reverse?lat={lat}&lon={lon}&format=jsonv2&addressdetails=1&zoom=16`
- **Authentication Required:** None (identifying HTTP `User-Agent` mandatory per policy)
- **Implemented Safeguards:**
  - Custom User-Agent: `SabarimalaYatraGuide/2.5 (Android; https://github.com/Devendiran3544/Ayyappan-devotional)`
  - Thread-safe client-side rate limiter (`minIntervalMs = 1100L`) — strictly `<= 1` request/sec, search runs only on explicit submit (no per-keystroke autocomplete)
  - 40-entry LRU JSON cache persisted in `YatraPreferencesStore` (`nominatim_geocode_cache_json`)
  - Offline fallback directory covering primary pilgrimage corridor & nearby rail hubs
- **Source Files:**
  - `app/src/main/java/com/sabarimala/yatraguide/data/NominatimGeocodingRepository.kt`
  - `app/src/main/assets/index.html` (`#nominatimSearchCard`)

### D. Firebase Cloud Messaging (FCM) — Evaluated (OPTIONAL / NOT ADDED)
- **Status:** Evaluated and intentionally left optional (`OPTIONAL_NOT_CONFIGURED_LOCAL_ACTIVE`)
- **Rationale:**
  - All 5 Android notification channels and local notification alerts in `YatraNotificationManager.kt` operate reliably offline without Firebase or paid/server infrastructure.
  - No `google-services.json` or Firebase backend exists in the workspace, and credentials/service-account secrets must never be committed to Git.
- **Configuration Required if Owner Enables FCM Later:**
  1. Create a Firebase project and register Android package `com.sabarimala.yatraguide`.
  2. Download `google-services.json` into `app/` (kept out of public Git or injected in CI secrets).
  3. Add Google Services Gradle plugin + `com.google.firebase:firebase-messaging-ktx` + a `FirebaseMessagingService` subclass routing remote payloads through `YatraNotificationManager`.
  4. Configure server-side topic/token sender using Firebase Admin SDK credentials stored securely outside source control.

---

## 3. Files Created or Modified
- **Created (Main):** `WeatherModels.kt`, `OpenMeteoWeatherRepository.kt`, `GeoSearchModels.kt`, `NominatimGeocodingRepository.kt`
- **Modified (Main):** `YatraPreferencesStore.kt`, `YatraNotificationManager.kt`, `SecurityValidator.kt`, `MainActivity.kt`, `app/src/main/assets/index.html`
- **Created (Tests):** `OpenMeteoWeatherRepositoryTest.kt`, `NominatimGeocodingRepositoryTest.kt`, `ApiHubZeroRegressionTest.kt`
- **Created (Docs):** `API_INTEGRATION_REPORT.md`, `EXISTING_FEATURE_PRESERVATION_REPORT.md`, `API_USAGE_AND_LIMITATIONS.md`, `REGRESSION_TEST_REPORT.md`, `BUILD_AND_APK_REPORT.md`

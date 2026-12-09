# API Usage Policies, Auth & Limitations

## 1. Open-Meteo Forecast API (`https://api.open-meteo.com/v1/forecast`)
- **Authentication:** None required for free non-commercial usage.
- **Usage Limits & Terms:** Free tier permits non-commercial / personal / non-profit applications (up to 10,000 calls/day, 5,000/hour, 600/minute per Open-Meteo terms). Commercial distribution requires a paid Open-Meteo API plan.
- **In-App Mitigations:**
  - Fetches all 4 sites (`sannidhanam`, `pamba`, `nilakkal`, `erumeli`) in a single multi-coordinate HTTPS call instead of 4 separate requests.
  - Caches response in `YatraPreferencesStore` and skips automatic startup refresh when cached data is fresher than 30 minutes.
  - Note: Weather advisories shown under the Open-Meteo card are derived from forecast precipitation/temperature/wind thresholds and do not replace official IMD Kerala or Pathanamthitta District Administration (`sabariportaldcpta.in`) flood/temple advisories.

## 2. OpenStreetMap Tiles (`https://tile.openstreetmap.org/{z}/{x}/{y}.png`)
- **Authentication:** None.
- **Usage Policy & Restrictions:**
  - Mandatory attribution displayed on the map card: `© OpenStreetMap contributors` linking to `https://www.openstreetmap.org/copyright`.
  - Identifying `User-Agent` token appended to `WebView` (`SabarimalaYatraGuide/2.5`).
  - **No bulk tile scraping/pre-downloading:** Tiles load only for the visible viewport when `#tab-travel` is active and online (`zoom 10..15`), relying on WebView's standard HTTP cache.
  - When offline, tiles degrade cleanly to an offline vector corridor overlay without failing or looping requests.

## 3. OpenStreetMap Nominatim (`https://nominatim.openstreetmap.org/search` & `/reverse`)
- **Authentication:** None; descriptive `User-Agent` required (`SabarimalaYatraGuide/2.5 (Android; https://github.com/Devendiran3544/Ayyappan-devotional)`).
- **Usage Policy & Limits:**
  - Strict maximum **1 request per second** enforced client-side (`minIntervalMs = 1100L` lock).
  - No per-keystroke autocomplete or bulk batch geocoding; searches trigger only on explicit user submission.
  - Repeated queries & reverse lookups are served from persistent 40-entry LRU JSON cache (`YatraPreferencesStore`).
  - Only user-supplied search query or map pin coordinates are transmitted — zero personal data, GPS stream, or device identifiers are collected.

## 4. Firebase Cloud Messaging (Optional — Not Configured)
- **Status:** Intentionally excluded from mandatory build dependencies because no `google-services.json`, server push backend, or secrets exist in this repository. Local notification channels continue operating offline natively.

## 5. Booking, Crowd & Darshan Limitations
- Neither Open-Meteo, OpenStreetMap, nor Nominatim provides Sabarimala Virtual Queue slots, real-time crowd density, or darshan wait times. All booking, darshan wait, crowd status, KSRTC bus counts, and checkpoint data remain exclusively powered by the existing Sabari Portal integration (`sabariportaldcpta.in`) and official TDB portal links (`sabarimalaonline.org`).

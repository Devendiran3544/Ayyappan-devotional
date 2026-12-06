# Official Sabari Portal Integration — Version 2.3.0

## Overview
Version 2.3.0 integrates official Pathanamthitta District Administration **Sabari Portal** (`https://sabariportaldcpta.in/`) pilgrim data and services into **Sabarimala Yatra Guide**, while preserving 100% of V2.2 features (Media3 audio player, offline Tamil Calendar & audited Panchangam, notifications, and accessibility themes).

## Integrated Modules
1. **Live Operations Pulse + Offline Cache (`SabariPortalClient.kt`, `SabariPortalParser.kt`, `TrustedUpdatesRepository.kt`):**
   - Fetches `https://sabariportaldcpta.in/index.php` on a dedicated background `ExecutorService` thread via standard `HttpURLConnection` (HTTPS-only, 8s timeouts, 250 KB cap, zero extra dependencies).
   - Defensively extracts Darshan Wait Time, Crowd Status, Sannidhanam Weather / Rain Advisory, Pamba Reservoir Storage Level, Route Flow Checkpoints (`Nilakkal` → `Sannidhanam`), and Portal Notices.
   - Persists verified snapshots in `YatraPreferencesStore` (`sabari_portal_live_cache_json`) with exact timestamp.
   - **Zero Fabrication Guarantee:** Never invents crowd or weather data when offline or if portal HTML changes; falls back honestly to `CACHED_OFFLINE` or `OFFLINE` with a direct link to the portal.
2. **Full Official Pooja Schedule + Live IST Ritual Tracker (`assets/index.html` — Guide Tab):**
   - Complete 13-entry ritual schedule from `poojatiming.php` (Nirmalya Darshanam 3:00 AM through Harivarasanam 10:50 PM & closing 11:00 PM, including Session 1 & 2 Neyyabhishekam, Ashtabhishekam, Ney Thoni, and Pushpabhishekam).
   - Offline IST clock automatically highlights the active ritual (or midday/night sanctum break) and the upcoming pooja.
3. **Forest Route Entry Timings & Advisory (`assets/index.html` — Guide → Routes):**
   - Official checkpoint entry windows from `forest_route_advisory.php` (Valadi→Sathram, Sathram/Pullumedu, Azhuthakkadavu, Mukkuzhy, Urakkuzhi→Sathram Exit) plus no-overnight-stay and Pamba river cleanliness guidance.
4. **District Administration 24x7 Helplines (`assets/index.html` — SOS Tab):**
   - Added official District Control Room (`1077`), Sannidhanam Police (`04735-202014`), Pamba Police (`04735-202016`), Pamba Emergency Health/Ambulance (`04735-203232`), Govt Hospital Pamba (`04735-202025`), Fire Station Pamba (`04735-202030`), KSRTC Nilakkal (`04735-202019` / `04735-203446`), and TDB Accommodation (`04735-202049`), plus 1-tap buttons for the full 512-contact directory and Lost & Found portal.
5. **Transit, Facilities & Service Maps (`assets/index.html` — Travel Tab):**
   - Direct HTTPS action cards (validated through `SecurityValidator.isSafeHttpsUrl`) for KSRTC Live Transit (`ksrtc_transit_live.php`), 2026–27 Train Timetables (`train_timetable.php`), Pilgrim Facilities Map (`infrastructure_map/`), Highway Service Map (`service_maps/servicesmap.php`), and Lost & Found Tracker (`lostfound/`).

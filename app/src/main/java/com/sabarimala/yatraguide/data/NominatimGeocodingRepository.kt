package com.sabarimala.yatraguide.data

import com.sabarimala.yatraguide.model.GeoLookupSource
import com.sabarimala.yatraguide.model.GeoSearchResponse
import com.sabarimala.yatraguide.model.GeoSearchResult
import com.sabarimala.yatraguide.model.OsmPilgrimagePoint
import com.sabarimala.yatraguide.util.SecurityValidator
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

interface NominatimFetcher {
    fun fetchJson(httpsUrl: String): String?
}

class HttpNominatimFetcher(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 10_000,
    private val maxChars: Int = 120_000
) : NominatimFetcher {

    override fun fetchJson(httpsUrl: String): String? {
        if (!SecurityValidator.isSafeHttpsUrl(httpsUrl)) return null
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                // Nominatim Usage Policy mandates an identifying User-Agent
                setRequestProperty("User-Agent", NOMINATIM_USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            val code = conn.responseCode
            if (code !in 200..299) return null
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { reader ->
                val buf = CharArray(4096)
                var read = reader.read(buf)
                while (read != -1 && sb.length < maxChars) {
                    val allowed = minOf(read, maxChars - sb.length)
                    sb.append(buf, 0, allowed)
                    read = reader.read(buf)
                }
            }
            sb.toString()
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    companion object {
        const val NOMINATIM_USER_AGENT =
            "SabarimalaYatraGuide/2.5 (Android; https://github.com/Devendiran3544/Ayyappan-devotional)"
    }
}

/**
 * Policy-compliant OpenStreetMap Nominatim Geocoding & Reverse Geocoding repository.
 * - Explicit identifying User-Agent header
 * - Client-side minimum 1100 ms interval between live network requests (Nominatim 1 req/sec rule)
 * - Persistent JSON LRU cache in YatraPreferencesStore (avoids redundant lookups & works offline)
 * - Offline fallback against verified Sabarimala pilgrimage corridor landmarks
 * - Zero personal user data transmitted
 */
class NominatimGeocodingRepository(
    private val store: YatraPreferencesStore,
    private val fetcher: NominatimFetcher = HttpNominatimFetcher(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val sleeper: (Long) -> Unit = { ms -> Thread.sleep(ms) },
    private val minIntervalMs: Long = 1_100L
) {
    private val lock = Any()
    private var lastNetworkCallMs: Long = 0L

    fun searchLocation(rawQuery: String): GeoSearchResponse {
        val cleanQuery = rawQuery.trim().replace(Regex("\\s+"), " ").take(100)
        if (cleanQuery.length < 2) {
            return GeoSearchResponse(
                ok = false,
                query = cleanQuery,
                source = GeoLookupSource.OFFLINE_PILGRIM_INDEX,
                results = emptyList(),
                statusMessageTa = "குறைந்தது 2 எழுத்துகள் உள்ளிடவும்.",
                statusMessageEn = "Enter at least 2 characters to search a location."
            )
        }

        val cacheKey = "q:${cleanQuery.lowercase(Locale.ROOT)}"
        loadCachedEntry(cacheKey)?.let { cachedList ->
            return GeoSearchResponse(
                ok = true,
                query = cleanQuery,
                source = GeoLookupSource.NOMINATIM_CACHED,
                results = cachedList,
                statusMessageTa = "சேமிக்கப்பட்ட Nominatim தேடல் முடிவுகள் (${cachedList.size}).",
                statusMessageEn = "Showing cached Nominatim results (${cachedList.size})."
            )
        }

        val url = buildSearchUrl(cleanQuery)
        val raw = fetchWithRateLimit(url)
        if (raw != null) {
            val parsed = parseSearchResults(raw)
            if (parsed.isNotEmpty()) {
                saveCachedEntry(cacheKey, parsed)
                return GeoSearchResponse(
                    ok = true,
                    query = cleanQuery,
                    source = GeoLookupSource.NOMINATIM_LIVE,
                    results = parsed,
                    statusMessageTa = "OpenStreetMap Nominatim மூலம் ${parsed.size} இடங்கள் கிடைத்தன.",
                    statusMessageEn = "Found ${parsed.size} location(s) via OpenStreetMap Nominatim."
                )
            }
        }

        val offlineMatches = matchOfflinePilgrimagePoints(cleanQuery)
        if (offlineMatches.isNotEmpty()) {
            return GeoSearchResponse(
                ok = true,
                query = cleanQuery,
                source = GeoLookupSource.OFFLINE_PILGRIM_INDEX,
                results = offlineMatches,
                statusMessageTa = "ஆஃப்லைன் யாத்திரை இடப் பட்டியலில் இருந்து முடிவுகள் (${offlineMatches.size}).",
                statusMessageEn = "Showing offline pilgrimage corridor matches (${offlineMatches.size})."
            )
        }

        return GeoSearchResponse(
            ok = false,
            query = cleanQuery,
            source = GeoLookupSource.NOMINATIM_LIVE,
            results = emptyList(),
            statusMessageTa = "இணையம் இல்லாததால் அல்லது இடம் கிடைக்காததால் முடிவு இல்லை.",
            statusMessageEn = "No matching location found or Nominatim is unreachable offline."
        )
    }

    fun reverseGeocode(latitude: Double, longitude: Double): GeoSearchResponse {
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) {
            return GeoSearchResponse(
                ok = false,
                query = "$latitude,$longitude",
                source = GeoLookupSource.OFFLINE_PILGRIM_INDEX,
                results = emptyList(),
                statusMessageTa = "தவறான ஆயத்தொலைவு (Coordinates).",
                statusMessageEn = "Invalid coordinates."
            )
        }
        val roundedLat = String.format(Locale.US, "%.4f", latitude)
        val roundedLon = String.format(Locale.US, "%.4f", longitude)
        val cacheKey = "rev:$roundedLat,$roundedLon"

        loadCachedEntry(cacheKey)?.let { cachedList ->
            return GeoSearchResponse(
                ok = true,
                query = "$roundedLat, $roundedLon",
                source = GeoLookupSource.NOMINATIM_CACHED,
                results = cachedList,
                statusMessageTa = "சேமிக்கப்பட்ட Nominatim முகவரி விவரம்.",
                statusMessageEn = "Showing cached reverse geocode result."
            )
        }

        val url = buildReverseUrl(latitude, longitude)
        val raw = fetchWithRateLimit(url)
        if (raw != null) {
            val single = parseReverseResult(raw)
            if (single != null) {
                val list = listOf(single)
                saveCachedEntry(cacheKey, list)
                return GeoSearchResponse(
                    ok = true,
                    query = "$roundedLat, $roundedLon",
                    source = GeoLookupSource.NOMINATIM_LIVE,
                    results = list,
                    statusMessageTa = "OpenStreetMap முகவரி கிடைத்தது.",
                    statusMessageEn = "Resolved address via OpenStreetMap Nominatim."
                )
            }
        }

        val nearest = findNearestPilgrimageLandmark(latitude, longitude)
        return GeoSearchResponse(
            ok = nearest != null,
            query = "$roundedLat, $roundedLon",
            source = GeoLookupSource.OFFLINE_PILGRIM_INDEX,
            results = if (nearest != null) listOf(nearest) else emptyList(),
            statusMessageTa = if (nearest != null) "அருகிலுள்ள யாத்திரை இடம் (ஆஃப்லைன்):" else "முகவரி விவரம் கிடைக்கவில்லை.",
            statusMessageEn = if (nearest != null) "Offline nearest pilgrimage landmark:" else "Unable to resolve coordinates offline."
        )
    }

    internal fun buildSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return "https://nominatim.openstreetmap.org/search?q=$encoded&format=jsonv2&limit=5&addressdetails=1&countrycodes=in"
    }

    internal fun buildReverseUrl(lat: Double, lon: Double): String {
        return String.format(
            Locale.US,
            "https://nominatim.openstreetmap.org/reverse?lat=%.6f&lon=%.6f&format=jsonv2&addressdetails=1&zoom=16",
            lat,
            lon
        )
    }

    private fun fetchWithRateLimit(url: String): String? {
        synchronized(lock) {
            val now = clock()
            val elapsed = now - lastNetworkCallMs
            if (lastNetworkCallMs > 0L && elapsed in 0 until minIntervalMs) {
                val waitMs = minIntervalMs - elapsed
                try {
                    sleeper(waitMs)
                } catch (_: InterruptedException) {
                    return null
                }
            }
            lastNetworkCallMs = clock()
            return fetcher.fetchJson(url)
        }
    }

    internal fun parseSearchResults(rawJson: String): List<GeoSearchResult> {
        return try {
            val arr = JSONArray(rawJson.trim())
            val out = mutableListOf<GeoSearchResult>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val lat = obj.optString("lat", "").toDoubleOrNull() ?: obj.optDouble("lat", Double.NaN)
                val lon = obj.optString("lon", "").toDoubleOrNull() ?: obj.optDouble("lon", Double.NaN)
                if (lat.isNaN() || lon.isNaN()) continue
                val displayName = obj.optString("display_name", "")
                if (displayName.isBlank()) continue
                val shortName = obj.optString("name", "").ifBlank {
                    displayName.substringBefore(',').trim()
                }
                val typeLabel = obj.optString("type", obj.optString("category", "place"))
                val placeId = obj.optString("place_id", "$lat,$lon")
                out.add(
                    GeoSearchResult(
                        placeId = placeId,
                        shortName = shortName,
                        displayName = displayName,
                        latitude = lat,
                        longitude = lon,
                        typeLabel = typeLabel,
                        source = GeoLookupSource.NOMINATIM_LIVE,
                        osmUrl = "https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=15/$lat/$lon"
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    internal fun parseReverseResult(rawJson: String): GeoSearchResult? {
        return try {
            val obj = JSONObject(rawJson.trim())
            if (obj.has("error")) return null
            val lat = obj.optString("lat", "").toDoubleOrNull() ?: obj.optDouble("lat", Double.NaN)
            val lon = obj.optString("lon", "").toDoubleOrNull() ?: obj.optDouble("lon", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) return null
            val displayName = obj.optString("display_name", "").ifBlank { return null }
            val shortName = obj.optString("name", "").ifBlank { displayName.substringBefore(',').trim() }
            GeoSearchResult(
                placeId = obj.optString("place_id", "$lat,$lon"),
                shortName = shortName,
                displayName = displayName,
                latitude = lat,
                longitude = lon,
                typeLabel = obj.optString("addresstype", obj.optString("type", "place")),
                source = GeoLookupSource.NOMINATIM_LIVE,
                osmUrl = "https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=16/$lat/$lon"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun matchOfflinePilgrimagePoints(query: String): List<GeoSearchResult> {
        val q = query.lowercase(Locale.ROOT)
        return OsmPilgrimagePoint.OFFLINE_TRANSIT_LANDMARKS.filter { pt ->
            pt.nameEn.lowercase(Locale.ROOT).contains(q) ||
                pt.nameTa.lowercase(Locale.ROOT).contains(q) ||
                pt.id.lowercase(Locale.ROOT).contains(q) ||
                pt.roleEn.lowercase(Locale.ROOT).contains(q)
        }.map { pt ->
            GeoSearchResult(
                placeId = "offline_${pt.id}",
                shortName = pt.nameEn,
                displayName = "${pt.nameEn} (${pt.nameTa}) — ${pt.roleEn}",
                latitude = pt.latitude,
                longitude = pt.longitude,
                typeLabel = "pilgrimage_point",
                source = GeoLookupSource.OFFLINE_PILGRIM_INDEX,
                osmUrl = pt.osmViewUrl
            )
        }
    }

    private fun findNearestPilgrimageLandmark(lat: Double, lon: Double): GeoSearchResult? {
        val nearest = OsmPilgrimagePoint.OFFLINE_TRANSIT_LANDMARKS.minByOrNull { pt ->
            val dLat = pt.latitude - lat
            val dLon = pt.longitude - lon
            dLat * dLat + dLon * dLon
        } ?: return null
        return GeoSearchResult(
            placeId = "offline_${nearest.id}",
            shortName = nearest.nameEn,
            displayName = "${nearest.nameEn} (${nearest.nameTa}) — ${nearest.roleEn}",
            latitude = nearest.latitude,
            longitude = nearest.longitude,
            typeLabel = "nearest_pilgrimage_stop",
            source = GeoLookupSource.OFFLINE_PILGRIM_INDEX,
            osmUrl = nearest.osmViewUrl
        )
    }

    private fun loadCachedEntry(cacheKey: String): List<GeoSearchResult>? {
        val raw = store.getNominatimCacheJson() ?: return null
        return try {
            val root = JSONObject(raw)
            val arr = root.optJSONArray(cacheKey) ?: return null
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { GeoSearchResult.fromJson(it) }?.let {
                        add(it.copy(source = GeoLookupSource.NOMINATIM_CACHED))
                    }
                }
            }.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        }
    }

    private fun saveCachedEntry(cacheKey: String, results: List<GeoSearchResult>) {
        try {
            val root = store.getNominatimCacheJson()?.let {
                runCatching { JSONObject(it) }.getOrNull()
            } ?: JSONObject()
            val arr = JSONArray()
            results.forEach { arr.put(it.copy(source = GeoLookupSource.NOMINATIM_CACHED).toJson()) }
            root.put(cacheKey, arr)
            while (root.length() > MAX_CACHE_ENTRIES) {
                val oldestKey = root.keys().next()
                root.remove(oldestKey)
            }
            store.setNominatimCacheJson(root.toString())
        } catch (_: Exception) {
        }
    }

    companion object {
        const val MAX_CACHE_ENTRIES = 40
    }
}

package com.sabarimala.yatraguide.data

import com.sabarimala.yatraguide.model.AlertCategory
import com.sabarimala.yatraguide.model.AlertSeverity
import com.sabarimala.yatraguide.model.KsrtcBusPulse
import com.sabarimala.yatraguide.model.ParkingZoneStatus
import com.sabarimala.yatraguide.model.RouteCheckpointStatus
import com.sabarimala.yatraguide.model.SabariLiveSnapshot
import com.sabarimala.yatraguide.model.YatraAlert
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Defensive parser for the public Pathanamthitta District Administration Sabari Portal:
 * - https://sabariportaldcpta.in/index.php (Live Operations Pulse, Season Assistance, Weather Forecast, Advisories, Parking)
 * - https://sabariportaldcpta.in/route_map/status.php (Live 9-waypoint crowd/wait/weather/medical + KSRTC Pamba bus flow)
 *
 * Strictly extracts only values explicitly present in the portal payload; never invents or guesses metrics.
 */
object SabariPortalParser {

    const val PORTAL_INDEX_URL = "https://sabariportaldcpta.in/index.php"
    const val PORTAL_ROUTE_STATUS_URL = "https://sabariportaldcpta.in/route_map/status.php"
    const val PORTAL_SOURCE_NAME = "Sabari Portal — Pathanamthitta District Administration"

    private val SCRIPT_STYLE_REGEX = Regex("<(script|style|noscript)[^>]*>[\\s\\S]*?</\\1>", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val MULTI_SPACE_REGEX = Regex("[ \\t\\x0B\\f\\r]+")
    private val MULTI_NEWLINE_REGEX = Regex("\n{2,}")

    // Live HTML structure regexes (sabariportaldcpta.in/index.php)
    private val LIVESYNC_REGEX = Regex(
        "<span[^>]*class=[\"']livesync[\"'][^>]*>([\\s\\S]*?)</span>",
        RegexOption.IGNORE_CASE
    )
    private val PULSE_ROW_REGEX = Regex(
        "<div[^>]*class=[\"']prow[\"'][^>]*>([\\s\\S]*?)</div>",
        RegexOption.IGNORE_CASE
    )
    private val PULSE_LABEL_REGEX = Regex(
        "<span[^>]*class=[\"']l[\"'][^>]*>([\\s\\S]*?)</span>\\s*<span[^>]*class=[\"']r[\"'][^>]*>([\\s\\S]*?)</span>",
        RegexOption.IGNORE_CASE
    )
    private val BOLD_TAG_REGEX = Regex("<b[^>]*>([\\s\\S]*?)</b>", RegexOption.IGNORE_CASE)
    private val SMALL_TAG_REGEX = Regex("<small[^>]*>([\\s\\S]*?)</small>", RegexOption.IGNORE_CASE)

    private val HA_CARD_REGEX = Regex(
        "<div[^>]*class=[\"']ha-card[\"'][^>]*>[\\s\\S]*?<h3>([\\s\\S]*?)</h3>[\\s\\S]*?<div[^>]*class=[\"']ha-big[\"'][^>]*>\\s*([0-9,]+)",
        RegexOption.IGNORE_CASE
    )
    private val FORECAST_JSON_REGEX = Regex("var\\s+D\\s*=\\s*(\\{[\\s\\S]*?\\});")
    private val PHP_ADV_REGEX = Regex("window\\.PHP_ADV\\s*=\\s*(\\[[\\s\\S]*?\\]);")
    private val PHP_ZONES_REGEX = Regex("window\\.PHP_ZONES\\s*=\\s*(\\[[\\s\\S]*?\\]);")

    // Plain-text fallback regexes (backwards compatibility)
    private val WAIT_TIME_REGEX = Regex(
        "(?:darshan\\s*wait(?:ing)?\\s*time|wait(?:ing)?\\s*time|queue\\s*wait)\\s*[:\\-–]?\\s*([~0-9][^\\n|.]{1,40}?(?:min(?:ute)?s?|hrs?|hours?)|free\\s*flow|minimal|normal)",
        RegexOption.IGNORE_CASE
    )
    private val CROWD_STATUS_REGEX = Regex(
        "(?:crowd\\s*(?:status|level)|queue\\s*(?:status|movement)|darshan\\s*status)\\s*[:\\-–]?\\s*(free\\s*flow|normal|moderate|heavy|very\\s*heavy|low|light|manageable|crowded)",
        RegexOption.IGNORE_CASE
    )
    private val WEATHER_TEMP_REGEX = Regex(
        "(?:sannidhanam\\s*weather|weather\\s*(?:at\\s*sannidhanam|status|update)?|temperature)\\s*[:\\-–]?\\s*([^\\n|]{3,55})",
        RegexOption.IGNORE_CASE
    )
    private val TEMP_FALLBACK_REGEX = Regex(
        "(\\d{1,2}(?:\\.\\d)?\\s*°\\s*C(?:\\s*[,\\-/]?\\s*[A-Za-z ]{3,28})?)",
        RegexOption.IGNORE_CASE
    )
    private val RAIN_WARNING_REGEX = Regex(
        "((?:yellow|orange|red)\\s*alert[^\\n.]{0,60}|(?:heavy|moderate|light)\\s*rain(?:fall)?[^\\n.]{0,50}|no\\s*rain\\s*warning)",
        RegexOption.IGNORE_CASE
    )
    private val RESERVOIR_REGEX = Regex(
        "(?:pamba\\s*(?:dam|reservoir)|reservoir\\s*(?:level|storage)?)[^\\n]{0,35}?(\\d{1,3}(?:\\.\\d{1,2})?\\s*%(?:\\s*(?:full|storage|capacity))?|\\d{3,4}(?:\\.\\d{1,2})?\\s*m)",
        RegexOption.IGNORE_CASE
    )
    private val NOTICE_REGEX = Regex(
        "(?:announcement|advisory|alert|notice|important\\s*update)\\s*[:\\-–]\\s*([^\\n]{12,180})",
        RegexOption.IGNORE_CASE
    )

    private val CHECKPOINTS: List<Pair<String, String>> = listOf(
        "Nilakkal" to "நிலக்கல்",
        "Pamba" to "பம்பை",
        "Ganapathi Temple" to "பம்பை கணபதி கோவில்",
        "Neelimala" to "நீலிமலை",
        "Appachimedu" to "அப்பாச்சிமேடு",
        "Marakkoottam" to "மரக்கூட்டம்",
        "Saramkuthi" to "சரம்குத்தி",
        "Nadappanthal" to "நடப்பந்தல்",
        "Sannidhanam" to "சந்நிதானம்"
    )

    private val CHECKPOINT_TA_BY_EN: Map<String, String> = CHECKPOINTS.toMap()

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&deg;", "°")
            .replace("&#176;", "°")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&middot;", "·")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
    }

    private fun cleanInlineHtml(fragment: String): String {
        val noTags = HTML_TAG_REGEX.replace(fragment, " ")
        return MULTI_SPACE_REGEX.replace(decodeHtmlEntities(noTags), " ").trim()
    }

    fun stripHtmlToPlainLines(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        val noScripts = SCRIPT_STYLE_REGEX.replace(rawHtml, "\n")
        val blockBreaks = noScripts
            .replace(Regex("</?(?:div|p|br|li|tr|td|th|h[1-6]|section|article|header|footer)[^>]*>", RegexOption.IGNORE_CASE), "\n")
        val stripped = HTML_TAG_REGEX.replace(blockBreaks, " ")
        val decoded = decodeHtmlEntities(stripped)
        val normalizedLines = decoded.lines()
            .map { MULTI_SPACE_REGEX.replace(it, " ").trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
        return MULTI_NEWLINE_REGEX.replace(normalizedLines, "\n")
    }

    fun parseIndexHtml(
        rawHtml: String,
        fetchedAtEpochMs: Long,
        sourceUrl: String = PORTAL_INDEX_URL
    ): SabariLiveSnapshot? {
        if (rawHtml.isBlank()) return null

        // 1) Structured extraction from Sabari Portal's <aside class="pulse">
        var portalUpdatedLabel: String? = LIVESYNC_REGEX.find(rawHtml)
            ?.groupValues?.getOrNull(1)
            ?.let(::cleanInlineHtml)
            ?.takeIf { it.isNotBlank() }

        var waitTime: String? = null
        var crowdStatus: String? = null
        var weatherSummary: String? = null
        var pambaReservoirLevel: String? = null
        var reservoirStatus: String? = null

        for (rowMatch in PULSE_ROW_REGEX.findAll(rawHtml)) {
            val rowHtml = rowMatch.groupValues[1]
            val lrMatch = PULSE_LABEL_REGEX.find(rowHtml) ?: continue
            val label = cleanInlineHtml(lrMatch.groupValues[1]).lowercase(Locale.ROOT)
            val rightHtml = lrMatch.groupValues[2]
            val boldVal = BOLD_TAG_REGEX.find(rightHtml)?.groupValues?.getOrNull(1)?.let(::cleanInlineHtml).orEmpty()
            val smallVal = SMALL_TAG_REGEX.find(rightHtml)?.groupValues?.getOrNull(1)?.let(::cleanInlineHtml).orEmpty()

            when {
                label.contains("darshan") || label.contains("wait") -> {
                    if (boldVal.isNotBlank()) waitTime = boldVal.take(48)
                    if (smallVal.isNotBlank()) crowdStatus = smallVal.take(36)
                }
                label.contains("weather") -> {
                    val combined = listOf(boldVal, smallVal).filter { it.isNotBlank() }.joinToString(" • ")
                    if (combined.isNotBlank()) weatherSummary = combined.take(80)
                }
                label.contains("reservoir") -> {
                    if (boldVal.isNotBlank()) pambaReservoirLevel = boldVal.take(36)
                    if (smallVal.isNotBlank()) {
                        reservoirStatus = smallVal.removePrefix("Status:").trim().ifBlank { smallVal }.take(32)
                    }
                }
            }
        }

        // 2) Season Assistance counters (Medical Assistance & Vehicle Breakdown Assistance)
        var medicalAssistanceCount: String? = null
        var vehicleAssistanceCount: String? = null
        for (haMatch in HA_CARD_REGEX.findAll(rawHtml)) {
            val title = cleanInlineHtml(haMatch.groupValues[1]).lowercase(Locale.ROOT)
            val count = haMatch.groupValues[2].trim()
            if (count.isNotEmpty()) {
                when {
                    title.contains("medical") -> medicalAssistanceCount = count
                    title.contains("vehicle") || title.contains("break") -> vehicleAssistanceCount = count
                }
            }
        }

        // 3) Embedded Weather Forecast JSON (`var D={...};`)
        var weatherForecastToday: String? = null
        var weatherForecastLevel: String? = null
        var rainWarning: String? = null
        val forecastMatch = FORECAST_JSON_REGEX.find(rawHtml)
        if (forecastMatch != null) {
            try {
                val forecastObj = JSONObject(forecastMatch.groupValues[1])
                val istFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("Asia/Kolkata")
                }
                val todayKey = istFmt.format(Date(fetchedAtEpochMs))
                val chosenKey = when {
                    forecastObj.has(todayKey) -> todayKey
                    forecastObj.keys().hasNext() -> {
                        val keys = mutableListOf<String>()
                        val it = forecastObj.keys()
                        while (it.hasNext()) keys.add(it.next())
                        keys.sorted().firstOrNull { it >= todayKey } ?: keys.sorted().lastOrNull()
                    }
                    else -> null
                }
                if (chosenKey != null) {
                    val dayObj = forecastObj.optJSONObject(chosenKey)
                    if (dayObj != null) {
                        val lvl = dayObj.optString("lvl", "none").trim()
                        val warn = dayObj.optString("warn", "").trim()
                        weatherForecastLevel = lvl
                        val groups = dayObj.optJSONArray("g")
                        val descParts = mutableListOf<String>()
                        if (groups != null) {
                            for (i in 0 until groups.length()) {
                                val gObj = groups.optJSONObject(i) ?: continue
                                val placesArr = gObj.optJSONArray("n")
                                val places = if (placesArr != null) {
                                    (0 until placesArr.length()).mapNotNull { idx ->
                                        placesArr.optString(idx, "").trim().ifEmpty { null }
                                    }.joinToString(", ")
                                } else ""
                                val text = gObj.optString("t", "").trim()
                                if (text.isNotEmpty()) {
                                    descParts.add(if (places.isNotEmpty()) "$places: $text" else text)
                                }
                            }
                        }
                        val prefix = if (warn.isNotEmpty() && !warn.equals("Nil", ignoreCase = true)) {
                            "$chosenKey ($warn)"
                        } else {
                            chosenKey
                        }
                        if (descParts.isNotEmpty()) {
                            weatherForecastToday = "$prefix — ${descParts.joinToString(" | ")}".take(260)
                        } else if (warn.isNotEmpty()) {
                            weatherForecastToday = "$chosenKey: $warn".take(260)
                        }
                        if (warn.isNotEmpty() && !warn.equals("Nil", ignoreCase = true) && !lvl.equals("none", ignoreCase = true)) {
                            rainWarning = warn.take(120)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 4) Embedded Live Official Advisories (`window.PHP_ADV = [...]`)
        val notices = mutableListOf<String>()
        val advMatch = PHP_ADV_REGEX.find(rawHtml)
        if (advMatch != null) {
            try {
                val arr = JSONArray(advMatch.groupValues[1])
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.optString("t", "").trim()
                    val body = item.optString("b", "").trim()
                    val office = item.optString("o", "").trim()
                    val whenStr = item.optString("w", "").trim()
                    val combined = listOfNotNull(
                        title.ifEmpty { null },
                        body.ifEmpty { null },
                        listOf(office, whenStr).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { null }
                    ).joinToString(" — ")
                    if (combined.length >= 8) {
                        notices.add(combined.take(220))
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 5) Embedded Nilakkal Parking Zones (`window.PHP_ZONES = [...]`)
        val parkingZones = mutableListOf<ParkingZoneStatus>()
        val zonesMatch = PHP_ZONES_REGEX.find(rawHtml)
        if (zonesMatch != null) {
            try {
                val arr = JSONArray(zonesMatch.groupValues[1])
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONArray(i) ?: continue
                    if (row.length() < 4) continue
                    val name = row.optString(0, "").trim()
                    val note = row.optString(1, "").trim()
                    val capacity = row.optInt(2, 0)
                    val occupied = row.optInt(3, 0)
                    if (name.isNotEmpty() && capacity > 0) {
                        parkingZones.add(ParkingZoneStatus(name, note, capacity, occupied.coerceIn(0, capacity)))
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 6) Plain-text fallback extraction (handles legacy/simplified HTML layouts cleanly)
        val text = stripHtmlToPlainLines(rawHtml)
        if (text.length < 20 && waitTime == null && weatherSummary == null && pambaReservoirLevel == null) {
            return null
        }

        if (waitTime == null) {
            waitTime = WAIT_TIME_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.take(48)
        }
        if (crowdStatus == null) {
            crowdStatus = CROWD_STATUS_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.take(36)
        }
        if (weatherSummary == null) {
            val weatherRaw = WEATHER_TEMP_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
                ?: TEMP_FALLBACK_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()
            weatherSummary = weatherRaw?.take(64)?.takeIf { it.isNotBlank() }
        }
        if (rainWarning == null) {
            rainWarning = RAIN_WARNING_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.take(80)
        }
        if (pambaReservoirLevel == null) {
            pambaReservoirLevel = RESERVOIR_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()?.take(32)
        }

        val checkpoints = mutableListOf<RouteCheckpointStatus>()
        for ((enName, taName) in CHECKPOINTS) {
            val cpRegex = Regex(
                "\\b$enName\\b[^\\n]{0,20}?(free\\s*flow|normal|smooth|moderate|slow|heavy|crowded|congested|open|closed|clear)",
                RegexOption.IGNORE_CASE
            )
            val m = cpRegex.find(text)
            if (m != null) {
                val st = m.groupValues[1].trim()
                checkpoints.add(RouteCheckpointStatus(nameTa = taName, nameEn = enName, status = st))
            }
        }

        if (notices.isEmpty()) {
            NOTICE_REGEX.findAll(text)
                .map { it.groupValues[1].trim() }
                .filter { it.length >= 12 }
                .distinct()
                .take(5)
                .forEach { notices.add(it) }
        }

        val snapshot = SabariLiveSnapshot(
            fetchedAtEpochMs = fetchedAtEpochMs,
            sourceUrl = sourceUrl,
            crowdStatus = crowdStatus,
            darshanWaitTime = waitTime,
            weatherSummary = weatherSummary,
            rainWarning = rainWarning,
            pambaReservoirLevel = pambaReservoirLevel,
            routeCheckpoints = checkpoints,
            portalNotices = notices.distinct().take(6),
            portalUpdatedLabel = portalUpdatedLabel,
            reservoirStatus = reservoirStatus,
            medicalAssistanceCount = medicalAssistanceCount,
            vehicleAssistanceCount = vehicleAssistanceCount,
            weatherForecastToday = weatherForecastToday,
            weatherForecastLevel = weatherForecastLevel,
            parkingZones = parkingZones
        )
        return if (snapshot.hasAnyLiveMetric()) snapshot else null
    }

    fun parseRouteStatusJson(
        rawJson: String,
        fetchedAtEpochMs: Long,
        sourceUrl: String = PORTAL_ROUTE_STATUS_URL
    ): SabariLiveSnapshot? {
        if (rawJson.isBlank()) return null
        return try {
            val root = JSONObject(rawJson)
            val updatedLabel = root.optString("updated_label", "").trim().ifEmpty { null }

            var crowdStatus: String? = null
            var darshanWaitTime: String? = null
            var sannidhanamWeather: String? = null

            val checkpoints = mutableListOf<RouteCheckpointStatus>()
            val pointsArr = root.optJSONArray("points")
            if (pointsArr != null) {
                for (i in 0 until pointsArr.length()) {
                    val p = pointsArr.optJSONObject(i) ?: continue
                    val id = p.optString("id", "").trim()
                    if (id.isEmpty()) continue
                    val lv = p.optString("lv", "none").trim().lowercase(Locale.ROOT)
                    val wait = p.optString("w", "").trim().takeIf { it.isNotEmpty() && it != "—" && it != "-" }
                    val statusLabel = when (lv) {
                        "free" -> "Free flow"
                        "busy" -> "Busy"
                        "crowded" -> "Crowded"
                        else -> "No live reading"
                    }

                    val wxObj = p.optJSONObject("wx")
                    val wxStr = if (wxObj != null && !wxObj.isNull("temp")) {
                        val temp = wxObj.optInt("temp", Int.MIN_VALUE)
                        val cond = wxObj.optString("cond", "").trim()
                        val rainVal = if (wxObj.isNull("rain")) null else wxObj.optDouble("rain", Double.NaN).takeIf { !it.isNaN() }
                        val parts = mutableListOf<String>()
                        if (temp != Int.MIN_VALUE) parts.add("${temp}°C")
                        if (cond.isNotEmpty()) parts.add(cond)
                        if (rainVal != null) {
                            val rainFormatted = if (rainVal == rainVal.toInt().toDouble()) "${rainVal.toInt()} mm" else "$rainVal mm"
                            parts.add("Rain: $rainFormatted")
                        }
                        parts.joinToString(" · ").ifEmpty { null }
                    } else null

                    val careObj = p.optJSONObject("care")
                    val opCount = if (careObj != null && !careObj.isNull("op")) {
                        careObj.optInt("op", -1).takeIf { it >= 0 }
                    } else null

                    val facParts = mutableListOf<String>()
                    if (!p.isNull("med")) facParts.add("Med: ${p.optInt("med")}")
                    if (!p.isNull("water")) facParts.add("Water: ${p.optInt("water")}")
                    if (!p.isNull("wc")) facParts.add("WC: ${p.optInt("wc")}")
                    val facSummary = facParts.joinToString(" • ").ifEmpty { null }

                    val taName = CHECKPOINT_TA_BY_EN[id] ?: id
                    checkpoints.add(
                        RouteCheckpointStatus(
                            nameTa = taName,
                            nameEn = id,
                            status = statusLabel,
                            waitTime = wait,
                            weatherInfo = wxStr,
                            medicalOpCount = opCount,
                            facilitiesSummary = facSummary
                        )
                    )

                    if (id.equals("Sannidhanam", ignoreCase = true)) {
                        if (lv != "none") crowdStatus = statusLabel
                        if (wait != null) darshanWaitTime = wait
                        if (wxStr != null) sannidhanamWeather = wxStr
                    }
                }
            }

            val busObj = root.optJSONObject("bus")
            val busPulse = if (busObj != null) {
                val dayLabel = busObj.optString("day", "").trim()
                val atLabel = busObj.optString("at", "").trim().ifEmpty { null }
                val hrObj = busObj.optJSONObject("hour")
                val dayTotObj = busObj.optJSONObject("day_total")
                val hrReached = hrObj?.optInt("reached", 0) ?: 0
                val hrReachedP = hrObj?.optInt("reached_p", 0) ?: 0
                val hrLeft = hrObj?.optInt("left", 0) ?: 0
                val dayReached = dayTotObj?.optInt("reached", 0) ?: 0
                val dayReachedP = dayTotObj?.optInt("reached_p", 0) ?: 0
                val dayLeft = dayTotObj?.optInt("left", 0) ?: 0
                val dayLeftP = dayTotObj?.optInt("left_p", 0) ?: 0
                if (dayReached > 0 || hrReached > 0) {
                    KsrtcBusPulse(
                        dayLabel = dayLabel,
                        lastReportAt = atLabel,
                        hourReachedBuses = hrReached,
                        hourReachedPilgrims = hrReachedP,
                        hourLeftBuses = hrLeft,
                        dayReachedBuses = dayReached,
                        dayReachedPilgrims = dayReachedP,
                        dayLeftBuses = dayLeft,
                        dayLeftPilgrims = dayLeftP
                    )
                } else null
            } else null

            val notices = mutableListOf<String>()
            val nArr = root.optJSONArray("notices")
            if (nArr != null) {
                for (i in 0 until nArr.length()) {
                    val s = nArr.optString(i, "").trim()
                    if (s.isNotEmpty()) notices.add(s.take(220))
                }
            }

            val snap = SabariLiveSnapshot(
                fetchedAtEpochMs = fetchedAtEpochMs,
                sourceUrl = sourceUrl,
                crowdStatus = crowdStatus,
                darshanWaitTime = darshanWaitTime,
                weatherSummary = sannidhanamWeather,
                routeCheckpoints = checkpoints,
                portalNotices = notices,
                portalUpdatedLabel = updatedLabel,
                ksrtcBusPulse = busPulse
            )
            if (snap.hasAnyLiveMetric()) snap else null
        } catch (_: Exception) {
            null
        }
    }

    fun mergeLiveSources(
        htmlSnap: SabariLiveSnapshot?,
        routeSnap: SabariLiveSnapshot?,
        fetchedAtEpochMs: Long
    ): SabariLiveSnapshot? {
        if (htmlSnap == null && routeSnap == null) return null
        if (htmlSnap != null && routeSnap == null) return htmlSnap
        if (htmlSnap == null && routeSnap != null) return routeSnap

        val h = htmlSnap!!
        val r = routeSnap!!
        val mergedCheckpoints = if (r.routeCheckpoints.isNotEmpty()) r.routeCheckpoints else h.routeCheckpoints
        val mergedNotices = (r.portalNotices + h.portalNotices).distinct().take(6)

        return SabariLiveSnapshot(
            fetchedAtEpochMs = fetchedAtEpochMs,
            sourceUrl = PORTAL_INDEX_URL,
            crowdStatus = h.crowdStatus ?: r.crowdStatus,
            darshanWaitTime = h.darshanWaitTime ?: r.darshanWaitTime,
            weatherSummary = h.weatherSummary ?: r.weatherSummary,
            rainWarning = h.rainWarning ?: r.rainWarning,
            pambaReservoirLevel = h.pambaReservoirLevel ?: r.pambaReservoirLevel,
            routeCheckpoints = mergedCheckpoints,
            portalNotices = mergedNotices,
            portalUpdatedLabel = r.portalUpdatedLabel ?: h.portalUpdatedLabel,
            reservoirStatus = h.reservoirStatus,
            medicalAssistanceCount = h.medicalAssistanceCount,
            vehicleAssistanceCount = h.vehicleAssistanceCount,
            weatherForecastToday = h.weatherForecastToday,
            weatherForecastLevel = h.weatherForecastLevel,
            ksrtcBusPulse = r.ksrtcBusPulse,
            parkingZones = h.parkingZones
        )
    }

    fun buildAlertsFromSnapshot(snapshot: SabariLiveSnapshot): List<YatraAlert> {
        val out = mutableListOf<YatraAlert>()
        val ts = snapshot.fetchedAtEpochMs

        if (!snapshot.crowdStatus.isNullOrBlank() || !snapshot.darshanWaitTime.isNullOrBlank()) {
            val partsEn = listOfNotNull(
                snapshot.crowdStatus?.let { "Crowd Status: $it" },
                snapshot.darshanWaitTime?.let { "Estimated Wait: $it" },
                snapshot.portalUpdatedLabel?.let { "Portal Sync: $it" }
            ).joinToString(" • ")
            val partsTa = listOfNotNull(
                snapshot.crowdStatus?.let { "கூட்ட நிலை: $it" },
                snapshot.darshanWaitTime?.let { "காத்திருப்பு நேரம்: $it" },
                snapshot.portalUpdatedLabel?.let { "புதுப்பிப்பு: $it" }
            ).joinToString(" • ")
            val lowerCrowd = (snapshot.crowdStatus ?: "").lowercase(Locale.ROOT)
            val isHeavy = lowerCrowd.contains("heavy") || lowerCrowd.contains("crowded")
            out.add(
                YatraAlert(
                    id = "sabari_crowd_$ts",
                    category = AlertCategory.CROWD,
                    severity = if (isHeavy) AlertSeverity.WARNING else AlertSeverity.INFO,
                    titleTa = "சபரிமலை தரிசன வரிசை & கூட்ட நிலை",
                    titleEn = "Sabarimala Darshan Queue & Crowd Pulse",
                    messageTa = partsTa,
                    messageEn = partsEn,
                    sourceName = PORTAL_SOURCE_NAME,
                    sourceUrl = snapshot.sourceUrl,
                    publishedEpochMs = ts
                )
            )
        }

        if (!snapshot.weatherSummary.isNullOrBlank() || !snapshot.rainWarning.isNullOrBlank() || !snapshot.weatherForecastToday.isNullOrBlank()) {
            val weatherEn = listOfNotNull(
                snapshot.weatherSummary,
                snapshot.rainWarning,
                snapshot.weatherForecastToday
            ).joinToString(" • ")
            val lowerWarn = (snapshot.rainWarning ?: "").lowercase(Locale.ROOT)
            val lowerLvl = (snapshot.weatherForecastLevel ?: "").lowercase(Locale.ROOT)
            val sev = when {
                lowerWarn.contains("red") || lowerWarn.contains("orange") || lowerLvl == "warning" -> AlertSeverity.CRITICAL
                lowerWarn.contains("yellow") || lowerWarn.contains("heavy") || lowerLvl == "alert" || lowerLvl == "watch" -> AlertSeverity.WARNING
                else -> AlertSeverity.INFO
            }
            out.add(
                YatraAlert(
                    id = "sabari_weather_$ts",
                    category = AlertCategory.WEATHER,
                    severity = sev,
                    titleTa = "சந்நிதானம் வானிலை & மழை தகவல்",
                    titleEn = "Sannidhanam Weather & Forecast Advisory",
                    messageTa = weatherEn,
                    messageEn = weatherEn,
                    sourceName = PORTAL_SOURCE_NAME,
                    sourceUrl = snapshot.sourceUrl,
                    publishedEpochMs = ts
                )
            )
        }

        val bus = snapshot.ksrtcBusPulse
        if (bus != null) {
            val msgEn = "Today (${bus.dayLabel}): ${bus.dayReachedBuses} KSRTC buses reached Pamba (${bus.dayReachedPilgrims} pilgrims), ${bus.dayLeftBuses} departed. Last hour (${bus.lastReportAt ?: "live"}): ${bus.hourReachedBuses} arrived (${bus.hourReachedPilgrims} pilgrims)."
            val msgTa = "இன்று (${bus.dayLabel}): ${bus.dayReachedBuses} KSRTC பேருந்துகள் பம்பை வந்தடைந்தன (${bus.dayReachedPilgrims} பக்தர்கள்), ${bus.dayLeftBuses} புறப்பட்டன. கடைசி மணி நேரம் (${bus.lastReportAt ?: "நேரடி"}): ${bus.hourReachedBuses} பேருந்துகள் (${bus.hourReachedPilgrims} பக்தர்கள்)."
            out.add(
                YatraAlert(
                    id = "sabari_ksrtc_$ts",
                    category = AlertCategory.TRAVEL,
                    severity = AlertSeverity.INFO,
                    titleTa = "KSRTC பம்பை நேரடி பேருந்து இயக்கம்",
                    titleEn = "KSRTC Live Bus Operations at Pamba",
                    messageTa = msgTa,
                    messageEn = msgEn,
                    sourceName = PORTAL_SOURCE_NAME,
                    sourceUrl = PORTAL_ROUTE_STATUS_URL,
                    publishedEpochMs = ts
                )
            )
        }

        if (!snapshot.pambaReservoirLevel.isNullOrBlank()) {
            val statusSuffix = snapshot.reservoirStatus?.let { " ($it)" } ?: ""
            out.add(
                YatraAlert(
                    id = "sabari_reservoir_$ts",
                    category = AlertCategory.TRAVEL,
                    severity = AlertSeverity.INFO,
                    titleTa = "பம்பை நீர்த்தேக்க அளவு (Pamba Reservoir)",
                    titleEn = "Pamba Reservoir Storage Level",
                    messageTa = "தற்போதைய நீர்மட்டம் / கொள்ளளவு: ${snapshot.pambaReservoirLevel}$statusSuffix",
                    messageEn = "Reported Pamba Reservoir level: ${snapshot.pambaReservoirLevel}$statusSuffix",
                    sourceName = PORTAL_SOURCE_NAME,
                    sourceUrl = snapshot.sourceUrl,
                    publishedEpochMs = ts
                )
            )
        }

        if (snapshot.routeCheckpoints.isNotEmpty()) {
            val summaryEn = snapshot.routeCheckpoints.joinToString(" • ") {
                val w = it.waitTime?.let { wt -> " ($wt)" } ?: ""
                "${it.nameEn}: ${it.status}$w"
            }
            val summaryTa = snapshot.routeCheckpoints.joinToString(" • ") {
                val w = it.waitTime?.let { wt -> " ($wt)" } ?: ""
                "${it.nameTa}: ${it.status}$w"
            }
            out.add(
                YatraAlert(
                    id = "sabari_route_$ts",
                    category = AlertCategory.ROUTE,
                    severity = AlertSeverity.INFO,
                    titleTa = "நிலக்கல் – பம்பை – சந்நிதானம் பாதை நிலை",
                    titleEn = "Nilakkal – Pamba – Sannidhanam Route Flow",
                    messageTa = summaryTa,
                    messageEn = summaryEn,
                    sourceName = PORTAL_SOURCE_NAME,
                    sourceUrl = snapshot.sourceUrl,
                    publishedEpochMs = ts
                )
            )
        }

        snapshot.portalNotices.forEachIndexed { index, notice ->
            out.add(
                YatraAlert(
                    id = "sabari_notice_${ts}_$index",
                    category = AlertCategory.TEMPLE_ANNOUNCEMENT,
                    severity = AlertSeverity.ADVISORY,
                    titleTa = "சபரி போர்டல் அறிவிப்பு",
                    titleEn = "Sabari Portal Announcement",
                    messageTa = notice,
                    messageEn = notice,
                    sourceName = PORTAL_SOURCE_NAME,
                    sourceUrl = snapshot.sourceUrl,
                    publishedEpochMs = ts
                )
            )
        }

        return out
    }
}

package com.sabarimala.yatraguide.model

import org.json.JSONArray
import org.json.JSONObject

enum class AlertCategory(
    val id: String,
    val titleTa: String,
    val titleEn: String,
    val notificationCategory: NotificationCategory
) {
    TEMPLE_ANNOUNCEMENT(
        "temple_announcement",
        "கோவில் அறிவிப்புகள்",
        "Temple Announcements",
        NotificationCategory.IMPORTANT_ANNOUNCEMENTS
    ),
    TEMPLE_TIMING(
        "temple_timing",
        "நடை திறப்பு / அடைப்பு",
        "Opening & Closing",
        NotificationCategory.TEMPLE_UPDATES
    ),
    MANDALA_MAKARAVILAKKU(
        "mandala_makaravilakku",
        "மண்டல / மகரவிளக்கு",
        "Mandala & Makaravilakku",
        NotificationCategory.TEMPLE_UPDATES
    ),
    TRAVEL(
        "travel",
        "பயண எச்சரிக்கை",
        "Travel Alerts",
        NotificationCategory.TRAVEL_UPDATES
    ),
    ROUTE(
        "route",
        "பாதை நிலை",
        "Route Alerts",
        NotificationCategory.TRAVEL_UPDATES
    ),
    WEATHER(
        "weather",
        "வானிலை எச்சரிக்கை",
        "Weather Alerts",
        NotificationCategory.WEATHER_ALERTS
    ),
    CROWD(
        "crowd",
        "கூட்ட நிலை",
        "Crowd Alerts",
        NotificationCategory.TEMPLE_UPDATES
    ),
    EMERGENCY(
        "emergency",
        "அவசர எச்சரிக்கை",
        "Emergency Alerts",
        NotificationCategory.EMERGENCY_NOTIFICATIONS
    );

    companion object {
        fun fromId(id: String?): AlertCategory? = values().firstOrNull { it.id == id }
    }
}

enum class AlertSeverity {
    INFO,
    ADVISORY,
    WARNING,
    CRITICAL
}

enum class FeedAvailability {
    UNAVAILABLE_NO_TRUSTED_SOURCE,
    OFFLINE,
    CACHED_OFFLINE,
    LIVE_VERIFIED
}

data class RouteCheckpointStatus(
    val nameTa: String,
    val nameEn: String,
    val status: String,
    val waitTime: String? = null,
    val weatherInfo: String? = null,
    val medicalOpCount: Int? = null,
    val facilitiesSummary: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("nameTa", nameTa)
        put("nameEn", nameEn)
        put("status", status)
        put("waitTime", waitTime ?: JSONObject.NULL)
        put("weatherInfo", weatherInfo ?: JSONObject.NULL)
        put("medicalOpCount", medicalOpCount ?: JSONObject.NULL)
        put("facilitiesSummary", facilitiesSummary ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject): RouteCheckpointStatus? {
            val nameEn = obj.optString("nameEn", "").trim()
            val status = obj.optString("status", "").trim()
            if (nameEn.isEmpty() || status.isEmpty()) return null
            fun optNullStr(key: String): String? {
                if (obj.isNull(key)) return null
                val v = obj.optString(key, "").trim()
                return v.ifEmpty { null }
            }
            val opCount = if (obj.isNull("medicalOpCount")) null else obj.optInt("medicalOpCount", -1).takeIf { it >= 0 }
            return RouteCheckpointStatus(
                nameTa = obj.optString("nameTa", nameEn),
                nameEn = nameEn,
                status = status,
                waitTime = optNullStr("waitTime"),
                weatherInfo = optNullStr("weatherInfo"),
                medicalOpCount = opCount,
                facilitiesSummary = optNullStr("facilitiesSummary")
            )
        }
    }
}

data class KsrtcBusPulse(
    val dayLabel: String,
    val lastReportAt: String? = null,
    val hourReachedBuses: Int = 0,
    val hourReachedPilgrims: Int = 0,
    val hourLeftBuses: Int = 0,
    val dayReachedBuses: Int = 0,
    val dayReachedPilgrims: Int = 0,
    val dayLeftBuses: Int = 0,
    val dayLeftPilgrims: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("dayLabel", dayLabel)
        put("lastReportAt", lastReportAt ?: JSONObject.NULL)
        put("hourReachedBuses", hourReachedBuses)
        put("hourReachedPilgrims", hourReachedPilgrims)
        put("hourLeftBuses", hourLeftBuses)
        put("dayReachedBuses", dayReachedBuses)
        put("dayReachedPilgrims", dayReachedPilgrims)
        put("dayLeftBuses", dayLeftBuses)
        put("dayLeftPilgrims", dayLeftPilgrims)
    }

    companion object {
        fun fromJson(obj: JSONObject?): KsrtcBusPulse? {
            if (obj == null) return null
            val dayLabel = obj.optString("dayLabel", "").trim()
            val dayReachedBuses = obj.optInt("dayReachedBuses", 0)
            val hourReachedBuses = obj.optInt("hourReachedBuses", 0)
            if (dayLabel.isEmpty() && dayReachedBuses == 0 && hourReachedBuses == 0) return null
            val reportAt = if (obj.isNull("lastReportAt")) null else obj.optString("lastReportAt", "").trim().ifEmpty { null }
            return KsrtcBusPulse(
                dayLabel = dayLabel,
                lastReportAt = reportAt,
                hourReachedBuses = hourReachedBuses,
                hourReachedPilgrims = obj.optInt("hourReachedPilgrims", 0),
                hourLeftBuses = obj.optInt("hourLeftBuses", 0),
                dayReachedBuses = dayReachedBuses,
                dayReachedPilgrims = obj.optInt("dayReachedPilgrims", 0),
                dayLeftBuses = obj.optInt("dayLeftBuses", 0),
                dayLeftPilgrims = obj.optInt("dayLeftPilgrims", 0)
            )
        }
    }
}

data class ParkingZoneStatus(
    val name: String,
    val note: String,
    val capacity: Int,
    val occupied: Int
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("note", note)
        put("capacity", capacity)
        put("occupied", occupied)
    }

    companion object {
        fun fromJson(obj: JSONObject): ParkingZoneStatus? {
            val name = obj.optString("name", "").trim()
            val capacity = obj.optInt("capacity", 0)
            if (name.isEmpty() || capacity <= 0) return null
            return ParkingZoneStatus(
                name = name,
                note = obj.optString("note", "").trim(),
                capacity = capacity,
                occupied = obj.optInt("occupied", 0).coerceIn(0, capacity)
            )
        }
    }
}

/**
 * Structured snapshot parsed defensively from the official Pathanamthitta District Administration
 * Sabari Portal (https://sabariportaldcpta.in/index.php and route_map/status.php).
 * Nullable fields strictly remain null when unavailable—never fabricated.
 */
data class SabariLiveSnapshot(
    val fetchedAtEpochMs: Long,
    val sourceUrl: String,
    val crowdStatus: String? = null,
    val darshanWaitTime: String? = null,
    val weatherSummary: String? = null,
    val rainWarning: String? = null,
    val pambaReservoirLevel: String? = null,
    val routeCheckpoints: List<RouteCheckpointStatus> = emptyList(),
    val portalNotices: List<String> = emptyList(),
    val portalUpdatedLabel: String? = null,
    val reservoirStatus: String? = null,
    val medicalAssistanceCount: String? = null,
    val vehicleAssistanceCount: String? = null,
    val weatherForecastToday: String? = null,
    val weatherForecastLevel: String? = null,
    val ksrtcBusPulse: KsrtcBusPulse? = null,
    val parkingZones: List<ParkingZoneStatus> = emptyList()
) {
    fun hasAnyLiveMetric(): Boolean {
        return !crowdStatus.isNullOrBlank() ||
            !darshanWaitTime.isNullOrBlank() ||
            !weatherSummary.isNullOrBlank() ||
            !rainWarning.isNullOrBlank() ||
            !pambaReservoirLevel.isNullOrBlank() ||
            routeCheckpoints.isNotEmpty() ||
            portalNotices.isNotEmpty() ||
            !medicalAssistanceCount.isNullOrBlank() ||
            !vehicleAssistanceCount.isNullOrBlank() ||
            !weatherForecastToday.isNullOrBlank() ||
            ksrtcBusPulse != null ||
            parkingZones.isNotEmpty()
    }

    fun toJson(): JSONObject {
        val cpArr = JSONArray()
        routeCheckpoints.forEach { cpArr.put(it.toJson()) }
        val noticesArr = JSONArray()
        portalNotices.forEach { noticesArr.put(it) }
        val zonesArr = JSONArray()
        parkingZones.forEach { zonesArr.put(it.toJson()) }
        return JSONObject().apply {
            put("fetchedAtEpochMs", fetchedAtEpochMs)
            put("sourceUrl", sourceUrl)
            put("crowdStatus", crowdStatus ?: JSONObject.NULL)
            put("darshanWaitTime", darshanWaitTime ?: JSONObject.NULL)
            put("weatherSummary", weatherSummary ?: JSONObject.NULL)
            put("rainWarning", rainWarning ?: JSONObject.NULL)
            put("pambaReservoirLevel", pambaReservoirLevel ?: JSONObject.NULL)
            put("routeCheckpoints", cpArr)
            put("portalNotices", noticesArr)
            put("portalUpdatedLabel", portalUpdatedLabel ?: JSONObject.NULL)
            put("reservoirStatus", reservoirStatus ?: JSONObject.NULL)
            put("medicalAssistanceCount", medicalAssistanceCount ?: JSONObject.NULL)
            put("vehicleAssistanceCount", vehicleAssistanceCount ?: JSONObject.NULL)
            put("weatherForecastToday", weatherForecastToday ?: JSONObject.NULL)
            put("weatherForecastLevel", weatherForecastLevel ?: JSONObject.NULL)
            put("ksrtcBusPulse", ksrtcBusPulse?.toJson() ?: JSONObject.NULL)
            put("parkingZones", zonesArr)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): SabariLiveSnapshot? {
            val fetchedAt = obj.optLong("fetchedAtEpochMs", 0L)
            if (fetchedAt <= 0L) return null
            val cps = mutableListOf<RouteCheckpointStatus>()
            val cpArr = obj.optJSONArray("routeCheckpoints")
            if (cpArr != null) {
                for (i in 0 until cpArr.length()) {
                    cpArr.optJSONObject(i)?.let { RouteCheckpointStatus.fromJson(it) }?.let { cps.add(it) }
                }
            }
            val notices = mutableListOf<String>()
            val nArr = obj.optJSONArray("portalNotices")
            if (nArr != null) {
                for (i in 0 until nArr.length()) {
                    val s = nArr.optString(i, "").trim()
                    if (s.isNotEmpty()) notices.add(s)
                }
            }
            val zones = mutableListOf<ParkingZoneStatus>()
            val zArr = obj.optJSONArray("parkingZones")
            if (zArr != null) {
                for (i in 0 until zArr.length()) {
                    zArr.optJSONObject(i)?.let { ParkingZoneStatus.fromJson(it) }?.let { zones.add(it) }
                }
            }
            fun optNullStr(key: String): String? {
                if (obj.isNull(key)) return null
                val v = obj.optString(key, "").trim()
                return v.ifEmpty { null }
            }
            val snap = SabariLiveSnapshot(
                fetchedAtEpochMs = fetchedAt,
                sourceUrl = obj.optString("sourceUrl", "https://sabariportaldcpta.in/index.php"),
                crowdStatus = optNullStr("crowdStatus"),
                darshanWaitTime = optNullStr("darshanWaitTime"),
                weatherSummary = optNullStr("weatherSummary"),
                rainWarning = optNullStr("rainWarning"),
                pambaReservoirLevel = optNullStr("pambaReservoirLevel"),
                routeCheckpoints = cps,
                portalNotices = notices,
                portalUpdatedLabel = optNullStr("portalUpdatedLabel"),
                reservoirStatus = optNullStr("reservoirStatus"),
                medicalAssistanceCount = optNullStr("medicalAssistanceCount"),
                vehicleAssistanceCount = optNullStr("vehicleAssistanceCount"),
                weatherForecastToday = optNullStr("weatherForecastToday"),
                weatherForecastLevel = optNullStr("weatherForecastLevel"),
                ksrtcBusPulse = KsrtcBusPulse.fromJson(obj.optJSONObject("ksrtcBusPulse")),
                parkingZones = zones
            )
            return if (snap.hasAnyLiveMetric()) snap else null
        }
    }
}

data class YatraAlert(
    val id: String,
    val category: AlertCategory,
    val severity: AlertSeverity,
    val titleTa: String,
    val titleEn: String,
    val messageTa: String,
    val messageEn: String,
    val sourceName: String,
    val sourceUrl: String?,
    val publishedEpochMs: Long
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("id", id)
            put("category", category.id)
            put("categoryTitleTa", category.titleTa)
            put("categoryTitleEn", category.titleEn)
            put("severity", severity.name)
            put("titleTa", titleTa)
            put("titleEn", titleEn)
            put("messageTa", messageTa)
            put("messageEn", messageEn)
            put("sourceName", sourceName)
            put("sourceUrl", sourceUrl ?: JSONObject.NULL)
            put("publishedEpochMs", publishedEpochMs)
        }
    }
}

data class TrustedSourceReference(
    val nameTa: String,
    val nameEn: String,
    val roleTa: String,
    val roleEn: String,
    val url: String
) {
    fun toJson(): JSONObject {
        return JSONObject().apply {
            put("nameTa", nameTa)
            put("nameEn", nameEn)
            put("roleTa", roleTa)
            put("roleEn", roleEn)
            put("url", url)
        }
    }
}

data class UpdatesFeedStatus(
    val availability: FeedAvailability,
    val lastCheckedEpochMs: Long,
    val sourceName: String?,
    val statusMessageTa: String,
    val statusMessageEn: String,
    val alerts: List<YatraAlert>,
    val officialReferences: List<TrustedSourceReference>,
    val sabariLiveSnapshot: SabariLiveSnapshot? = null
) {
    fun toJson(): JSONObject {
        val alertsArr = JSONArray()
        alerts.forEach { alertsArr.put(it.toJson()) }
        val refsArr = JSONArray()
        officialReferences.forEach { refsArr.put(it.toJson()) }
        val categoriesArr = JSONArray()
        AlertCategory.values().forEach { cat ->
            categoriesArr.put(JSONObject().apply {
                put("id", cat.id)
                put("titleTa", cat.titleTa)
                put("titleEn", cat.titleEn)
            })
        }
        return JSONObject().apply {
            put("availability", availability.name)
            put("isLiveDataAvailable", availability == FeedAvailability.LIVE_VERIFIED)
            put("isCachedDataAvailable", availability == FeedAvailability.CACHED_OFFLINE)
            put("lastCheckedEpochMs", lastCheckedEpochMs)
            put("sourceName", sourceName ?: JSONObject.NULL)
            put("statusMessageTa", statusMessageTa)
            put("statusMessageEn", statusMessageEn)
            put("alerts", alertsArr)
            put("officialReferences", refsArr)
            put("categories", categoriesArr)
            put("sabariLiveSnapshot", sabariLiveSnapshot?.toJson() ?: JSONObject.NULL)
        }
    }
}

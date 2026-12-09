package com.sabarimala.yatraguide.model

import org.json.JSONArray
import org.json.JSONObject

enum class PilgrimageWeatherSite(
    val id: String,
    val nameTa: String,
    val nameEn: String,
    val latitude: Double,
    val longitude: Double,
    val elevationLabel: String
) {
    SANNIDHANAM(
        id = "sannidhanam",
        nameTa = "சந்நிதானம் (சபரிமலை)",
        nameEn = "Sannidhanam",
        latitude = 9.4331,
        longitude = 77.0803,
        elevationLabel = "468m"
    ),
    PAMBA(
        id = "pamba",
        nameTa = "பம்பை",
        nameEn = "Pamba",
        latitude = 9.4139,
        longitude = 77.0689,
        elevationLabel = "150m"
    ),
    NILAKKAL(
        id = "nilakkal",
        nameTa = "நிலக்கல்",
        nameEn = "Nilakkal",
        latitude = 9.3831,
        longitude = 76.9686,
        elevationLabel = "350m"
    ),
    ERUMELI(
        id = "erumeli",
        nameTa = "எருமேலி",
        nameEn = "Erumeli",
        latitude = 9.4831,
        longitude = 76.8461,
        elevationLabel = "110m"
    );

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("nameTa", nameTa)
        put("nameEn", nameEn)
        put("latitude", latitude)
        put("longitude", longitude)
        put("elevationLabel", elevationLabel)
    }

    companion object {
        fun fromId(id: String?): PilgrimageWeatherSite? =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) }
    }
}

enum class WeatherDataStatus {
    LIVE_OPEN_METEO,
    CACHED_OFFLINE,
    OFFLINE,
    ERROR
}

data class WeatherForecastDay(
    val isoDate: String,
    val weatherCode: Int,
    val tempMaxC: Double,
    val tempMinC: Double,
    val precipitationSumMm: Double,
    val precipProbabilityMaxPct: Int,
    val windSpeedMaxKmh: Double,
    val conditionTa: String,
    val conditionEn: String,
    val icon: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("isoDate", isoDate)
        put("weatherCode", weatherCode)
        put("tempMaxC", tempMaxC)
        put("tempMinC", tempMinC)
        put("precipitationSumMm", precipitationSumMm)
        put("precipProbabilityMaxPct", precipProbabilityMaxPct)
        put("windSpeedMaxKmh", windSpeedMaxKmh)
        put("conditionTa", conditionTa)
        put("conditionEn", conditionEn)
        put("icon", icon)
    }

    companion object {
        fun fromJson(obj: JSONObject): WeatherForecastDay? {
            val date = obj.optString("isoDate", "")
            if (date.isBlank()) return null
            return WeatherForecastDay(
                isoDate = date,
                weatherCode = obj.optInt("weatherCode", 0),
                tempMaxC = obj.optDouble("tempMaxC", 0.0),
                tempMinC = obj.optDouble("tempMinC", 0.0),
                precipitationSumMm = obj.optDouble("precipitationSumMm", 0.0),
                precipProbabilityMaxPct = obj.optInt("precipProbabilityMaxPct", 0),
                windSpeedMaxKmh = obj.optDouble("windSpeedMaxKmh", 0.0),
                conditionTa = obj.optString("conditionTa", ""),
                conditionEn = obj.optString("conditionEn", ""),
                icon = obj.optString("icon", "⛅")
            )
        }
    }
}

data class WeatherAdvisory(
    val siteId: String,
    val siteNameTa: String,
    val siteNameEn: String,
    val severity: AlertSeverity,
    val titleTa: String,
    val titleEn: String,
    val detailTa: String,
    val detailEn: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("siteId", siteId)
        put("siteNameTa", siteNameTa)
        put("siteNameEn", siteNameEn)
        put("severity", severity.name)
        put("titleTa", titleTa)
        put("titleEn", titleEn)
        put("detailTa", detailTa)
        put("detailEn", detailEn)
    }

    companion object {
        fun fromJson(obj: JSONObject): WeatherAdvisory? {
            val siteId = obj.optString("siteId", "")
            if (siteId.isBlank()) return null
            val sev = runCatching {
                AlertSeverity.valueOf(obj.optString("severity", AlertSeverity.ADVISORY.name))
            }.getOrDefault(AlertSeverity.ADVISORY)
            return WeatherAdvisory(
                siteId = siteId,
                siteNameTa = obj.optString("siteNameTa", ""),
                siteNameEn = obj.optString("siteNameEn", ""),
                severity = sev,
                titleTa = obj.optString("titleTa", ""),
                titleEn = obj.optString("titleEn", ""),
                detailTa = obj.optString("detailTa", ""),
                detailEn = obj.optString("detailEn", "")
            )
        }
    }
}

data class LocationWeatherReport(
    val site: PilgrimageWeatherSite,
    val currentTempC: Double,
    val apparentTempC: Double,
    val humidityPct: Int,
    val precipitationMm: Double,
    val windSpeedKmh: Double,
    val weatherCode: Int,
    val conditionTa: String,
    val conditionEn: String,
    val icon: String,
    val dailyForecast: List<WeatherForecastDay>
) {
    fun toJson(): JSONObject {
        val arr = JSONArray()
        dailyForecast.forEach { arr.put(it.toJson()) }
        return JSONObject().apply {
            put("site", site.toJson())
            put("siteId", site.id)
            put("currentTempC", currentTempC)
            put("apparentTempC", apparentTempC)
            put("humidityPct", humidityPct)
            put("precipitationMm", precipitationMm)
            put("windSpeedKmh", windSpeedKmh)
            put("weatherCode", weatherCode)
            put("conditionTa", conditionTa)
            put("conditionEn", conditionEn)
            put("icon", icon)
            put("dailyForecast", arr)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): LocationWeatherReport? {
            val siteId = obj.optString("siteId", obj.optJSONObject("site")?.optString("id", "") ?: "")
            val site = PilgrimageWeatherSite.fromId(siteId) ?: return null
            val arr = obj.optJSONArray("dailyForecast") ?: JSONArray()
            val days = buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { WeatherForecastDay.fromJson(it) }?.let { add(it) }
                }
            }
            return LocationWeatherReport(
                site = site,
                currentTempC = obj.optDouble("currentTempC", 0.0),
                apparentTempC = obj.optDouble("apparentTempC", 0.0),
                humidityPct = obj.optInt("humidityPct", 0),
                precipitationMm = obj.optDouble("precipitationMm", 0.0),
                windSpeedKmh = obj.optDouble("windSpeedKmh", 0.0),
                weatherCode = obj.optInt("weatherCode", 0),
                conditionTa = obj.optString("conditionTa", ""),
                conditionEn = obj.optString("conditionEn", ""),
                icon = obj.optString("icon", "⛅"),
                dailyForecast = days
            )
        }
    }
}

data class WeatherDashboardSnapshot(
    val status: WeatherDataStatus,
    val forecastDays: Int,
    val lastUpdatedEpochMs: Long,
    val statusMessageTa: String,
    val statusMessageEn: String,
    val attributionText: String = "Weather data by Open-Meteo.com (Non-Commercial Free API)",
    val sites: List<LocationWeatherReport> = emptyList(),
    val alerts: List<WeatherAdvisory> = emptyList(),
    val errorDetail: String = ""
) {
    fun toJson(): JSONObject {
        val sitesArr = JSONArray()
        sites.forEach { sitesArr.put(it.toJson()) }
        val alertsArr = JSONArray()
        alerts.forEach { alertsArr.put(it.toJson()) }
        return JSONObject().apply {
            put("status", status.name)
            put("isLive", status == WeatherDataStatus.LIVE_OPEN_METEO)
            put("isCached", status == WeatherDataStatus.CACHED_OFFLINE)
            put("forecastDays", forecastDays)
            put("lastUpdatedEpochMs", lastUpdatedEpochMs)
            put("statusMessageTa", statusMessageTa)
            put("statusMessageEn", statusMessageEn)
            put("attributionText", attributionText)
            put("sites", sitesArr)
            put("alerts", alertsArr)
            put("errorDetail", errorDetail)
        }
    }

    companion object {
        fun fromJson(obj: JSONObject): WeatherDashboardSnapshot? {
            val sitesArr = obj.optJSONArray("sites") ?: return null
            val sites = buildList {
                for (i in 0 until sitesArr.length()) {
                    sitesArr.optJSONObject(i)?.let { LocationWeatherReport.fromJson(it) }?.let { add(it) }
                }
            }
            if (sites.isEmpty()) return null
            val alertsArr = obj.optJSONArray("alerts") ?: JSONArray()
            val alerts = buildList {
                for (i in 0 until alertsArr.length()) {
                    alertsArr.optJSONObject(i)?.let { WeatherAdvisory.fromJson(it) }?.let { add(it) }
                }
            }
            val parsedStatus = runCatching {
                WeatherDataStatus.valueOf(obj.optString("status", WeatherDataStatus.CACHED_OFFLINE.name))
            }.getOrDefault(WeatherDataStatus.CACHED_OFFLINE)
            return WeatherDashboardSnapshot(
                status = parsedStatus,
                forecastDays = obj.optInt("forecastDays", 7).coerceIn(1, 14),
                lastUpdatedEpochMs = obj.optLong("lastUpdatedEpochMs", 0L),
                statusMessageTa = obj.optString("statusMessageTa", ""),
                statusMessageEn = obj.optString("statusMessageEn", ""),
                attributionText = obj.optString("attributionText", "Weather data by Open-Meteo.com (Non-Commercial Free API)"),
                sites = sites,
                alerts = alerts,
                errorDetail = obj.optString("errorDetail", "")
            )
        }
    }
}

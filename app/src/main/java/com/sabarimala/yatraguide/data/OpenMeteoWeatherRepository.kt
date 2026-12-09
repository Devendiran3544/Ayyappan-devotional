package com.sabarimala.yatraguide.data

import com.sabarimala.yatraguide.model.AlertSeverity
import com.sabarimala.yatraguide.model.LocationWeatherReport
import com.sabarimala.yatraguide.model.PilgrimageWeatherSite
import com.sabarimala.yatraguide.model.WeatherAdvisory
import com.sabarimala.yatraguide.model.WeatherDashboardSnapshot
import com.sabarimala.yatraguide.model.WeatherDataStatus
import com.sabarimala.yatraguide.model.WeatherForecastDay
import com.sabarimala.yatraguide.util.SecurityValidator
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

interface OpenMeteoFetcher {
    fun fetchForecastJson(urlString: String): String?
}

class HttpOpenMeteoFetcher(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 10_000,
    private val maxChars: Int = 350_000
) : OpenMeteoFetcher {

    override fun fetchForecastJson(urlString: String): String? {
        if (!SecurityValidator.isSafeHttpsUrl(urlString)) return null
        var lastException: Exception? = null
        repeat(2) { attempt ->
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                val code = conn.responseCode
                if (code in 200..299) {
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
                    return sb.toString()
                }
                if (code in 400..499 && code != 429) {
                    return null
                }
            } catch (ex: Exception) {
                lastException = ex
                if (attempt == 0) {
                    try { Thread.sleep(250L) } catch (_: InterruptedException) { return null }
                }
            } finally {
                conn?.disconnect()
            }
        }
        if (lastException != null) return null
        return null
    }

    companion object {
        const val USER_AGENT = "SabarimalaYatraGuide/2.5 (Android; Non-Commercial)"
    }
}

/**
 * Open-Meteo non-commercial free weather repository covering Sannidhanam, Pamba, Nilakkal & Erumeli.
 * Fetches on background thread, caches locally in YatraPreferencesStore, derives honest threshold-based
 * travel advisories, and falls back gracefully when offline or receiving malformed payloads.
 */
class OpenMeteoWeatherRepository(
    private val store: YatraPreferencesStore,
    private val fetcher: OpenMeteoFetcher = HttpOpenMeteoFetcher(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    fun getConfiguredForecastDays(): Int = store.getWeatherForecastDays()

    fun setConfiguredForecastDays(days: Int): Int {
        store.setWeatherForecastDays(days)
        return store.getWeatherForecastDays()
    }

    fun getCachedOrOfflineWeather(): WeatherDashboardSnapshot {
        val days = store.getWeatherForecastDays()
        val cached = loadCachedSnapshot()
        if (cached != null) {
            return cached.copy(
                status = WeatherDataStatus.CACHED_OFFLINE,
                forecastDays = days,
                statusMessageTa = "சேமிக்கப்பட்ட Open-Meteo வானிலை காட்டப்படுகிறது. புதுப்பிக்க 'வானிலை புதுப்பி' அழுத்தவும்.",
                statusMessageEn = "Showing locally cached Open-Meteo weather. Tap Refresh for live forecast."
            )
        }
        return WeatherDashboardSnapshot(
            status = WeatherDataStatus.OFFLINE,
            forecastDays = days,
            lastUpdatedEpochMs = 0L,
            statusMessageTa = "வானிலை தரவு இன்னும் பதிவிறக்கப்படவில்லை. இணையத்துடன் இணைந்தவுடன் புதுப்பிக்கவும்.",
            statusMessageEn = "No cached Open-Meteo weather data yet. Connect to the internet and tap Refresh.",
            sites = emptyList(),
            alerts = emptyList()
        )
    }

    fun fetchWeather(requestedDays: Int = store.getWeatherForecastDays()): WeatherDashboardSnapshot {
        val safeDays = requestedDays.coerceIn(1, 14)
        store.setWeatherForecastDays(safeDays)
        val url = buildMultiSiteUrl(safeDays)
        val raw = fetcher.fetchForecastJson(url)
        if (raw.isNullOrBlank()) {
            return fallbackWithError(
                safeDays = safeDays,
                errTa = "Open-Meteo வானிலை சேவையை தற்போது அடைய முடியவில்லை.",
                errEn = "Unable to reach Open-Meteo weather service right now.",
                errorDetail = "Network failure or timeout"
            )
        }

        val parsedSites = parseMultiSiteResponse(raw)
        if (parsedSites.isEmpty()) {
            return fallbackWithError(
                safeDays = safeDays,
                errTa = "Open-Meteo வானிலைத் தரவைப் படிக்க முடியவில்லை.",
                errEn = "Received malformed or incomplete weather payload from Open-Meteo.",
                errorDetail = "Malformed JSON response"
            )
        }

        val advisories = evaluateForecastAdvisories(parsedSites)
        val live = WeatherDashboardSnapshot(
            status = WeatherDataStatus.LIVE_OPEN_METEO,
            forecastDays = safeDays,
            lastUpdatedEpochMs = clock(),
            statusMessageTa = "Open-Meteo நேரடி வானிலை • சந்நிதானம், பம்பை, நிலக்கல், எருமேலி ($safeDays நாட்கள்)",
            statusMessageEn = "Live Open-Meteo weather synced for Sannidhanam, Pamba, Nilakkal & Erumeli ($safeDays days).",
            sites = parsedSites,
            alerts = advisories
        )
        store.setWeatherCacheJson(live.toJson().toString())
        return live
    }

    private fun fallbackWithError(
        safeDays: Int,
        errTa: String,
        errEn: String,
        errorDetail: String
    ): WeatherDashboardSnapshot {
        val cached = loadCachedSnapshot()
        if (cached != null) {
            return cached.copy(
                status = WeatherDataStatus.CACHED_OFFLINE,
                forecastDays = safeDays,
                statusMessageTa = "$errTa கடைசி சேமிக்கப்பட்ட வானிலை காட்டப்படுகிறது.",
                statusMessageEn = "$errEn Showing last cached forecast.",
                errorDetail = errorDetail
            )
        }
        return WeatherDashboardSnapshot(
            status = WeatherDataStatus.ERROR,
            forecastDays = safeDays,
            lastUpdatedEpochMs = 0L,
            statusMessageTa = errTa,
            statusMessageEn = errEn,
            sites = emptyList(),
            alerts = emptyList(),
            errorDetail = errorDetail
        )
    }

    private fun loadCachedSnapshot(): WeatherDashboardSnapshot? {
        val raw = store.getWeatherCacheJson() ?: return null
        return try {
            WeatherDashboardSnapshot.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    fun buildMultiSiteUrl(days: Int = 7): String {
        val safeDays = days.coerceIn(1, 14)
        val sites = PilgrimageWeatherSite.entries
        val lats = sites.joinToString(",") { String.format(Locale.US, "%.4f", it.latitude) }
        val lons = sites.joinToString(",") { String.format(Locale.US, "%.4f", it.longitude) }
        return "https://api.open-meteo.com/v1/forecast" +
            "?latitude=$lats" +
            "&longitude=$lons" +
            "&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_sum,precipitation_probability_max,wind_speed_10m_max" +
            "&forecast_days=$safeDays" +
            "&timezone=Asia%2FKolkata"
    }

    internal fun parseMultiSiteResponse(rawJson: String): List<LocationWeatherReport> {
        return try {
            val trimmed = rawJson.trim()
            val locationsArray: JSONArray = when {
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed.startsWith("{") -> {
                    val obj = JSONObject(trimmed)
                    if (obj.has("error") && obj.optBoolean("error", false)) return emptyList()
                    JSONArray().apply { put(obj) }
                }
                else -> return emptyList()
            }

            val allSites = PilgrimageWeatherSite.entries
            val parsed = mutableListOf<LocationWeatherReport>()
            val count = minOf(locationsArray.length(), allSites.size)
            for (idx in 0 until count) {
                val locObj = locationsArray.optJSONObject(idx) ?: continue
                val report = parseSingleLocation(allSites[idx], locObj) ?: continue
                parsed.add(report)
            }
            parsed
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSingleLocation(site: PilgrimageWeatherSite, obj: JSONObject): LocationWeatherReport? {
        val current = obj.optJSONObject("current") ?: return null
        val daily = obj.optJSONObject("daily") ?: return null
        val times = daily.optJSONArray("time") ?: return null
        if (times.length() == 0) return null

        val currentCode = current.optInt("weather_code", 0)
        val currentMeta = describeWmoCode(currentCode)

        val wCodes = daily.optJSONArray("weather_code")
        val maxTemps = daily.optJSONArray("temperature_2m_max")
        val minTemps = daily.optJSONArray("temperature_2m_min")
        val rainSums = daily.optJSONArray("precipitation_sum")
        val rainProbs = daily.optJSONArray("precipitation_probability_max")
        val windMaxes = daily.optJSONArray("wind_speed_10m_max")

        val forecastDays = mutableListOf<WeatherForecastDay>()
        for (i in 0 until times.length()) {
            val isoDate = times.optString(i, "")
            if (isoDate.isBlank()) continue
            val dCode = wCodes?.optInt(i, currentCode) ?: currentCode
            val meta = describeWmoCode(dCode)
            forecastDays.add(
                WeatherForecastDay(
                    isoDate = isoDate,
                    weatherCode = dCode,
                    tempMaxC = maxTemps?.optDouble(i, 0.0) ?: 0.0,
                    tempMinC = minTemps?.optDouble(i, 0.0) ?: 0.0,
                    precipitationSumMm = rainSums?.optDouble(i, 0.0) ?: 0.0,
                    precipProbabilityMaxPct = rainProbs?.optInt(i, 0) ?: 0,
                    windSpeedMaxKmh = windMaxes?.optDouble(i, 0.0) ?: 0.0,
                    conditionTa = meta.ta,
                    conditionEn = meta.en,
                    icon = meta.icon
                )
            )
        }
        if (forecastDays.isEmpty()) return null

        return LocationWeatherReport(
            site = site,
            currentTempC = current.optDouble("temperature_2m", 0.0),
            apparentTempC = current.optDouble("apparent_temperature", current.optDouble("temperature_2m", 0.0)),
            humidityPct = current.optInt("relative_humidity_2m", 0),
            precipitationMm = current.optDouble("precipitation", 0.0),
            windSpeedKmh = current.optDouble("wind_speed_10m", 0.0),
            weatherCode = currentCode,
            conditionTa = currentMeta.ta,
            conditionEn = currentMeta.en,
            icon = currentMeta.icon,
            dailyForecast = forecastDays
        )
    }

    internal fun evaluateForecastAdvisories(sites: List<LocationWeatherReport>): List<WeatherAdvisory> {
        val alerts = mutableListOf<WeatherAdvisory>()
        for (report in sites) {
            val today = report.dailyForecast.firstOrNull() ?: continue
            val site = report.site

            if (today.precipProbabilityMaxPct >= 70 || today.precipitationSumMm >= 25.0 || today.weatherCode >= 95) {
                alerts.add(
                    WeatherAdvisory(
                        siteId = site.id,
                        siteNameTa = site.nameTa,
                        siteNameEn = site.nameEn,
                        severity = AlertSeverity.WARNING,
                        titleTa = "அதிக மழை / இடி எச்சரிக்கை (Open-Meteo)",
                        titleEn = "Heavy Rain / Storm Watch (Open-Meteo Forecast)",
                        detailTa = "${site.nameTa}: இன்று மழை வாய்ப்பு ${today.precipProbabilityMaxPct}% (${String.format(Locale.US, "%.1f", today.precipitationSumMm)} mm). ரெயின்கோட் மற்றும் வழுக்காத காலணிகளுடன் கவனமாகச் செல்லவும்.",
                        detailEn = "${site.nameEn}: ${today.precipProbabilityMaxPct}% rain probability (${String.format(Locale.US, "%.1f", today.precipitationSumMm)} mm) today. Carry rain protection and tread carefully on forest steps."
                    )
                )
            } else if (today.precipProbabilityMaxPct >= 45 || today.precipitationSumMm >= 10.0) {
                alerts.add(
                    WeatherAdvisory(
                        siteId = site.id,
                        siteNameTa = site.nameTa,
                        siteNameEn = site.nameEn,
                        severity = AlertSeverity.ADVISORY,
                        titleTa = "மிதமான மழை வாய்ப்பு (Open-Meteo)",
                        titleEn = "Moderate Rain Chance (Open-Meteo Forecast)",
                        detailTa = "${site.nameTa}: ${today.precipProbabilityMaxPct}% மழை வாய்ப்பு (${String.format(Locale.US, "%.1f", today.precipitationSumMm)} mm). இருமுடி நனையாமல் இருக்க பாதுகாப்பு உறை வைக்கவும்.",
                        detailEn = "${site.nameEn}: ${today.precipProbabilityMaxPct}% chance of rain (${String.format(Locale.US, "%.1f", today.precipitationSumMm)} mm). Keep Irumudi and electronics waterproofed."
                    )
                )
            }

            if (today.tempMinC <= 15.0) {
                alerts.add(
                    WeatherAdvisory(
                        siteId = site.id,
                        siteNameTa = site.nameTa,
                        siteNameEn = site.nameEn,
                        severity = AlertSeverity.ADVISORY,
                        titleTa = "குளிர் இரவு முன்னறிவிப்பு (${String.format(Locale.US, "%.1f", today.tempMinC)}°C)",
                        titleEn = "Cool Night Conditions (${String.format(Locale.US, "%.1f", today.tempMinC)}°C)",
                        detailTa = "${site.nameTa}: இரவு குறைந்தபட்ச வெப்பநிலை ${String.format(Locale.US, "%.1f", today.tempMinC)}°C வரை குறையலாம். கம்பளி / ஸ்வெட்டர் எடுத்துச் செல்லவும்.",
                        detailEn = "${site.nameEn}: Overnight low forecast around ${String.format(Locale.US, "%.1f", today.tempMinC)}°C. Carry warm woollens for night/early-morning trek."
                    )
                )
            }

            if (today.windSpeedMaxKmh >= 35.0) {
                alerts.add(
                    WeatherAdvisory(
                        siteId = site.id,
                        siteNameTa = site.nameTa,
                        siteNameEn = site.nameEn,
                        severity = AlertSeverity.ADVISORY,
                        titleTa = "பலத்த காற்று எச்சரிக்கை (${String.format(Locale.US, "%.0f", today.windSpeedMaxKmh)} km/h)",
                        titleEn = "Windy Ridge Advisory (${String.format(Locale.US, "%.0f", today.windSpeedMaxKmh)} km/h)",
                        detailTa = "${site.nameTa}: காற்றின் வேகம் ${String.format(Locale.US, "%.0f", today.windSpeedMaxKmh)} km/h வரை இருக்கலாம்.",
                        detailEn = "${site.nameEn}: Wind gusts up to ${String.format(Locale.US, "%.0f", today.windSpeedMaxKmh)} km/h forecast."
                    )
                )
            }
        }
        return alerts
    }

    private data class WmoDescriptor(val ta: String, val en: String, val icon: String)

    private fun describeWmoCode(code: Int): WmoDescriptor = when (code) {
        0 -> WmoDescriptor("தெளிவான வானம்", "Clear sky", "☀️")
        1 -> WmoDescriptor("பெரும்பாலும் தெளிவு", "Mainly clear", "🌤️")
        2 -> WmoDescriptor("பகுதி மேகமூட்டம்", "Partly cloudy", "⛅")
        3 -> WmoDescriptor("மேகமூட்டம்", "Overcast", "☁️")
        45, 48 -> WmoDescriptor("பனிமூட்டம்", "Fog / Mist", "🌫️")
        51, 53, 55 -> WmoDescriptor("லேசான தூறல்", "Drizzle", "🌦️")
        61, 63 -> WmoDescriptor("மழை", "Rain", "🌧️")
        65 -> WmoDescriptor("கனமழை", "Heavy rain", "⛈️")
        80, 81, 82 -> WmoDescriptor("மழை பொழிவு", "Rain showers", "🌧️")
        95, 96, 99 -> WmoDescriptor("இடி மின்னலுடன் மழை", "Thunderstorm", "🌩️")
        else -> WmoDescriptor("மலை வானிலை", "Hill weather", "⛅")
    }
}

package com.sabarimala.yatraguide

import com.sabarimala.yatraguide.data.OpenMeteoFetcher
import com.sabarimala.yatraguide.data.OpenMeteoWeatherRepository
import com.sabarimala.yatraguide.data.YatraPreferencesStore
import com.sabarimala.yatraguide.model.AlertSeverity
import com.sabarimala.yatraguide.model.PilgrimageWeatherSite
import com.sabarimala.yatraguide.model.WeatherDataStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OpenMeteoWeatherRepositoryTest {

    private lateinit var store: YatraPreferencesStore

    @Before
    fun setup() {
        store = YatraPreferencesStore(InMemoryKeyValueStorage())
    }

    @Test
    fun parsesFourSitesDerivesAlertsAndCachesForecast() {
        val sampleArrayJson = buildSampleFourSiteJson(
            sannidhanamMin = 13.5,
            sannidhanamRainProb = 80,
            sannidhanamRainSum = 30.2
        )
        val fetcher = object : OpenMeteoFetcher {
            override fun fetchForecastJson(urlString: String): String = sampleArrayJson
        }
        val repo = OpenMeteoWeatherRepository(store, fetcher, clock = { 1_765_000_000_000L })

        assertEquals(3, repo.setConfiguredForecastDays(3))
        val live = repo.fetchWeather(3)

        assertEquals(WeatherDataStatus.LIVE_OPEN_METEO, live.status)
        assertEquals(4, live.sites.size)
        assertEquals(PilgrimageWeatherSite.SANNIDHANAM, live.sites[0].site)
        assertEquals(PilgrimageWeatherSite.PAMBA, live.sites[1].site)
        assertEquals(PilgrimageWeatherSite.NILAKKAL, live.sites[2].site)
        assertEquals(PilgrimageWeatherSite.ERUMELI, live.sites[3].site)
        assertEquals(1_765_000_000_000L, live.lastUpdatedEpochMs)

        // Heavy rain (80% / 30.2mm) + Cool night (13.5 C) alerts derived for Sannidhanam
        assertTrue(live.alerts.any { it.siteId == "sannidhanam" && it.severity == AlertSeverity.WARNING })
        assertTrue(live.alerts.any { it.siteId == "sannidhanam" && it.titleEn.contains("Cool Night") })

        // Verify cached snapshot reloads cleanly offline
        val cached = repo.getCachedOrOfflineWeather()
        assertEquals(WeatherDataStatus.CACHED_OFFLINE, cached.status)
        assertEquals(4, cached.sites.size)
        assertEquals(1_765_000_000_000L, cached.lastUpdatedEpochMs)
    }

    @Test
    fun handlesNetworkFailureMalformedJsonAndOfflineFallbackGracefully() {
        val failingFetcher = object : OpenMeteoFetcher {
            override fun fetchForecastJson(urlString: String): String? = null
        }
        val repoNoCache = OpenMeteoWeatherRepository(store, failingFetcher, clock = { 100L })

        val offline = repoNoCache.getCachedOrOfflineWeather()
        assertEquals(WeatherDataStatus.OFFLINE, offline.status)
        assertTrue(offline.sites.isEmpty())

        val failed = repoNoCache.fetchWeather(5)
        assertEquals(WeatherDataStatus.ERROR, failed.status)
        assertEquals(5, repoNoCache.getConfiguredForecastDays())

        // Malformed payload without cache
        val malformedFetcher = object : OpenMeteoFetcher {
            override fun fetchForecastJson(urlString: String): String = "{not valid json"
        }
        val malformedRepo = OpenMeteoWeatherRepository(store, malformedFetcher, clock = { 200L })
        assertEquals(WeatherDataStatus.ERROR, malformedRepo.fetchWeather(7).status)

        // Seed cache, then fail with network drop -> returns CACHED_OFFLINE
        val goodRepo = OpenMeteoWeatherRepository(
            store,
            object : OpenMeteoFetcher {
                override fun fetchForecastJson(urlString: String): String =
                    buildSampleFourSiteJson(18.0, 20, 1.0)
            },
            clock = { 300L }
        )
        assertEquals(WeatherDataStatus.LIVE_OPEN_METEO, goodRepo.fetchWeather(7).status)

        val degraded = OpenMeteoWeatherRepository(store, failingFetcher, clock = { 400L }).fetchWeather(7)
        assertEquals(WeatherDataStatus.CACHED_OFFLINE, degraded.status)
        assertEquals(4, degraded.sites.size)
        assertEquals(300L, degraded.lastUpdatedEpochMs)
    }

    @Test
    fun forecastDaysClampsWithinOpenMeteoFreeLimits() {
        val repo = OpenMeteoWeatherRepository(store)
        assertEquals(1, repo.setConfiguredForecastDays(0))
        assertEquals(14, repo.setConfiguredForecastDays(30))
        assertTrue(repo.buildMultiSiteUrl(7).contains("forecast_days=7"))
        assertTrue(repo.buildMultiSiteUrl(7).startsWith("https://api.open-meteo.com/v1/forecast"))
    }

    private fun buildSampleFourSiteJson(
        sannidhanamMin: Double,
        sannidhanamRainProb: Int,
        sannidhanamRainSum: Double
    ): String {
        fun single(temp: Double, minTemp: Double, rainProb: Int, rainSum: Double): String = """
            {
              "current": {
                "temperature_2m": $temp,
                "relative_humidity_2m": 62,
                "apparent_temperature": ${temp + 1.0},
                "precipitation": 0.2,
                "weather_code": 3,
                "wind_speed_10m": 12.4
              },
              "daily": {
                "time": ["2026-12-09", "2026-12-10", "2026-12-11"],
                "weather_code": [3, 61, 2],
                "temperature_2m_max": [${temp + 2.0}, ${temp + 1.0}, ${temp + 3.0}],
                "temperature_2m_min": [$minTemp, 19.0, 18.5],
                "precipitation_sum": [$rainSum, 5.2, 0.0],
                "precipitation_probability_max": [$rainProb, 45, 10],
                "wind_speed_10m_max": [16.0, 18.0, 11.0]
              }
            }
        """.trimIndent()
        return "[${single(24.0, sannidhanamMin, sannidhanamRainProb, sannidhanamRainSum)},${single(27.0, 20.0, 30, 1.0)},${single(28.0, 21.0, 20, 0.5)},${single(30.0, 22.0, 15, 0.0)}]"
    }
}

package com.sabarimala.yatraguide

import com.sabarimala.yatraguide.data.HttpNominatimFetcher
import com.sabarimala.yatraguide.data.NominatimFetcher
import com.sabarimala.yatraguide.data.NominatimGeocodingRepository
import com.sabarimala.yatraguide.data.YatraPreferencesStore
import com.sabarimala.yatraguide.model.GeoLookupSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NominatimGeocodingRepositoryTest {

    private lateinit var store: YatraPreferencesStore

    @Before
    fun setup() {
        store = YatraPreferencesStore(InMemoryKeyValueStorage())
    }

    @Test
    fun searchesCachesAndThrottlesNominatimRequests() {
        var now = 10_000L
        var sleepCount = 0
        var lastSleptMs = 0L
        var networkCalls = 0

        val fetcher = object : NominatimFetcher {
            override fun fetchJson(httpsUrl: String): String {
                networkCalls++
                return if (httpsUrl.contains("/reverse?")) {
                    """{"place_id":101,"lat":"9.4139","lon":"77.0689","display_name":"Pamba Ganapathi Temple, Pathanamthitta, Kerala, India","name":"Pamba Ganapathi Temple","addresstype":"place"}"""
                } else {
                    """[{"place_id":202,"lat":"9.4139","lon":"77.0689","display_name":"Pamba, Ranni, Pathanamthitta, Kerala, India","name":"Pamba","type":"village"}]"""
                }
            }
        }

        val repo = NominatimGeocodingRepository(
            store = store,
            fetcher = fetcher,
            clock = { now },
            sleeper = { ms ->
                sleepCount++
                lastSleptMs = ms
                now += ms
            },
            minIntervalMs = 1_100L
        )

        // 1. Live search triggers network + caches
        val res1 = repo.searchLocation("Pamba")
        assertTrue(res1.ok)
        assertEquals(GeoLookupSource.NOMINATIM_LIVE, res1.source)
        assertEquals(1, res1.results.size)
        assertEquals(9.4139, res1.results.first().latitude, 0.0001)
        assertEquals(1, networkCalls)

        // 2. Repeat query hits local cache with 0 network calls
        val resCached = repo.searchLocation("  pamba ")
        assertTrue(resCached.ok)
        assertEquals(GeoLookupSource.NOMINATIM_CACHED, resCached.source)
        assertEquals(1, networkCalls)

        // 3. Reverse geocode 200ms later triggers rate-limit sleep >= 900ms
        now += 200L
        val revRes = repo.reverseGeocode(9.4139, 77.0689)
        assertTrue(revRes.ok)
        assertEquals(GeoLookupSource.NOMINATIM_LIVE, revRes.source)
        assertEquals(1, sleepCount)
        assertEquals(900L, lastSleptMs)
        assertEquals(2, networkCalls)

        // 4. Identifying User-Agent is non-generic per Nominatim policy
        assertTrue(HttpNominatimFetcher.NOMINATIM_USER_AGENT.contains("SabarimalaYatraGuide"))
    }

    @Test
    fun fallsBackToOfflinePilgrimageCorridorOnNetworkOrMalformedError() {
        val repo = NominatimGeocodingRepository(
            store = store,
            fetcher = object : NominatimFetcher {
                override fun fetchJson(httpsUrl: String): String? = null
            }
        )

        val offlineHit = repo.searchLocation("Nilakkal")
        assertTrue(offlineHit.ok)
        assertEquals(GeoLookupSource.OFFLINE_PILGRIM_INDEX, offlineHit.source)
        assertTrue(offlineHit.results.any { it.shortName.contains("Nilakkal") })

        val unknownOffline = repo.searchLocation("NonExistentPlaceXYZ")
        assertFalse(unknownOffline.ok)
        assertTrue(unknownOffline.results.isEmpty())

        val tooShort = repo.searchLocation("a")
        assertFalse(tooShort.ok)

        val badCoords = repo.reverseGeocode(120.0, 77.0)
        assertFalse(badCoords.ok)
    }

    @Test
    fun malformedJsonFallsBackCleanlyWithoutCrash() {
        val repo = NominatimGeocodingRepository(
            store = store,
            fetcher = object : NominatimFetcher {
                override fun fetchJson(httpsUrl: String): String = "{corrupt"
            }
        )

        val fallback = repo.searchLocation("Erumeli")
        assertTrue(fallback.ok)
        assertEquals(GeoLookupSource.OFFLINE_PILGRIM_INDEX, fallback.source)

        val revFallback = repo.reverseGeocode(9.4331, 77.0803)
        assertTrue(revFallback.ok)
        assertEquals(GeoLookupSource.OFFLINE_PILGRIM_INDEX, revFallback.source)
        assertTrue(revFallback.results.first().shortName.contains("Sannidhanam"))
    }
}

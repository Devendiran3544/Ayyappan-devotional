package com.sabarimala.yatraguide

import com.sabarimala.yatraguide.data.SabariPortalFetcher
import com.sabarimala.yatraguide.data.SabariPortalLiveProvider
import com.sabarimala.yatraguide.data.SabariPortalParser
import com.sabarimala.yatraguide.data.TrustedUpdatesRepository
import com.sabarimala.yatraguide.data.YatraPreferencesStore
import com.sabarimala.yatraguide.model.AlertCategory
import com.sabarimala.yatraguide.model.FeedAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SabariPortalParserTest {

    private val samplePortalHtml = """
        <html>
          <head><title>Sabari Portal</title><script>var ignored = "Heavy";</script></head>
          <body>
            <div class="pulse">
              <h3>Crowd Status: Normal</h3>
              <p>Darshan Waiting Time: ~15 mins</p>
              <p>Sannidhanam Weather: 22.5°C, Partly Cloudy</p>
              <p>Yellow Alert for light rainfall in evening</p>
              <p>Pamba Reservoir Storage: 78.4%</p>
            </div>
            <ul class="route">
              <li>Nilakkal - Free Flow</li>
              <li>Pamba - Normal</li>
              <li>Neelimala - Moderate</li>
              <li>Sannidhanam - Normal</li>
            </ul>
            <div class="notice">Important Update: Spot booking is available at Nilakkal, Erumeli and Vandiperiyar Sathram.</div>
          </body>
        </html>
    """.trimIndent()

    @Test
    fun parsesValidSabariPortalHtmlWithoutFabrication() {
        val snap = SabariPortalParser.parseIndexHtml(samplePortalHtml, 1764400000000L)
        assertNotNull(snap)
        snap!!

        assertEquals("Normal", snap.crowdStatus)
        assertEquals("~15 mins", snap.darshanWaitTime)
        assertTrue(snap.weatherSummary!!.contains("22.5°C"))
        assertTrue(snap.rainWarning!!.contains("Yellow Alert"))
        assertEquals("78.4%", snap.pambaReservoirLevel)
        assertEquals(4, snap.routeCheckpoints.size)
        assertEquals(1, snap.portalNotices.size)

        val alerts = SabariPortalParser.buildAlertsFromSnapshot(snap)
        assertTrue(alerts.any { it.category == AlertCategory.CROWD })
        assertTrue(alerts.any { it.category == AlertCategory.WEATHER })
        assertTrue(alerts.any { it.category == AlertCategory.TRAVEL })
        assertTrue(alerts.any { it.category == AlertCategory.ROUTE })
        assertTrue(alerts.any { it.category == AlertCategory.TEMPLE_ANNOUNCEMENT })
    }

    @Test
    fun returnsNullWhenPortalLayoutHasNoRecognizableMetrics() {
        val changedHtml = "<html><body><h1>Maintenance Page</h1><p>Please check back later.</p></body></html>"
        assertNull(SabariPortalParser.parseIndexHtml(changedHtml, 1764400000000L))
        assertNull(SabariPortalParser.parseIndexHtml("", 1764400000000L))
    }

    @Test
    fun liveProviderCachesVerifiedSnapshotAndFallsBackHonestlyOffline() {
        val store = YatraPreferencesStore(InMemoryKeyValueStorage())
        var onlineHtml: String? = samplePortalHtml
        val fetcher = object : SabariPortalFetcher {
            override fun fetchIndexHtml(): String? = onlineHtml
        }
        val provider = SabariPortalLiveProvider(store, fetcher, clock = { 1764400000000L })
        val repo = TrustedUpdatesRepository(provider)

        // Initially no cache -> OFFLINE, zero fabricated alerts
        val initial = repo.getCachedOrDefaultUpdates()
        assertEquals(FeedAvailability.OFFLINE, initial.availability)
        assertTrue(initial.alerts.isEmpty())

        // Live fetch succeeds -> LIVE_VERIFIED and persisted to cache
        val live = repo.getUpdates()
        assertEquals(FeedAvailability.LIVE_VERIFIED, live.availability)
        assertNotNull(live.sabariLiveSnapshot)
        assertTrue(live.alerts.isNotEmpty())

        // Go offline -> returns CACHED_OFFLINE with last verified snapshot
        onlineHtml = null
        val offlineFallback = repo.getUpdates()
        assertEquals(FeedAvailability.CACHED_OFFLINE, offlineFallback.availability)
        assertNotNull(offlineFallback.sabariLiveSnapshot)
        assertEquals("Normal", offlineFallback.sabariLiveSnapshot?.crowdStatus)
    }

    @Test
    fun parsesRealSabariPortalHtmlAndRouteStatusJsonAndMergesCleanly() {
        val realHtml = """
            <html><body>
              <aside class="pulse" aria-label="Live operations pulse">
                <header><span><i></i>Sabarimala Live Operations Pulse</span><span class="livesync">Updated 8:17 PM</span></header>
                <div class="prow"><span class="l"><span data-i="user"></span>Darshan Wait Time</span><span class="r"><b>5 Mins</b><small>Normal</small></span></div>
                <div class="prow"><span class="l"><span data-i="sun"></span>Sannidhanam Weather</span><span class="r"><b>30°C</b><small>Fog · Rain: 0 mm</small></span></div>
                <div class="prow"><span class="l"><span data-i="drop"></span>Pamba Reservoir</span><span class="r"><b>29% Live Storage</b><small>Status: Normal</small></span></div>
              </aside>
              <div class="ha-card">
                <div class="ha-top"><div><h3>Medical Assistance</h3></div></div>
                <div class="ha-big">40,667<small>pilgrims assisted in the 2026-27 season, so far</small></div>
              </div>
              <div class="ha-card">
                <div class="ha-top"><div><h3>Vehicle Break Down Assistance</h3></div></div>
                <div class="ha-big">676<small>vehicles assisted in the 2026-27 season, so far</small></div>
              </div>
              <script>
                var D={"2026-11-29":{"lvl":"none","warn":"Nil","g":[{"n":["Sannidhanam","Pampa","Nilakkal"],"t":"Partly cloudy sky"}]}};
                window.PHP_ZONES = [["Zone A","Main Parking",500,120]];
                window.PHP_ADV = [{"css":"warn","t":"Rain Advisory","b":"Carry raincoat on trek","o":"DDMA","w":"Today"}];
              </script>
            </body></html>
        """.trimIndent()

        val realRouteJson = """
            {
              "mode": "live",
              "updated_label": "29 Nov 2026, 8:17 PM",
              "bus": {
                "day": "29 Nov 2026",
                "at": "29 Nov 2026, 6:00 PM",
                "hour": {"reached": 16, "reached_p": 1990, "left": 11},
                "day_total": {"reached": 252, "reached_p": 41192, "left": 242, "left_p": 49579}
              },
              "notices": ["Special KSRTC shuttle frequency increased"],
              "points": [
                {"id": "Nilakkal", "lv": "none", "w": "—", "care": {"op": 300}, "wx": {"temp": 26, "cond": "Fog", "rain": 0}, "med": 0, "water": 28, "wc": 6},
                {"id": "Pamba", "lv": "free", "w": "5 min", "care": {"op": 622}, "wx": {"temp": 26, "cond": "Fog", "rain": 0}, "med": 16, "water": 22, "wc": 12},
                {"id": "Sannidhanam", "lv": "free", "w": "5 min", "care": {"op": 2037}, "wx": {"temp": 30, "cond": "Fog", "rain": null}, "med": 3, "water": 9, "wc": 4}
              ]
            }
        """.trimIndent()

        val store = YatraPreferencesStore(InMemoryKeyValueStorage())
        val fetcher = object : SabariPortalFetcher {
            override fun fetchIndexHtml(): String = realHtml
            override fun fetchRouteStatusJson(): String = realRouteJson
        }
        val repo = TrustedUpdatesRepository(SabariPortalLiveProvider(store, fetcher, clock = { 1795963000000L }))
        val status = repo.getUpdates()
        assertEquals(FeedAvailability.LIVE_VERIFIED, status.availability)
        val snap = status.sabariLiveSnapshot!!
        assertEquals("5 Mins", snap.darshanWaitTime)
        assertEquals("Normal", snap.crowdStatus)
        assertEquals("30°C • Fog · Rain: 0 mm", snap.weatherSummary)
        assertEquals("29% Live Storage", snap.pambaReservoirLevel)
        assertEquals("Normal", snap.reservoirStatus)
        assertEquals("40,667", snap.medicalAssistanceCount)
        assertEquals("676", snap.vehicleAssistanceCount)
        assertEquals("29 Nov 2026, 8:17 PM", snap.portalUpdatedLabel)
        assertEquals(3, snap.routeCheckpoints.size)
        assertEquals("Free flow", snap.routeCheckpoints[1].status)
        assertEquals(622, snap.routeCheckpoints[1].medicalOpCount)
        assertEquals(252, snap.ksrtcBusPulse?.dayReachedBuses)
        assertEquals(41192, snap.ksrtcBusPulse?.dayReachedPilgrims)
        assertEquals(1, snap.parkingZones.size)
        assertTrue(snap.portalNotices.size >= 2)

        // Verify cached round-trip serialization preserves all fields
        val cached = repo.getCachedOrDefaultUpdates().sabariLiveSnapshot!!
        assertEquals("40,667", cached.medicalAssistanceCount)
        assertEquals(252, cached.ksrtcBusPulse?.dayReachedBuses)
        assertEquals(1, cached.parkingZones.size)
    }
}

package com.sabarimala.yatraguide

import com.sabarimala.yatraguide.data.YatraPreferencesStore
import com.sabarimala.yatraguide.model.NotificationCategory
import com.sabarimala.yatraguide.util.SecurityValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ApiHubZeroRegressionTest {

    @Test
    fun preservesAllExistingUiAndAddsApiHubModulesCleanly() {
        val html = resolveProjectFile("app/src/main/assets/index.html").readText(Charsets.UTF_8)

        // Existing V2.4 / V2.3 tabs & controls preserved
        listOf(
            "id=\"tab-songs\"",
            "id=\"tab-calendar\"",
            "id=\"tab-guide\"",
            "id=\"tab-travel\"",
            "id=\"tab-updates\"",
            "id=\"tab-help\"",
            "id=\"chantBtn\"",
            "id=\"saranamChantAudio\"",
            "id=\"guideLivePulseCard\"",
            "id=\"guideFeaturedMusicCard\"",
            "id=\"youtubePlayerModal\"",
            "id=\"songDetailModal\"",
            "id=\"japaBtn\""
        ).forEach { marker ->
            assertTrue("Missing existing UI marker: $marker", html.contains(marker))
        }

        // New API HUB modules added cleanly with proper attribution
        assertTrue(html.contains("id=\"osmPilgrimageMapCard\""))
        assertTrue(html.contains("id=\"nominatimSearchCard\""))
        assertTrue(html.contains("id=\"pilgrimageWeatherCard\""))
        assertTrue(html.contains("© OpenStreetMap contributors"))
        assertTrue(html.contains("Open-Meteo"))
        assertTrue(html.contains("window.onNativeWeatherUpdate"))
        assertTrue(html.contains("window.onNativeGeoSearchResult"))
    }

    @Test
    fun preferencesSchemaRemainsBackwardCompatibleAcrossUpgrades() {
        val storage = InMemoryKeyValueStorage()
        // Simulate pre-existing V2.4 stored preferences
        storage.putString("user_language", "ta")
        storage.putInt("user_japa_count", 54)
        storage.putString("panchangam_location_id", "erumeli")
        storage.putBoolean("notif_cat_weather_alerts", false)

        val store = YatraPreferencesStore(storage)
        assertEquals("ta", store.getLanguage())
        assertEquals(54, store.getJapaCount())
        assertEquals("erumeli", store.getPanchangamLocationId())
        assertFalse(store.isNotificationCategoryEnabled(NotificationCategory.WEATHER_ALERTS))

        // New API HUB keys coexist without mutating existing preferences
        store.setWeatherForecastDays(5)
        store.setWeatherCacheJson("{\"status\":\"CACHED_OFFLINE\"}")
        store.setNominatimCacheJson("{\"q:pamba\":[]}")

        assertEquals(5, store.getWeatherForecastDays())
        assertEquals(54, store.getJapaCount())
        assertEquals("erumeli", store.getPanchangamLocationId())
    }

    @Test
    fun osmUrlsArePermittedInSafeMapsBridgeWhileUntrustedHostsStayBlocked() {
        assertTrue(SecurityValidator.isSafeMapsUrl("https://www.openstreetmap.org/?mlat=9.4139&mlon=77.0689#map=15/9.4139/77.0689"))
        assertTrue(SecurityValidator.isSafeMapsUrl("https://www.google.com/maps/dir/?api=1&destination=Pamba"))
        assertFalse(SecurityValidator.isSafeMapsUrl("https://untrusted-redirect.example/maps"))
    }

    private fun resolveProjectFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val parent = File("..", relativePath)
        if (parent.exists()) return parent
        return File("E:/SabarimalaYatraGuide", relativePath)
    }
}

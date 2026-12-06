package com.sabarimala.yatraguide

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V24UiContractTest {

    @Test
    fun indexHtmlExposesV24MusicUiHomeSectionAndYouTubeComplianceHooks() {
        val html = resolveProjectFile("app/src/main/assets/index.html").readText(Charsets.UTF_8)

        // Navigation & Home Featured Music section
        assertTrue(html.contains("id=\"nav-songs\""))
        assertTrue(html.contains("id=\"guideFeaturedMusicCard\""))
        assertTrue(html.contains("function renderGuideFeaturedMusic()"))

        // Music hub search, 6 categories filter bar, modals
        assertTrue(html.contains("id=\"songSearchInput\""))
        assertTrue(html.contains("id=\"categoryFilterBar\""))
        assertTrue(html.contains("id=\"sourceFilterBar\""))
        assertTrue(html.contains("id=\"youtubePlayerModal\""))
        assertTrue(html.contains("id=\"songDetailModal\""))

        // YouTube compliant embed & lifecycle pause hook
        assertTrue(html.contains("window.onNativePauseYouTubeEmbed"))
        assertTrue(html.contains("window.onNativeOpenYouTubeSong"))
        assertTrue(html.contains("window.onNativeDownloadProgress"))

        // Existing Saranam topbar chant & Sabari Portal features preserved
        assertTrue(html.contains("id=\"chantBtn\""))
        assertTrue(html.contains("id=\"saranamChantAudio\""))
        assertTrue(html.contains("id=\"guideLivePulseCard\""))

        // Verify download button gating check never enables downloads on YouTube items
        assertTrue(html.contains("!s.isYouTube && s.isDownloadAllowed && s.sourceType === 'LICENSED_STREAM'"))
        assertFalse(html.contains("youtube-dl"))
    }

    private fun resolveProjectFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val parent = File("..", relativePath)
        if (parent.exists()) return parent
        return File("E:/SabarimalaYatraGuide", relativePath)
    }
}

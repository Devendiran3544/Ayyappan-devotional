package com.sabarimala.yatraguide

import com.sabarimala.yatraguide.data.AudioDownloadTransport
import com.sabarimala.yatraguide.data.BundledSongAssetProvider
import com.sabarimala.yatraguide.data.DownloadPermissionValidator
import com.sabarimala.yatraguide.data.DownloadProgress
import com.sabarimala.yatraguide.data.DownloadState
import com.sabarimala.yatraguide.data.LicensedAudioDownloadManager
import com.sabarimala.yatraguide.data.SongLibraryRepository
import com.sabarimala.yatraguide.data.YatraPreferencesStore
import com.sabarimala.yatraguide.model.MusicCategory
import com.sabarimala.yatraguide.model.SongItem
import com.sabarimala.yatraguide.model.SongSourceType
import com.sabarimala.yatraguide.util.SecurityValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class V24MusicCatalogAndDownloadTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var store: YatraPreferencesStore
    private lateinit var v24CatalogJson: String
    private lateinit var repository: SongLibraryRepository

    @Before
    fun setup() {
        store = YatraPreferencesStore(InMemoryKeyValueStorage())
        val catalogFile = resolveProjectFile("app/src/main/assets/songs/ayyappan_catalog_v24.json")
        v24CatalogJson = catalogFile.readText(Charsets.UTF_8)

        val provider = object : BundledSongAssetProvider {
            override fun listSongFileNames(): List<String> = listOf("01_swamiye_saranam_108.wav", "saranam.mp3")
            override fun readCatalogJson(): String = """
                [{"id":"01_swamiye_saranam_108.wav","fileName":"01_swamiye_saranam_108.wav","titleTa":"சுவாமியே சரணம்","titleEn":"Swamiye Saranam","artist":"Chorus","raga":"Madhyamavati","durationMs":33500}]
            """.trimIndent()
            override fun readV24CatalogJson(): String = v24CatalogJson
        }
        repository = SongLibraryRepository(provider, store)
    }

    @Test
    fun v24CatalogCoversAllSixCategoriesAndEnforcesYouTubeRules() {
        val catalogSongs = repository.getV24CatalogSongs()
        assertTrue("Expected rich V2.4 catalog", catalogSongs.size >= 20)

        MusicCategory.entries.forEach { category ->
            val inCategory = catalogSongs.filter { it.category == category }
            assertTrue("Category ${category.key} must have at least 2 tracks", inCategory.size >= 2)
        }

        val ytSongs = catalogSongs.filter { it.isYouTube }
        assertTrue(ytSongs.size >= 18)
        ytSongs.forEach { song ->
            assertTrue("Invalid YT ID for ${song.id}", SecurityValidator.isValidYouTubeVideoId(song.youtubeVideoId))
            assertFalse("YouTube track ${song.id} must NEVER allow download", song.isDownloadAllowed)
            assertFalse("Validator must block YT download for ${song.id}", DownloadPermissionValidator.canDownload(song))
            assertFalse("Media3 offline queue must exclude YT track ${song.id}", repository.getOfflinePlayableSongs().any { it.id == song.id })
        }
    }

    @Test
    fun searchAndFiltersMatchSingerAlbumMovieYearAndSource() {
        val bySinger = repository.searchSongs("Pushpavanam Kuppusamy")
        assertTrue(bySinger.size >= 3)

        val byMovie = repository.searchSongs("Malikappuram")
        assertTrue(byMovie.size >= 3)

        val byYear = repository.searchSongs("1975")
        assertTrue(byYear.any { it.category == MusicCategory.OLD_MOVIE || it.category == MusicCategory.KJ_YESUDAS })

        val srihariOnly = repository.filterSongs(categoryKey = "srihari")
        assertTrue(srihariOnly.isNotEmpty())
        assertTrue(srihariOnly.all { it.category == MusicCategory.SRIHARI })

        val downloadableOnly = repository.filterSongs(sourceFilter = "downloadable")
        assertTrue(downloadableOnly.isNotEmpty())
        assertTrue(downloadableOnly.none { it.isYouTube })
        assertTrue(downloadableOnly.all { it.isDownloadAllowed })
    }

    @Test
    fun downloadPermissionValidatorRejectsYouTubeAndUnlicensedUrls() {
        val spoofedYoutube = SongItem(
            id = "spoof_yt",
            titleTa = "YouTube",
            titleEn = "YouTube",
            subtitleTa = "",
            subtitleEn = "",
            artist = "Artist",
            raga = "",
            lyricsTa = "",
            sourceType = SongSourceType.LICENSED_STREAM,
            uriString = "https://www.youtube.com/watch?v=XoW6E2Adj78",
            isDownloadAllowed = true,
            streamUrl = "https://www.youtube.com/watch?v=XoW6E2Adj78"
        )
        val ytCheck = DownloadPermissionValidator.check(spoofedYoutube)
        assertFalse(ytCheck.allowed)
        assertEquals("YOUTUBE_DOWNLOAD_FORBIDDEN", ytCheck.reasonCode)

        val unlicensed = SongItem(
            id = "unlic_stream",
            titleTa = "Stream",
            titleEn = "Stream",
            subtitleTa = "",
            subtitleEn = "",
            artist = "Artist",
            raga = "",
            lyricsTa = "",
            sourceType = SongSourceType.LICENSED_STREAM,
            uriString = "https://example.org/chant.mp3",
            streamUrl = "https://example.org/chant.mp3",
            isDownloadAllowed = false
        )
        val unlicCheck = DownloadPermissionValidator.check(unlicensed)
        assertFalse(unlicCheck.allowed)
        assertEquals("LICENSE_NOT_PERMITTED", unlicCheck.reasonCode)

        val validLicensed = unlicensed.copy(id = "valid_lic", isDownloadAllowed = true)
        assertTrue(DownloadPermissionValidator.canDownload(validLicensed))
    }

    @Test
    fun downloadManagerHandlesProgressDuplicatesRetryCancelAndDeletion() {
        val downloadDir = tempFolder.newFolder("devotional_audio")
        var shouldFail = false
        val samplePayload = ByteArray(16 * 1024) { 0x42 }
        var transportCalls = 0

        val mockTransport = object : AudioDownloadTransport {
            override fun openStream(httpsUrl: String): Pair<InputStream, Long> {
                transportCalls++
                if (shouldFail) throw IOException("Simulated network drop")
                return ByteArrayInputStream(samplePayload) to samplePayload.size.toLong()
            }
        }

        val manager = LicensedAudioDownloadManager(
            downloadDir = downloadDir,
            store = store,
            transport = mockTransport,
            executor = Executors.newSingleThreadExecutor()
        )

        val licensedSong = SongItem(
            id = "lic_sabari_saranam_mp3",
            titleTa = "சரணம் ஐயப்பா",
            titleEn = "Saranam Ayyappa MP3",
            subtitleTa = "Official",
            subtitleEn = "Official",
            artist = "Sabari Portal",
            raga = "Chant",
            lyricsTa = "",
            sourceType = SongSourceType.LICENSED_STREAM,
            uriString = "https://sabariportaldcpta.in/audio/saranam.mp3",
            streamUrl = "https://sabariportaldcpta.in/audio/saranam.mp3",
            isDownloadAllowed = true
        )

        // 1. Failure then Retry
        shouldFail = true
        val failed = manager.executeDownloadBlocking(licensedSong)
        assertEquals(DownloadState.FAILED, failed.state)
        assertTrue(failed.canRetry)

        shouldFail = false
        val updates = mutableListOf<DownloadProgress>()
        val completed = manager.executeDownloadBlocking(licensedSong) { updates.add(it) }
        assertEquals(DownloadState.COMPLETED, completed.state)
        assertEquals(100, completed.percent)
        assertEquals(1, manager.getStorageSummary().fileCount)
        assertTrue(updates.any { it.state == DownloadState.DOWNLOADING })

        // 2. Duplicate detection (should not re-call transport)
        val callsBeforeDup = transportCalls
        val dupResult = manager.startDownload(licensedSong)
        assertEquals(DownloadState.COMPLETED, dupResult.state)
        assertTrue(dupResult.duplicateDetected)
        assertEquals(callsBeforeDup, transportCalls)

        // 3. Repository automatically marks song offline-playable
        val refreshed = repository.getSongById("lic_sabari_saranam_mp3")!!
        assertEquals(SongSourceType.DOWNLOADED_FILE, refreshed.sourceType)
        assertTrue(refreshed.isOfflinePlayable)

        // 4. Cancellation test on another licensed track
        val preCancelled = AtomicBoolean(true)
        val cancelled = manager.executeDownloadBlocking(
            licensedSong.copy(id = "lic_cancel_test"),
            cancelFlag = preCancelled
        )
        assertEquals(DownloadState.CANCELLED, cancelled.state)

        // 5. Storage deletion
        assertTrue(manager.deleteDownloadedSong("lic_sabari_saranam_mp3"))
        assertEquals(0, manager.getStorageSummary().fileCount)
        assertTrue(store.getDownloadedSongs().isEmpty())

        manager.shutdown()
    }

    private fun resolveProjectFile(relativePath: String): File {
        val direct = File(relativePath)
        if (direct.exists()) return direct
        val parent = File("..", relativePath)
        if (parent.exists()) return parent
        return File("E:/SabarimalaYatraGuide", relativePath)
    }
}

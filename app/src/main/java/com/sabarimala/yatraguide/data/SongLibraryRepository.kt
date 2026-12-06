package com.sabarimala.yatraguide.data

import android.content.Context
import com.sabarimala.yatraguide.model.MusicCategory
import com.sabarimala.yatraguide.model.Playlist
import com.sabarimala.yatraguide.model.SongItem
import com.sabarimala.yatraguide.model.SongSourceType
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

interface BundledSongAssetProvider {
    fun listSongFileNames(): List<String>
    fun readCatalogJson(): String?
    fun readV24CatalogJson(): String? = null
}

class AndroidAssetSongProvider(private val context: Context) : BundledSongAssetProvider {
    override fun listSongFileNames(): List<String> {
        return try {
            (context.assets.list("songs") ?: emptyArray())
                .filter { isSupportedAudioFile(it) }
                .sorted()
        } catch (_: Exception) {
            emptyList()
        }
    }

    override fun readCatalogJson(): String? {
        return try {
            context.assets.open("songs/catalog.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    override fun readV24CatalogJson(): String? {
        return try {
            context.assets.open("songs/ayyappan_catalog_v24.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf(".wav", ".mp3", ".ogg", ".m4a", ".flac", ".aac")

        fun isSupportedAudioFile(fileName: String): Boolean {
            val lower = fileName.lowercase(Locale.ROOT)
            return SUPPORTED_EXTENSIONS.any { lower.endsWith(it) }
        }
    }
}

class SongLibraryRepository(
    private val assetProvider: BundledSongAssetProvider,
    private val store: YatraPreferencesStore
) {

    constructor(context: Context, store: YatraPreferencesStore) : this(
        AndroidAssetSongProvider(context.applicationContext),
        store
    )

    fun getBundledSongs(): List<SongItem> {
        val metadataByFile = parseCatalogMetadata(assetProvider.readCatalogJson())
        val discoveredFiles = assetProvider.listSongFileNames()
        val result = mutableListOf<SongItem>()

        // Preserve catalog order first for known songs
        val addedFiles = mutableSetOf<String>()
        for ((fileName, meta) in metadataByFile) {
            if (discoveredFiles.isEmpty() || discoveredFiles.contains(fileName)) {
                result.add(meta)
                addedFiles.add(fileName)
            }
        }

        // Auto-discover any future Ayyappan devotional audio files dropped into assets/songs/
        for (fileName in discoveredFiles) {
            if (addedFiles.contains(fileName)) continue
            val cleanTitle = fileName
                .substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
                .ifEmpty { fileName }
            result.add(
                SongItem(
                    id = fileName,
                    titleTa = cleanTitle,
                    titleEn = cleanTitle,
                    subtitleTa = "சேர்க்கப்பட்ட பக்திப் பாடல் • ஆஃப்லைன்",
                    subtitleEn = "Bundled Devotional Track • Offline",
                    artist = "Sabarimala Devotional",
                    raga = "",
                    lyricsTa = "",
                    sourceType = SongSourceType.ASSET,
                    uriString = "asset:///songs/$fileName",
                    durationMs = 0L,
                    isBundled = true,
                    addedAt = 0L
                )
            )
        }
        return result
    }

    fun getV24CatalogSongs(): List<SongItem> {
        val raw = assetProvider.readV24CatalogJson() ?: return emptyList()
        val downloadedById = store.getDownloadedSongs().associateBy { it.id }
        return parseV24Catalog(raw).map { item ->
            val downloaded = downloadedById[item.id]
            if (downloaded != null && downloaded.localFilePath.isNotBlank()) {
                item.copy(
                    sourceType = SongSourceType.DOWNLOADED_FILE,
                    uriString = downloaded.localFilePath,
                    localFilePath = downloaded.localFilePath,
                    addedAt = downloaded.addedAt
                )
            } else {
                item
            }
        }
    }

    fun getDownloadedSongs(): List<SongItem> = store.getDownloadedSongs()

    fun getAllSongs(): List<SongItem> {
        val bundled = getBundledSongs()
        val v24Catalog = getV24CatalogSongs()
        val existingIds = (bundled.map { it.id } + v24Catalog.map { it.id }).toHashSet()
        val standaloneDownloaded = store.getDownloadedSongs().filterNot { existingIds.contains(it.id) }
        return bundled + v24Catalog + standaloneDownloaded + store.getLocalSongs()
    }

    fun getOfflinePlayableSongs(): List<SongItem> {
        return getAllSongs().filter { it.isOfflinePlayable }
    }

    fun getSongsByCategory(category: MusicCategory): List<SongItem> {
        return getAllSongs().filter { it.category == category }
    }

    fun getSongById(songId: String): SongItem? {
        return getAllSongs().firstOrNull { it.id == songId }
    }

    fun searchSongs(query: String): List<SongItem> {
        val q = query.trim().lowercase(Locale.ROOT)
        val all = getAllSongs()
        if (q.isEmpty()) return all
        return all.filter { song ->
            song.titleTa.lowercase(Locale.ROOT).contains(q) ||
                song.titleEn.lowercase(Locale.ROOT).contains(q) ||
                song.subtitleTa.lowercase(Locale.ROOT).contains(q) ||
                song.subtitleEn.lowercase(Locale.ROOT).contains(q) ||
                song.artist.lowercase(Locale.ROOT).contains(q) ||
                song.resolvedSinger().lowercase(Locale.ROOT).contains(q) ||
                song.album.lowercase(Locale.ROOT).contains(q) ||
                song.movie.lowercase(Locale.ROOT).contains(q) ||
                (song.year > 0 && song.year.toString().contains(q)) ||
                song.raga.lowercase(Locale.ROOT).contains(q) ||
                song.lyricsTa.lowercase(Locale.ROOT).contains(q) ||
                song.category.titleEn.lowercase(Locale.ROOT).contains(q) ||
                song.category.titleTa.lowercase(Locale.ROOT).contains(q)
        }
    }

    fun filterSongs(
        query: String = "",
        categoryKey: String? = null,
        sourceFilter: String? = null
    ): List<SongItem> {
        var list = if (query.isBlank()) getAllSongs() else searchSongs(query)
        if (!categoryKey.isNullOrBlank() && categoryKey != "all") {
            val cat = MusicCategory.fromKey(categoryKey)
            list = list.filter { it.category == cat }
        }
        when (sourceFilter?.lowercase(Locale.ROOT)) {
            "offline" -> list = list.filter { it.isOfflinePlayable }
            "youtube" -> list = list.filter { it.isYouTube }
            "downloaded" -> list = list.filter { it.sourceType == SongSourceType.DOWNLOADED_FILE }
            "local" -> list = list.filter { it.sourceType == SongSourceType.LOCAL_URI }
            "downloadable" -> list = list.filter { DownloadPermissionValidator.canDownload(it) }
        }
        return list
    }

    fun getFavoriteSongs(): List<SongItem> {
        val favIds = store.getFavorites()
        return getAllSongs().filter { favIds.contains(it.id) }
    }

    fun getRecentlyPlayedSongs(): List<SongItem> {
        val byId = getAllSongs().associateBy { it.id }
        return store.getRecentlyPlayed().mapNotNull { byId[it] }
    }

    fun getSongsForPlaylist(playlistId: String): List<SongItem> {
        val playlist = store.getPlaylists().firstOrNull { it.id == playlistId } ?: return emptyList()
        val byId = getAllSongs().associateBy { it.id }
        return playlist.songIds.mapNotNull { byId[it] }
    }

    fun addLocalAudio(displayName: String, contentUri: String, durationMs: Long = 0L): SongItem {
        val cleanTitle = displayName
            .substringBeforeLast('.')
            .replace('_', ' ')
            .trim()
            .ifEmpty { "Devotional Audio" }
        val now = System.currentTimeMillis()
        val id = "local_${now}_${contentUri.hashCode()}"
        val item = SongItem(
            id = id,
            titleTa = cleanTitle,
            titleEn = cleanTitle,
            subtitleTa = "உங்கள் போனிலிருந்து சேர்க்கப்பட்ட பாடல் • ஆஃப்லைன்",
            subtitleEn = "Local Device Audio • Offline",
            artist = "My Devotional Library",
            raga = "",
            lyricsTa = "",
            sourceType = SongSourceType.LOCAL_URI,
            uriString = contentUri,
            durationMs = durationMs,
            isBundled = false,
            addedAt = now
        )
        store.addLocalSong(item)
        return item
    }

    fun buildLibrarySnapshotJson(): JSONObject {
        val allSongs = getAllSongs()
        val favorites = store.getFavorites()
        val recentIds = store.getRecentlyPlayed()
        val playlists: List<Playlist> = store.getPlaylists()
        val downloadedIds = store.getDownloadedSongs().map { it.id }

        val songsArr = JSONArray()
        allSongs.forEach { songsArr.put(it.toJson(isFavorite = favorites.contains(it.id))) }

        val categoriesArr = JSONArray()
        MusicCategory.entries.forEach { cat ->
            val count = allSongs.count { it.category == cat }
            categoriesArr.put(JSONObject().apply {
                put("key", cat.key)
                put("titleTa", cat.titleTa)
                put("titleEn", cat.titleEn)
                put("accentHex", cat.accentHex)
                put("count", count)
            })
        }

        val favArr = JSONArray()
        favorites.forEach { favArr.put(it) }

        val recentArr = JSONArray()
        recentIds.forEach { recentArr.put(it) }

        val plArr = JSONArray()
        playlists.forEach { plArr.put(it.toJson()) }

        val dlArr = JSONArray()
        downloadedIds.forEach { dlArr.put(it) }

        return JSONObject().apply {
            put("songs", songsArr)
            put("categories", categoriesArr)
            put("favorites", favArr)
            put("recentlyPlayed", recentArr)
            put("playlists", plArr)
            put("downloadedIds", dlArr)
        }
    }

    private fun parseV24Catalog(catalogJson: String): List<SongItem> {
        return try {
            val arr = JSONArray(catalogJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val item = SongItem.fromJson(obj)
                    add(item)
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseCatalogMetadata(catalogJson: String?): LinkedHashMap<String, SongItem> {
        val map = LinkedHashMap<String, SongItem>()
        if (catalogJson.isNullOrBlank()) return map
        try {
            val arr = JSONArray(catalogJson)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fileName = obj.optString("fileName", "").trim()
                if (fileName.isEmpty()) continue
                val id = obj.optString("id", fileName).trim().ifEmpty { fileName }
                val artistName = obj.optString("artist", "Sabarimala Devotional")
                map[fileName] = SongItem(
                    id = id,
                    titleTa = obj.optString("titleTa", fileName),
                    titleEn = obj.optString("titleEn", fileName),
                    subtitleTa = obj.optString("subtitleTa", ""),
                    subtitleEn = obj.optString("subtitleEn", ""),
                    artist = artistName,
                    raga = obj.optString("raga", ""),
                    lyricsTa = obj.optString("lyricsTa", ""),
                    sourceType = SongSourceType.ASSET,
                    uriString = "asset:///songs/$fileName",
                    durationMs = obj.optLong("durationMs", 0L),
                    isBundled = true,
                    addedAt = 0L,
                    category = MusicCategory.fromKey(obj.optString("category", "other_devotional")),
                    singer = obj.optString("singer", artistName),
                    album = obj.optString("album", "Sabarimala Offline Chants"),
                    licenseNote = "Bundled offline audio asset"
                )
            }
        } catch (_: Exception) {
        }
        return map
    }
}

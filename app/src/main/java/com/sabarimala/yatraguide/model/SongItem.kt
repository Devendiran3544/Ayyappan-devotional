package com.sabarimala.yatraguide.model

import com.sabarimala.yatraguide.util.SecurityValidator
import org.json.JSONObject

enum class SongSourceType {
    ASSET,
    LOCAL_URI,
    YOUTUBE_EMBED,
    LICENSED_STREAM,
    DOWNLOADED_FILE
}

data class SongItem(
    val id: String,
    val titleTa: String,
    val titleEn: String,
    val subtitleTa: String,
    val subtitleEn: String,
    val artist: String,
    val raga: String,
    val lyricsTa: String,
    val sourceType: SongSourceType,
    val uriString: String,
    val durationMs: Long = 0L,
    val isBundled: Boolean = true,
    val addedAt: Long = 0L,
    val category: MusicCategory = MusicCategory.OTHER_DEVOTIONAL,
    val singer: String = artist,
    val album: String = "",
    val movie: String = "",
    val year: Int = 0,
    val thumbnailUrl: String = "",
    val youtubeVideoId: String = "",
    val isDownloadAllowed: Boolean = false,
    val licenseNote: String = "",
    val localFilePath: String = "",
    val streamUrl: String = ""
) {
    val isYouTube: Boolean
        get() = sourceType == SongSourceType.YOUTUBE_EMBED

    val isOfflinePlayable: Boolean
        get() = sourceType == SongSourceType.ASSET ||
            sourceType == SongSourceType.LOCAL_URI ||
            sourceType == SongSourceType.DOWNLOADED_FILE ||
            localFilePath.isNotBlank()

    fun resolvedSinger(): String = singer.ifBlank { artist }

    fun resolvedYouTubeVideoId(): String {
        if (SecurityValidator.isValidYouTubeVideoId(youtubeVideoId)) {
            return youtubeVideoId.trim()
        }
        return SecurityValidator.extractYouTubeVideoId(uriString) ?: ""
    }

    fun resolvedYouTubeWatchUrl(): String {
        val vid = resolvedYouTubeVideoId()
        return if (vid.isNotEmpty()) "https://www.youtube.com/watch?v=$vid" else ""
    }

    fun resolvedYouTubeEmbedUrl(): String {
        val vid = resolvedYouTubeVideoId()
        return if (vid.isNotEmpty()) {
            "https://www.youtube-nocookie.com/embed/$vid?rel=0&modestbranding=1&playsinline=1&enablejsapi=1"
        } else {
            ""
        }
    }

    fun resolvedThumbnailUrl(): String {
        if (SecurityValidator.isSafeHttpsUrl(thumbnailUrl)) {
            return thumbnailUrl
        }
        val vid = resolvedYouTubeVideoId()
        return if (vid.isNotEmpty()) "https://i.ytimg.com/vi/$vid/hqdefault.jpg" else ""
    }

    fun resolvedPlayableOfflineUri(): String {
        return when {
            localFilePath.isNotBlank() -> localFilePath
            sourceType == SongSourceType.ASSET ||
                sourceType == SongSourceType.LOCAL_URI ||
                sourceType == SongSourceType.DOWNLOADED_FILE -> uriString
            else -> ""
        }
    }

    fun resolvedDownloadCandidateUrl(): String {
        if (isYouTube || resolvedYouTubeVideoId().isNotEmpty()) return ""
        return when {
            SecurityValidator.isSafeHttpsUrl(streamUrl) -> streamUrl
            sourceType == SongSourceType.LICENSED_STREAM && SecurityValidator.isSafeHttpsUrl(uriString) -> uriString
            else -> ""
        }
    }

    fun sanitizedDownloadPermission(): Boolean {
        if (isYouTube || resolvedYouTubeVideoId().isNotEmpty()) return false
        if (SecurityValidator.isYouTubeUrl(uriString) || SecurityValidator.isYouTubeUrl(streamUrl)) return false
        return isDownloadAllowed && sourceType == SongSourceType.LICENSED_STREAM
    }

    fun toJson(isFavorite: Boolean = false): JSONObject = JSONObject().apply {
        put("id", id)
        put("titleTa", titleTa)
        put("titleEn", titleEn)
        put("subtitleTa", subtitleTa)
        put("subtitleEn", subtitleEn)
        put("artist", artist)
        put("singer", resolvedSinger())
        put("raga", raga)
        put("lyricsTa", lyricsTa)
        put("sourceType", sourceType.name)
        put("uriString", uriString)
        put("durationMs", durationMs)
        put("isBundled", isBundled)
        put("isFavorite", isFavorite)
        put("addedAt", addedAt)
        put("category", category.key)
        put("categoryTitleTa", category.titleTa)
        put("categoryTitleEn", category.titleEn)
        put("album", album)
        put("movie", movie)
        put("year", year)
        put("thumbnailUrl", resolvedThumbnailUrl())
        put("youtubeVideoId", resolvedYouTubeVideoId())
        put("youtubeWatchUrl", resolvedYouTubeWatchUrl())
        put("youtubeEmbedUrl", resolvedYouTubeEmbedUrl())
        put("isYouTube", isYouTube)
        put("isOfflinePlayable", isOfflinePlayable)
        put("isDownloadAllowed", sanitizedDownloadPermission())
        put("licenseNote", licenseNote)
        put("localFilePath", localFilePath)
        put("streamUrl", streamUrl)
    }

    companion object {
        fun fromJson(obj: JSONObject): SongItem {
            val parsedSourceType = runCatching {
                SongSourceType.valueOf(obj.optString("sourceType", SongSourceType.ASSET.name))
            }.getOrDefault(SongSourceType.ASSET)

            val artistVal = obj.optString("artist", obj.optString("singer", "Devotional"))
            val singerVal = obj.optString("singer", artistVal).ifBlank { artistVal }
            val youtubeIdVal = obj.optString("youtubeVideoId", "")
            val uriVal = obj.optString("uriString", "")
            val streamVal = obj.optString("streamUrl", "")
            val rawDownloadAllowed = obj.optBoolean("isDownloadAllowed", false)
            val safeDownloadAllowed = rawDownloadAllowed &&
                parsedSourceType == SongSourceType.LICENSED_STREAM &&
                youtubeIdVal.isBlank() &&
                !SecurityValidator.isYouTubeUrl(uriVal) &&
                !SecurityValidator.isYouTubeUrl(streamVal)

            return SongItem(
                id = obj.getString("id"),
                titleTa = obj.optString("titleTa", "ஐயப்பன் பாடல்"),
                titleEn = obj.optString("titleEn", "Ayyappan Song"),
                subtitleTa = obj.optString("subtitleTa", ""),
                subtitleEn = obj.optString("subtitleEn", ""),
                artist = artistVal,
                raga = obj.optString("raga", ""),
                lyricsTa = obj.optString("lyricsTa", ""),
                sourceType = parsedSourceType,
                uriString = uriVal,
                durationMs = obj.optLong("durationMs", 0L),
                isBundled = obj.optBoolean("isBundled", parsedSourceType == SongSourceType.ASSET),
                addedAt = obj.optLong("addedAt", 0L),
                category = MusicCategory.fromKey(obj.optString("category", "")),
                singer = singerVal,
                album = obj.optString("album", ""),
                movie = obj.optString("movie", ""),
                year = obj.optInt("year", 0),
                thumbnailUrl = obj.optString("thumbnailUrl", ""),
                youtubeVideoId = youtubeIdVal,
                isDownloadAllowed = safeDownloadAllowed,
                licenseNote = obj.optString("licenseNote", ""),
                localFilePath = obj.optString("localFilePath", ""),
                streamUrl = streamVal
            )
        }
    }
}

package com.sabarimala.yatraguide.util

import java.net.URI
import java.util.Locale

object SecurityValidator {

    private val ALLOWED_MAPS_HOSTS = setOf(
        "www.google.com",
        "google.com",
        "maps.google.com",
        "maps.app.goo.gl",
        "www.openstreetmap.org",
        "openstreetmap.org"
    )

    private val ALLOWED_YOUTUBE_HOSTS = setOf(
        "www.youtube.com",
        "youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtube-nocookie.com",
        "youtube-nocookie.com"
    )

    private val ALLOWED_YOUTUBE_EMBED_HOSTS = setOf(
        "www.youtube.com",
        "youtube.com",
        "www.youtube-nocookie.com",
        "youtube-nocookie.com"
    )

    private val YOUTUBE_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")
    private val PHONE_CLEAN_REGEX = Regex("[^0-9+*#-]")
    private val URI_SCHEME_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

    fun sanitizePhoneNumber(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val candidate = if (trimmed.lowercase(Locale.ROOT).startsWith("tel:")) {
            trimmed.substring(4).trim()
        } else {
            if (URI_SCHEME_REGEX.containsMatchIn(trimmed) || trimmed.contains("://")) {
                return null
            }
            trimmed
        }
        val cleaned = candidate.replace(PHONE_CLEAN_REGEX, "")
        val digitCount = cleaned.count { it.isDigit() }
        return if (digitCount >= 3) cleaned else null
    }

    fun isSafeHttpsUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            scheme == "https" && host.isNotBlank()
        } catch (_: Exception) {
            false
        }
    }

    fun isSafeMapsUrl(rawUrl: String?): Boolean {
        if (!isSafeHttpsUrl(rawUrl)) return false
        return try {
            val uri = URI(rawUrl!!.trim())
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            ALLOWED_MAPS_HOSTS.contains(host)
        } catch (_: Exception) {
            false
        }
    }

    fun isAllowedWebViewExternalScheme(scheme: String?): Boolean {
        val s = scheme?.lowercase(Locale.ROOT) ?: return false
        return s == "https" || s == "http" || s == "tel"
    }

    fun isValidYouTubeVideoId(videoId: String?): Boolean {
        if (videoId.isNullOrBlank()) return false
        return YOUTUBE_VIDEO_ID_REGEX.matches(videoId.trim())
    }

    fun extractYouTubeVideoId(rawUrlOrId: String?): String? {
        if (rawUrlOrId.isNullOrBlank()) return null
        val trimmed = rawUrlOrId.trim()
        if (isValidYouTubeVideoId(trimmed)) return trimmed
        return try {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase(Locale.ROOT) ?: return null
            if (!ALLOWED_YOUTUBE_HOSTS.contains(host)) return null
            val path = uri.path.orEmpty().trim('/')
            val candidate = when {
                host == "youtu.be" -> path.substringBefore('/')
                path.startsWith("embed/") -> path.removePrefix("embed/").substringBefore('/')
                path.startsWith("shorts/") -> path.removePrefix("shorts/").substringBefore('/')
                path.startsWith("live/") -> path.removePrefix("live/").substringBefore('/')
                else -> {
                    val query = uri.rawQuery.orEmpty()
                    query.split('&')
                        .firstOrNull { it.startsWith("v=") }
                        ?.substringAfter("v=")
                        ?.substringBefore('&')
                        .orEmpty()
                }
            }
            if (isValidYouTubeVideoId(candidate)) candidate else null
        } catch (_: Exception) {
            null
        }
    }

    fun isYouTubeUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return try {
            val uri = URI(rawUrl.trim())
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            ALLOWED_YOUTUBE_HOSTS.contains(host) ||
                host.endsWith(".youtube.com") ||
                host.endsWith(".ytimg.com") ||
                host.endsWith(".googlevideo.com")
        } catch (_: Exception) {
            false
        }
    }

    fun isAllowedYouTubeEmbedUrl(rawUrl: String?): Boolean {
        if (!isSafeHttpsUrl(rawUrl)) return false
        return try {
            val uri = URI(rawUrl!!.trim())
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            if (!ALLOWED_YOUTUBE_EMBED_HOSTS.contains(host)) return false
            val path = uri.path.orEmpty()
            if (!path.startsWith("/embed/")) return false
            val idPart = path.removePrefix("/embed/").substringBefore('/')
            isValidYouTubeVideoId(idPart)
        } catch (_: Exception) {
            false
        }
    }
}

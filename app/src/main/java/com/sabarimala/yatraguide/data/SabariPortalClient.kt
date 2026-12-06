package com.sabarimala.yatraguide.data

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

interface SabariPortalFetcher {
    fun fetchIndexHtml(): String?
    fun fetchRouteStatusJson(): String? = null
}

/**
 * Lightweight HTTPS client for public Sabari Portal pages and live JSON status endpoints
 * using standard HttpURLConnection. Always called from a background thread; strictly enforces
 * HTTPS, short timeouts, and a safe byte cap.
 */
class HttpSabariPortalFetcher(
    private val urlString: String = SabariPortalParser.PORTAL_INDEX_URL,
    private val routeStatusUrlString: String = SabariPortalParser.PORTAL_ROUTE_STATUS_URL,
    private val connectTimeoutMs: Int = 8000,
    private val readTimeoutMs: Int = 8000,
    private val maxChars: Int = 250_000
) : SabariPortalFetcher {

    override fun fetchIndexHtml(): String? =
        fetchHttpsText(urlString, "text/html,application/xhtml+xml")

    override fun fetchRouteStatusJson(): String? =
        fetchHttpsText(routeStatusUrlString, "application/json,text/plain")

    private fun fetchHttpsText(targetUrl: String, acceptHeader: String): String? {
        if (!targetUrl.startsWith("https://")) return null
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(targetUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "SabarimalaYatraGuide/2.3 (Android)")
                setRequestProperty("Accept", acceptHeader)
            }
            val code = conn.responseCode
            if (code !in 200..299) return null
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
            sb.toString()
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}

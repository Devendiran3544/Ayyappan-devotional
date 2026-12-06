package com.sabarimala.yatraguide.data

import com.sabarimala.yatraguide.model.SongItem
import com.sabarimala.yatraguide.model.SongSourceType
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class DownloadState {
    IDLE,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class DownloadProgress(
    val songId: String,
    val state: DownloadState,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = -1L,
    val percent: Int = 0,
    val localFilePath: String = "",
    val errorMessage: String = "",
    val canRetry: Boolean = false,
    val duplicateDetected: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("songId", songId)
        put("state", state.name)
        put("bytesDownloaded", bytesDownloaded)
        put("totalBytes", totalBytes)
        put("percent", percent)
        put("localFilePath", localFilePath)
        put("errorMessage", errorMessage)
        put("canRetry", canRetry)
        put("duplicateDetected", duplicateDetected)
    }
}

data class DownloadStorageSummary(
    val fileCount: Int,
    val totalBytes: Long,
    val directoryPath: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("fileCount", fileCount)
        put("totalBytes", totalBytes)
        put("totalMbFormatted", String.format(java.util.Locale.US, "%.2f MB", totalBytes / (1024.0 * 1024.0)))
        put("directoryPath", directoryPath)
    }
}

interface AudioDownloadTransport {
    fun openStream(httpsUrl: String): Pair<InputStream, Long>
}

class HttpAudioDownloadTransport : AudioDownloadTransport {
    override fun openStream(httpsUrl: String): Pair<InputStream, Long> {
        val conn = (URL(httpsUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "SabarimalaYatraGuide/2.4")
        }
        val code = conn.responseCode
        if (code !in 200..299) {
            throw IllegalStateException("HTTP $code while downloading licensed audio")
        }
        val length = conn.contentLengthLong
        return conn.inputStream to length
    }
}

/**
 * Manages offline audio downloads ONLY for explicitly licensed, non-YouTube HTTPS sources.
 */
class LicensedAudioDownloadManager(
    private val downloadDir: File,
    private val store: YatraPreferencesStore,
    private val transport: AudioDownloadTransport = HttpAudioDownloadTransport(),
    private val executor: ExecutorService = Executors.newFixedThreadPool(2)
) {
    private val cancelFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val progressById = ConcurrentHashMap<String, DownloadProgress>()

    init {
        if (!downloadDir.exists()) {
            downloadDir.mkdirs()
        }
    }

    fun getProgress(songId: String): DownloadProgress {
        return progressById[songId] ?: DownloadProgress(songId = songId, state = DownloadState.IDLE)
    }

    fun getAllStatesJson(): JSONObject {
        val obj = JSONObject()
        val downloadsObj = JSONObject()
        progressById.forEach { (id, prog) ->
            downloadsObj.put(id, prog.toJson())
        }
        obj.put("downloads", downloadsObj)
        obj.put("storage", getStorageSummary().toJson())
        val filesArr = JSONArray()
        store.getDownloadedSongs().forEach { song ->
            val file = resolveFileFromSong(song)
            filesArr.put(song.toJson().apply {
                put("fileSizeBytes", if (file?.exists() == true) file.length() else 0L)
            })
        }
        obj.put("downloadedSongs", filesArr)
        return obj
    }

    fun startDownload(song: SongItem, onUpdate: (DownloadProgress) -> Unit = {}): DownloadProgress {
        val eligibility = DownloadPermissionValidator.check(song)
        if (!eligibility.allowed) {
            val blocked = DownloadProgress(
                songId = song.id,
                state = DownloadState.FAILED,
                errorMessage = eligibility.reasonMessageEn,
                canRetry = false
            )
            progressById[song.id] = blocked
            onUpdate(blocked)
            return blocked
        }

        // Duplicate detection: verify persisted record + physical non-empty file
        val existing = store.getDownloadedSongs().firstOrNull { it.id == song.id }
        val existingFile = existing?.let { resolveFileFromSong(it) }
        if (existing != null && existingFile != null && existingFile.exists() && existingFile.length() > 0L) {
            val dup = DownloadProgress(
                songId = song.id,
                state = DownloadState.COMPLETED,
                bytesDownloaded = existingFile.length(),
                totalBytes = existingFile.length(),
                percent = 100,
                localFilePath = existing.localFilePath,
                duplicateDetected = true
            )
            progressById[song.id] = dup
            onUpdate(dup)
            return dup
        }

        // Prevent concurrent duplicate download for the same track
        val existingFlag = cancelFlags[song.id]
        if (existingFlag != null && !existingFlag.get()) {
            return getProgress(song.id)
        }

        val cancelFlag = AtomicBoolean(false)
        cancelFlags[song.id] = cancelFlag

        val initial = DownloadProgress(songId = song.id, state = DownloadState.DOWNLOADING, percent = 0)
        progressById[song.id] = initial
        onUpdate(initial)

        executor.execute {
            executeDownloadBlocking(song, cancelFlag, onUpdate)
        }
        return initial
    }

    fun executeDownloadBlocking(
        song: SongItem,
        cancelFlag: AtomicBoolean = AtomicBoolean(false),
        onUpdate: (DownloadProgress) -> Unit = {}
    ): DownloadProgress {
        val eligibility = DownloadPermissionValidator.check(song)
        if (!eligibility.allowed) {
            val blocked = DownloadProgress(
                songId = song.id,
                state = DownloadState.FAILED,
                errorMessage = eligibility.reasonMessageEn,
                canRetry = false
            )
            progressById[song.id] = blocked
            onUpdate(blocked)
            return blocked
        }

        val safeId = song.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val ext = inferSafeExtension(song.resolvedDownloadCandidateUrl())
        val tmpFile = File(downloadDir, "$safeId.$ext.tmp")
        val targetFile = File(downloadDir, "$safeId.$ext")

        return try {
            if (!downloadDir.exists()) downloadDir.mkdirs()
            val (inputStream, totalBytes) = transport.openStream(song.resolvedDownloadCandidateUrl())
            var downloaded = 0L
            var lastReportedPct = -1

            inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(8 * 1024)
                    while (true) {
                        if (cancelFlag.get()) {
                            throw InterruptedException("Download cancelled by user")
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val pct = if (totalBytes > 0L) {
                            ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 99)
                        } else {
                            0
                        }
                        if (pct != lastReportedPct || downloaded == totalBytes) {
                            lastReportedPct = pct
                            val prog = DownloadProgress(
                                songId = song.id,
                                state = DownloadState.DOWNLOADING,
                                bytesDownloaded = downloaded,
                                totalBytes = totalBytes,
                                percent = pct
                            )
                            progressById[song.id] = prog
                            onUpdate(prog)
                        }
                    }
                    output.flush()
                }
            }

            if (cancelFlag.get()) {
                tmpFile.delete()
                val cancelled = DownloadProgress(
                    songId = song.id,
                    state = DownloadState.CANCELLED,
                    errorMessage = "Download cancelled",
                    canRetry = true
                )
                progressById[song.id] = cancelled
                onUpdate(cancelled)
                return cancelled
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tmpFile.renameTo(targetFile)) {
                tmpFile.copyTo(targetFile, overwrite = true)
                tmpFile.delete()
            }

            val fileUri = targetFile.toURI().toString()
            val savedSong = song.copy(
                sourceType = SongSourceType.DOWNLOADED_FILE,
                uriString = fileUri,
                localFilePath = fileUri,
                isBundled = false,
                addedAt = System.currentTimeMillis()
            )
            store.saveDownloadedSong(savedSong)

            val finalSize = targetFile.length()
            val completed = DownloadProgress(
                songId = song.id,
                state = DownloadState.COMPLETED,
                bytesDownloaded = finalSize,
                totalBytes = finalSize,
                percent = 100,
                localFilePath = fileUri
            )
            progressById[song.id] = completed
            onUpdate(completed)
            completed
        } catch (_: InterruptedException) {
            tmpFile.delete()
            val cancelled = DownloadProgress(
                songId = song.id,
                state = DownloadState.CANCELLED,
                errorMessage = "Download cancelled",
                canRetry = true
            )
            progressById[song.id] = cancelled
            onUpdate(cancelled)
            cancelled
        } catch (ex: Exception) {
            tmpFile.delete()
            val failed = DownloadProgress(
                songId = song.id,
                state = DownloadState.FAILED,
                errorMessage = ex.message ?: "Download failed",
                canRetry = true
            )
            progressById[song.id] = failed
            onUpdate(failed)
            failed
        } finally {
            cancelFlags.remove(song.id)
        }
    }

    fun cancelDownload(songId: String): Boolean {
        val flag = cancelFlags[songId] ?: return false
        flag.set(true)
        return true
    }

    fun retryDownload(song: SongItem, onUpdate: (DownloadProgress) -> Unit = {}): DownloadProgress {
        cancelFlags.remove(song.id)
        progressById.remove(song.id)
        return startDownload(song, onUpdate)
    }

    fun deleteDownloadedSong(songId: String): Boolean {
        cancelDownload(songId)
        val existing = store.getDownloadedSongs().firstOrNull { it.id == songId }
        val file = existing?.let { resolveFileFromSong(it) }
        val fileDeleted = if (file != null && file.exists()) file.delete() else true
        store.removeDownloadedSong(songId)
        progressById.remove(songId)
        return fileDeleted || existing != null
    }

    fun getStorageSummary(): DownloadStorageSummary {
        val files = downloadDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") } ?: emptyList()
        return DownloadStorageSummary(
            fileCount = files.size,
            totalBytes = files.sumOf { it.length() },
            directoryPath = downloadDir.absolutePath
        )
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    private fun resolveFileFromSong(song: SongItem): File? {
        val path = song.localFilePath.ifBlank { song.uriString }
        if (path.isBlank()) return null
        return try {
            if (path.startsWith("file:")) File(java.net.URI(path)) else File(path)
        } catch (_: Exception) {
            null
        }
    }

    private fun inferSafeExtension(url: String): String {
        val clean = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            clean.endsWith(".mp3") -> "mp3"
            clean.endsWith(".wav") -> "wav"
            clean.endsWith(".m4a") -> "m4a"
            clean.endsWith(".ogg") -> "ogg"
            clean.endsWith(".aac") -> "aac"
            else -> "mp3"
        }
    }
}

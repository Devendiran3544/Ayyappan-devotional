package com.sabarimala.yatraguide.data

import com.sabarimala.yatraguide.model.SongItem
import com.sabarimala.yatraguide.model.SongSourceType
import com.sabarimala.yatraguide.util.SecurityValidator

data class DownloadEligibility(
    val allowed: Boolean,
    val reasonCode: String,
    val reasonMessageEn: String,
    val reasonMessageTa: String
)

/**
 * Enforces strict source and copyright rules:
 * - YouTube videos/embeds may ONLY stream via compliant embedded playback and MUST NEVER be downloaded or cached.
 * - Offline downloads are permitted ONLY for explicitly licensed HTTPS audio sources.
 */
object DownloadPermissionValidator {

    fun check(song: SongItem): DownloadEligibility {
        if (song.isYouTube ||
            song.resolvedYouTubeVideoId().isNotEmpty() ||
            SecurityValidator.isYouTubeUrl(song.uriString) ||
            SecurityValidator.isYouTubeUrl(song.streamUrl)
        ) {
            return DownloadEligibility(
                allowed = false,
                reasonCode = "YOUTUBE_DOWNLOAD_FORBIDDEN",
                reasonMessageEn = "YouTube songs can only be streamed online via embedded playback and cannot be downloaded.",
                reasonMessageTa = "YouTube பாடல்களை இணையத்தில் நேரடியாக மட்டுமே கேட்க முடியும்; பதிவிறக்கம் அனுமதிக்கப்படாது."
            )
        }

        if (song.sourceType == SongSourceType.ASSET ||
            song.sourceType == SongSourceType.LOCAL_URI ||
            song.sourceType == SongSourceType.DOWNLOADED_FILE
        ) {
            return DownloadEligibility(
                allowed = false,
                reasonCode = "ALREADY_OFFLINE",
                reasonMessageEn = "This audio file is already available offline on your device.",
                reasonMessageTa = "இந்தப் பாடல் ஏற்கனவே ஆஃப்லைனில் உள்ளது."
            )
        }

        if (!song.sanitizedDownloadPermission()) {
            return DownloadEligibility(
                allowed = false,
                reasonCode = "LICENSE_NOT_PERMITTED",
                reasonMessageEn = "This audio source does not carry explicit permission for offline download.",
                reasonMessageTa = "இந்தப் பாடலுக்கு ஆஃப்லைன் பதிவிறக்க உரிமம் இல்லை."
            )
        }

        val downloadUrl = song.resolvedDownloadCandidateUrl()
        if (!SecurityValidator.isSafeHttpsUrl(downloadUrl) || SecurityValidator.isYouTubeUrl(downloadUrl)) {
            return DownloadEligibility(
                allowed = false,
                reasonCode = "INVALID_DOWNLOAD_URL",
                reasonMessageEn = "Download requires a valid, non-YouTube HTTPS audio URL.",
                reasonMessageTa = "பதிவிறக்கத்திற்கு பாதுகாப்பான HTTPS ஆடியோ முகவரி தேவை."
            )
        }

        return DownloadEligibility(
            allowed = true,
            reasonCode = "ALLOWED",
            reasonMessageEn = "Licensed audio source permitted for offline download.",
            reasonMessageTa = "ஆஃப்லைன் பதிவிறக்கத்திற்கு அனுமதிக்கப்பட்ட பாடல்."
        )
    }

    fun canDownload(song: SongItem): Boolean = check(song).allowed
}

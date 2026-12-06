package com.sabarimala.yatraguide.model

import java.util.Locale

/**
 * Six canonical Ayyappan Tamil devotional music categories supported in V2.4.
 */
enum class MusicCategory(
    val key: String,
    val titleTa: String,
    val titleEn: String,
    val accentHex: String
) {
    PUSHPAVANAM_KUPPUSAMY(
        key = "pushpavanam_kuppusamy",
        titleTa = "புஷ்பவனம் குப்புசாமி",
        titleEn = "Pushpavanam Kuppusamy",
        accentHex = "#F97316"
    ),
    KJ_YESUDAS(
        key = "kj_yesudas",
        titleTa = "கே.ஜே. யேசுதாஸ்",
        titleEn = "K.J. Yesudas",
        accentHex = "#F5B841"
    ),
    SRIHARI(
        key = "srihari",
        titleTa = "ஸ்ரீஹரி ஐயப்பன் பாடல்கள்",
        titleEn = "Srihari Ayyappan Songs",
        accentHex = "#EAB308"
    ),
    OLD_MOVIE(
        key = "old_movie",
        titleTa = "பழைய தமிழ் திரைப்பட பாடல்கள்",
        titleEn = "Old Tamil Movie Songs",
        accentHex = "#FB923C"
    ),
    NEW_MOVIE(
        key = "new_movie",
        titleTa = "புதிய தமிழ் திரைப்பட பாடல்கள்",
        titleEn = "New Tamil Movie Songs",
        accentHex = "#38BDF8"
    ),
    OTHER_DEVOTIONAL(
        key = "other_devotional",
        titleTa = "பிற தமிழ் பக்தி பாடல்கள்",
        titleEn = "Other Tamil Devotional",
        accentHex = "#22C55E"
    );

    companion object {
        fun fromKey(raw: String?): MusicCategory {
            if (raw.isNullOrBlank()) return OTHER_DEVOTIONAL
            val normalized = raw.trim().lowercase(Locale.ROOT)
            return entries.firstOrNull {
                it.key == normalized || it.name.lowercase(Locale.ROOT) == normalized
            } ?: OTHER_DEVOTIONAL
        }
    }
}

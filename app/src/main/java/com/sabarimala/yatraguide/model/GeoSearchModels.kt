package com.sabarimala.yatraguide.model

import org.json.JSONArray
import org.json.JSONObject

data class OsmPilgrimagePoint(
    val id: String,
    val nameTa: String,
    val nameEn: String,
    val roleTa: String,
    val roleEn: String,
    val latitude: Double,
    val longitude: Double,
    val elevationMeters: Int,
    val routeOrder: Int,
    val isPrimaryStop: Boolean = true
) {
    val osmViewUrl: String
        get() = "https://www.openstreetmap.org/?mlat=$latitude&mlon=$longitude#map=15/$latitude/$longitude"

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("nameTa", nameTa)
        put("nameEn", nameEn)
        put("roleTa", roleTa)
        put("roleEn", roleEn)
        put("latitude", latitude)
        put("longitude", longitude)
        put("elevationMeters", elevationMeters)
        put("routeOrder", routeOrder)
        put("isPrimaryStop", isPrimaryStop)
        put("osmViewUrl", osmViewUrl)
    }

    companion object {
        val PRIMARY_PILGRIMAGE_STOPS: List<OsmPilgrimagePoint> = listOf(
            OsmPilgrimagePoint(
                id = "erumeli",
                nameTa = "எருமேலி ஸ்ரீ தர்மசாஸ்தா கோவில்",
                nameEn = "Erumeli Dharmasastha Temple",
                roleTa = "பேட்டை துள்ளல் & பெரிய பாதை தொடக்கம்",
                roleEn = "Petta Thullal & Periya Pathai Start",
                latitude = 9.4831,
                longitude = 76.8461,
                elevationMeters = 110,
                routeOrder = 1
            ),
            OsmPilgrimagePoint(
                id = "nilakkal",
                nameTa = "நிலக்கல் அடிப்படை முகாம் & பார்க்கிங்",
                nameEn = "Nilakkal Base Parking & Transit Hub",
                roleTa = "வாகன நிறுத்தம் & Spot Booking",
                roleEn = "Main Vehicle Parking & Spot Booking",
                latitude = 9.3831,
                longitude = 76.9686,
                elevationMeters = 350,
                routeOrder = 2
            ),
            OsmPilgrimagePoint(
                id = "pamba",
                nameTa = "பம்பை நதி & கணபதி கோவில்",
                nameEn = "Pamba River & Ganapathi Temple",
                roleTa = "சின்னப் பாதை மலை ஏற்றத் தொடக்கம் (4.5 km)",
                roleEn = "Pamba Snanam & Trek Base (4.5 km to Hilltop)",
                latitude = 9.4139,
                longitude = 77.0689,
                elevationMeters = 150,
                routeOrder = 3
            ),
            OsmPilgrimagePoint(
                id = "sannidhanam",
                nameTa = "சபரிமலை சந்நிதானம்",
                nameEn = "Sabarimala Sannidhanam Temple",
                roleTa = "ஸ்ரீ ஐயப்ப சுவாமி சந்நிதி (18 படிகள்)",
                roleEn = "Lord Ayyappa Sanctum (Pathinettam Padi)",
                latitude = 9.4331,
                longitude = 77.0803,
                elevationMeters = 468,
                routeOrder = 4
            )
        )

        val OFFLINE_TRANSIT_LANDMARKS: List<OsmPilgrimagePoint> = PRIMARY_PILGRIMAGE_STOPS + listOf(
            OsmPilgrimagePoint(
                id = "chengannur",
                nameTa = "செங்கனூர் ரயில் நிலையம்",
                nameEn = "Chengannur Railway Station",
                roleTa = "KSRTC பம்பை இணைப்பு (72 km to Nilakkal)",
                roleEn = "Nearest Major Railhead (~72 km to Nilakkal)",
                latitude = 9.3189,
                longitude = 76.6126,
                elevationMeters = 15,
                routeOrder = 0,
                isPrimaryStop = false
            ),
            OsmPilgrimagePoint(
                id = "pathanamthitta",
                nameTa = "பத்தனம்திட்டா",
                nameEn = "Pathanamthitta Town",
                roleTa = "மாவட்ட தலைமையகம் & கட்டுப்பாட்டு அறை",
                roleEn = "District Headquarters & KSRTC Hub",
                latitude = 9.2648,
                longitude = 76.7870,
                elevationMeters = 32,
                routeOrder = 0,
                isPrimaryStop = false
            ),
            OsmPilgrimagePoint(
                id = "vandiperiyar",
                nameTa = "வண்டிப்பெரியார் / சத்திரம்",
                nameEn = "Vandiperiyar / Sathram",
                roleTa = "புல்லுமேடு காட்டுப்பாதை & Spot Booking",
                roleEn = "Pullumedu Forest Entry & Spot Booking",
                latitude = 9.5714,
                longitude = 77.0928,
                elevationMeters = 830,
                routeOrder = 0,
                isPrimaryStop = false
            )
        )
    }
}

enum class GeoLookupSource {
    NOMINATIM_LIVE,
    NOMINATIM_CACHED,
    OFFLINE_PILGRIM_INDEX
}

data class GeoSearchResult(
    val placeId: String,
    val shortName: String,
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
    val typeLabel: String,
    val source: GeoLookupSource,
    val osmUrl: String
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("placeId", placeId)
        put("shortName", shortName)
        put("displayName", displayName)
        put("latitude", latitude)
        put("longitude", longitude)
        put("typeLabel", typeLabel)
        put("source", source.name)
        put("osmUrl", osmUrl)
    }

    companion object {
        fun fromJson(obj: JSONObject): GeoSearchResult? {
            val lat = obj.optDouble("latitude", Double.NaN)
            val lon = obj.optDouble("longitude", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) return null
            val src = runCatching {
                GeoLookupSource.valueOf(obj.optString("source", GeoLookupSource.NOMINATIM_CACHED.name))
            }.getOrDefault(GeoLookupSource.NOMINATIM_CACHED)
            return GeoSearchResult(
                placeId = obj.optString("placeId", "$lat,$lon"),
                shortName = obj.optString("shortName", "Location"),
                displayName = obj.optString("displayName", ""),
                latitude = lat,
                longitude = lon,
                typeLabel = obj.optString("typeLabel", "place"),
                source = src,
                osmUrl = obj.optString(
                    "osmUrl",
                    "https://www.openstreetmap.org/?mlat=$lat&mlon=$lon#map=15/$lat/$lon"
                )
            )
        }
    }
}

data class GeoSearchResponse(
    val ok: Boolean,
    val query: String,
    val source: GeoLookupSource,
    val results: List<GeoSearchResult>,
    val statusMessageTa: String,
    val statusMessageEn: String,
    val attribution: String = "© OpenStreetMap contributors • Nominatim",
    val throttled: Boolean = false
) {
    fun toJson(): JSONObject {
        val arr = JSONArray()
        results.forEach { arr.put(it.toJson()) }
        return JSONObject().apply {
            put("ok", ok)
            put("query", query)
            put("source", source.name)
            put("results", arr)
            put("statusMessageTa", statusMessageTa)
            put("statusMessageEn", statusMessageEn)
            put("attribution", attribution)
            put("throttled", throttled)
        }
    }
}

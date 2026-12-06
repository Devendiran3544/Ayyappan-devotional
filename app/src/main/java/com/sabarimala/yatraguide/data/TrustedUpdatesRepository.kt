package com.sabarimala.yatraguide.data

import com.sabarimala.yatraguide.model.AlertCategory
import com.sabarimala.yatraguide.model.FeedAvailability
import com.sabarimala.yatraguide.model.SabariLiveSnapshot
import com.sabarimala.yatraguide.model.TrustedSourceReference
import com.sabarimala.yatraguide.model.UpdatesFeedStatus
import org.json.JSONObject

/**
 * Contract for integrating verified live Sabarimala information feeds
 * (Pathanamthitta District Administration Sabari Portal, TDB, Kerala Police, IMD Kerala).
 */
interface TrustedUpdatesProvider {
    fun fetchUpdates(): UpdatesFeedStatus
}

object OfficialPilgrimReferences {
    val DEFAULT_LIST: List<TrustedSourceReference> = listOf(
        TrustedSourceReference(
            nameTa = "சபரி போர்டல் — பத்தனம்திட்டா மாவட்ட நிர்வாகம்",
            nameEn = "Sabari Portal — Pathanamthitta District Admin",
            roleTa = "நேரடி தரிசன வரிசை, வானிலை, பம்பை அணை & பாதை நிலை",
            roleEn = "Official live darshan wait, weather, Pamba reservoir & route flow",
            url = "https://sabariportaldcpta.in/index.php"
        ),
        TrustedSourceReference(
            nameTa = "சபரிமலை ஆன்லைன் தரிசனம் (TDB)",
            nameEn = "Sabarimala Online Virtual Queue (TDB)",
            roleTa = "அதிகாரப்பூர்வ தரிசன முன்பதிவு & கோவில் அறிவிப்புகள்",
            roleEn = "Official Virtual Queue booking & temple announcements",
            url = "https://sabarimalaonline.org"
        ),
        TrustedSourceReference(
            nameTa = "KSRTC நேரடி பேருந்து கண்காணிப்பு (Sabari Portal)",
            nameEn = "KSRTC Live Transit Tracker (Sabari Portal)",
            roleTa = "நிலக்கல் – பம்பை ஷட்டில் & சிறப்பு பேருந்துகள்",
            roleEn = "Live Nilakkal–Pamba shuttle & interstate bus transit",
            url = "https://sabariportaldcpta.in/ksrtc_transit_live.php"
        ),
        TrustedSourceReference(
            nameTa = "கேரளா போலீஸ் — சபரிமலை போர்டல்",
            nameEn = "Kerala Police — Sabarimala Pilgrim Portal",
            roleTa = "நடைபாதை, பாதுகாப்பு, பார்க்கிங் & கூட்ட நிலை தகவல்கள்",
            roleEn = "Route guidance, parking, safety & pilgrim advisories",
            url = "https://sabarimala.keralapolice.gov.in"
        ),
        TrustedSourceReference(
            nameTa = "இந்திய வானிலை ஆய்வு மையம் (IMD Kerala)",
            nameEn = "India Meteorological Department (IMD Kerala)",
            roleTa = "பத்தனம்திட்டா & சபரிமலை வானிலை எச்சரிக்கைகள்",
            roleEn = "Verified Pathanamthitta & Sabarimala weather alerts",
            url = "https://mausam.imd.gov.in/thiruvananthapuram/"
        )
    )
}

/**
 * Honest default provider used when no live network provider is configured.
 * Strictly avoids fabricating live crowd numbers, weather alerts, or emergency notices.
 */
class DefaultOfflineUpdatesProvider(
    private val clock: () -> Long = { System.currentTimeMillis() }
) : TrustedUpdatesProvider {

    override fun fetchUpdates(): UpdatesFeedStatus {
        return UpdatesFeedStatus(
            availability = FeedAvailability.UNAVAILABLE_NO_TRUSTED_SOURCE,
            lastCheckedEpochMs = clock(),
            sourceName = null,
            statusMessageTa = "நம்பகமான நேரடி அரசு / தேவசம் போர்டு தரவு இணைப்பு தற்போது செயலில் இல்லை. தவறான கூட்ட அளவு அல்லது போலி எச்சரிக்கைகள் இங்கே காட்டப்படாது. சரிபார்க்கப்பட்ட நேரடி தகவல்களுக்கு கீழே உள்ள அதிகாரப்பூர்வ இணையதளங்களைப் பார்க்கவும்.",
            statusMessageEn = "Verified live data feed is currently unavailable. This app does not display fabricated crowd levels, weather warnings, or emergency alerts. Use the official reference portals below for live updates.",
            alerts = emptyList(),
            officialReferences = OfficialPilgrimReferences.DEFAULT_LIST,
            sabariLiveSnapshot = null
        )
    }
}

/**
 * Live + offline-cached provider backed by Pathanamthitta District Administration's Sabari Portal.
 * - `getCachedStatus()` returns immediately without blocking on network (safe for UI/Binder threads).
 * - `fetchUpdates()` fetches live HTTPS HTML on a background thread, parses defensively, persists
 *   verified snapshots to `YatraPreferencesStore`, and falls back honestly to cache or OFFLINE.
 */
class SabariPortalLiveProvider(
    private val store: YatraPreferencesStore,
    private val fetcher: SabariPortalFetcher = HttpSabariPortalFetcher(),
    private val clock: () -> Long = { System.currentTimeMillis() }
) : TrustedUpdatesProvider {

    fun loadCachedSnapshot(): SabariLiveSnapshot? {
        val raw = store.getSabariPortalCacheJson() ?: return null
        return try {
            SabariLiveSnapshot.fromJson(JSONObject(raw))
        } catch (_: Exception) {
            null
        }
    }

    fun getCachedStatus(): UpdatesFeedStatus {
        val now = clock()
        val cached = loadCachedSnapshot()
        if (cached != null) {
            return UpdatesFeedStatus(
                availability = FeedAvailability.CACHED_OFFLINE,
                lastCheckedEpochMs = cached.fetchedAtEpochMs,
                sourceName = SabariPortalParser.PORTAL_SOURCE_NAME,
                statusMessageTa = "சபரி போர்டலில் கடைசியாகப் பதிவிறக்கிய தரவு காட்டப்படுகிறது. நேரடி புதுப்பிப்புக்கு மேலே உள்ள 'புதுப்பி (Refresh)' பட்டனை அழுத்தவும்.",
                statusMessageEn = "Showing last cached snapshot from official Sabari Portal. Tap Refresh above to check for live updates.",
                alerts = SabariPortalParser.buildAlertsFromSnapshot(cached),
                officialReferences = OfficialPilgrimReferences.DEFAULT_LIST,
                sabariLiveSnapshot = cached
            )
        }
        return UpdatesFeedStatus(
            availability = FeedAvailability.OFFLINE,
            lastCheckedEpochMs = now,
            sourceName = SabariPortalParser.PORTAL_SOURCE_NAME,
            statusMessageTa = "சபரி போர்டல் (sabariportaldcpta.in) நேரடி தகவலைப் பெற மேலே உள்ள 'புதுப்பி (Refresh)' பட்டனை அழுத்தவும். இணையம் இல்லாதபோது போலி தகவல்கள் காட்டப்படாது.",
            statusMessageEn = "Tap Refresh above to fetch live pilgrim updates from the official Sabari Portal (sabariportaldcpta.in). No fabricated crowd or weather data is shown while offline.",
            alerts = emptyList(),
            officialReferences = OfficialPilgrimReferences.DEFAULT_LIST,
            sabariLiveSnapshot = null
        )
    }

    override fun fetchUpdates(): UpdatesFeedStatus {
        val now = clock()
        val html = fetcher.fetchIndexHtml()
        val routeJson = fetcher.fetchRouteStatusJson()

        val htmlSnap = if (!html.isNullOrBlank()) SabariPortalParser.parseIndexHtml(html, now) else null
        val routeSnap = if (!routeJson.isNullOrBlank()) SabariPortalParser.parseRouteStatusJson(routeJson, now) else null
        val parsed = SabariPortalParser.mergeLiveSources(htmlSnap, routeSnap, now)

        if (parsed != null) {
            store.setSabariPortalCacheJson(parsed.toJson().toString())
            return UpdatesFeedStatus(
                availability = FeedAvailability.LIVE_VERIFIED,
                lastCheckedEpochMs = now,
                sourceName = SabariPortalParser.PORTAL_SOURCE_NAME,
                statusMessageTa = "பத்தனம்திட்டா மாவட்ட நிர்வாகத்தின் அதிகாரப்பூர்வ சபரி போர்டலில் (sabariportaldcpta.in) இருந்து நேரடித் தகவல்கள் புதுப்பிக்கப்பட்டன.",
                statusMessageEn = "Live pilgrim operations synced from the official Pathanamthitta District Administration Sabari Portal (sabariportaldcpta.in).",
                alerts = SabariPortalParser.buildAlertsFromSnapshot(parsed),
                officialReferences = OfficialPilgrimReferences.DEFAULT_LIST,
                sabariLiveSnapshot = parsed
            )
        }

        // Honest fallback: return cached snapshot if available, otherwise explicitly report unavailable
        val cached = loadCachedSnapshot()
        if (cached != null) {
            return UpdatesFeedStatus(
                availability = FeedAvailability.CACHED_OFFLINE,
                lastCheckedEpochMs = cached.fetchedAtEpochMs,
                sourceName = SabariPortalParser.PORTAL_SOURCE_NAME,
                statusMessageTa = "தற்போது சபரி போர்டலை அணுக முடியவில்லை (இணையம் இல்லை அல்லது தள அமைப்பு மாற்றம்). கடைசியாக சேமிக்கப்பட்ட தரவு கீழே உள்ளது.",
                statusMessageEn = "Could not fetch fresh data from Sabari Portal (offline or layout change). Showing last cached verified snapshot below.",
                alerts = SabariPortalParser.buildAlertsFromSnapshot(cached),
                officialReferences = OfficialPilgrimReferences.DEFAULT_LIST,
                sabariLiveSnapshot = cached
            )
        }

        return UpdatesFeedStatus(
            availability = FeedAvailability.OFFLINE,
            lastCheckedEpochMs = now,
            sourceName = SabariPortalParser.PORTAL_SOURCE_NAME,
            statusMessageTa = "தற்போது சபரி போர்டலின் நேரடி தரவைப் படிக்க முடியவில்லை. தவறான தகவல்கள் காட்டப்படாது; கீழே உள்ள 'Open Sabari Portal' மூலம் நேரடியாகப் பார்க்கவும்.",
            statusMessageEn = "Live data from Sabari Portal is currently unreachable or unavailable to parse. No fallback numbers are fabricated; open the official Sabari Portal below directly.",
            alerts = emptyList(),
            officialReferences = OfficialPilgrimReferences.DEFAULT_LIST,
            sabariLiveSnapshot = null
        )
    }
}

class TrustedUpdatesRepository(
    private val provider: TrustedUpdatesProvider = DefaultOfflineUpdatesProvider()
) {
    fun getCachedOrDefaultUpdates(categoryFilter: AlertCategory? = null): UpdatesFeedStatus {
        val status = if (provider is SabariPortalLiveProvider) {
            provider.getCachedStatus()
        } else {
            provider.fetchUpdates()
        }
        return filterByCategory(status, categoryFilter)
    }

    fun getUpdates(categoryFilter: AlertCategory? = null): UpdatesFeedStatus {
        val status = provider.fetchUpdates()
        return filterByCategory(status, categoryFilter)
    }

    private fun filterByCategory(
        status: UpdatesFeedStatus,
        categoryFilter: AlertCategory?
    ): UpdatesFeedStatus {
        if (categoryFilter == null) return status
        return status.copy(alerts = status.alerts.filter { it.category == categoryFilter })
    }
}

package com.streamplay.music.core.ads

import android.util.Log
import android.view.ViewGroup
import androidx.fragment.app.FragmentActivity
import com.android.common.bill.ads.AdResult
import com.android.common.bill.ads.PreloadController
import com.android.common.bill.ads.bidding.AdCacheStatusController
import com.android.common.bill.ads.config.AdType
import com.android.common.bill.ads.ext.AdShowExt
import com.streamplay.music.glass.GlassSdk
import com.streamplay.music.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import net.corekit.core.controller.AdSlotSwitchController
import net.corekit.core.controller.ChannelUserController

enum class NativeSlot(val switchKey: String) {
    HOME_BOTTOM("home_bottom_native"),
    SEARCH_RESULTS_BOTTOM("search_result_bottom_native"),
    RECOMMENDED_BOTTOM("recommended_music_bottom_native"),
    LOCAL_MUSIC_BOTTOM("local_music_bottom_native"),
    ARTIST_BOTTOM("artist_detail_bottom_native"),
    PLAYLIST_BOTTOM("playlist_detail_bottom_native"),
    FAVORITES_BOTTOM("favorites_bottom_native"),
    SETTINGS_BOTTOM("settings_bottom_native"),
}

enum class EntryInterstitial(val switchKey: String) {
    RECOMMENDED_MORE("home_recommended_more_entry_interstitial"),
    LOCAL_PLAYLISTS("home_local_playlists_entry_interstitial"),
    FAVORITES("home_favorites_entry_interstitial"),
    PLAYLIST("home_playlist_entry_interstitial"),
    ARTIST_FROM_LIST("artist_list_name_entry_interstitial"),
    ARTIST_FROM_PLAYER("player_artist_name_entry_interstitial"),
    ARTIST_FROM_SONG_INFO("song_info_artist_entry_interstitial"),
}

/** Testable SDK boundary. Remote ad-source IDs stay owned by bill. */
internal interface MusicAdBackend {
    suspend fun native(activity: FragmentActivity, container: ViewGroup, position: String): Boolean
    fun interstitialReady(): Boolean
    fun preload(activity: FragmentActivity)
    suspend fun interstitial(activity: FragmentActivity, position: String): Boolean
}

internal object BillAdBackend : MusicAdBackend {
    override suspend fun native(activity: FragmentActivity, container: ViewGroup, position: String) =
        AdShowExt.showNativeAdInContainer(activity, container, position = position)

    override fun interstitialReady(): Boolean {
        val showing = AdShowExt.isAnyInterstitialOrFullScreenNativeShowing()
        val statuses = AdCacheStatusController.getPlatformCacheStatuses(AdType.INTERSTITIAL)
        adDiagnostic("Interstitial inventory showing=$showing; " +
            statuses.joinToString { "${it.platform}:cached=${it.hasCache},available=${it.hasAvailableCache}" })
        return !showing && statuses.any { it.hasCache }
    }

    override fun preload(activity: FragmentActivity) {
        val context = activity.applicationContext
        PreloadController.preloadAdmobInterstitial(context)
        PreloadController.preloadGamInterstitial(context)
        PreloadController.preloadPangleInterstitial(context)
        PreloadController.preloadTopOnInterstitial(context)
    }

    override suspend fun interstitial(activity: FragmentActivity, position: String): Boolean {
        // Notify Launcher about the fullscreen task; bill performs the actual display.
        GlassSdk.appShowAd(activity, position, 2)
        val result = AdShowExt.showInterstitialAd(activity, ignoreFullNative = true, position = position)
        adDiagnostic("Interstitial SDK result position=$position result=$result")
        return result is AdResult.Success
    }
}

object AdSlots {
    internal var backend: MusicAdBackend = BillAdBackend
    internal var slotEnabled: (String) -> Boolean = AdSlotSwitchController::isEnabled
    internal var paidChannel: () -> Boolean = ChannelUserController::isPaidChannel
    private var fullscreen = false
    private val mutableRevision = MutableStateFlow(0)
    val revision = mutableRevision.asStateFlow()
    private val mutableReady = MutableStateFlow(false)
    val ready = mutableReady.asStateFlow()

    private val positions = NativeSlot.entries.map { it.switchKey }.toSet() + EntryInterstitial.entries.map { it.switchKey }
    private val paidOnly = setOf(
        NativeSlot.SETTINGS_BOTTOM.switchKey,
        EntryInterstitial.LOCAL_PLAYLISTS.switchKey, EntryInterstitial.FAVORITES.switchKey,
        EntryInterstitial.ARTIST_FROM_LIST.switchKey, EntryInterstitial.ARTIST_FROM_PLAYER.switchKey,
        EntryInterstitial.ARTIST_FROM_SONG_INFO.switchKey,
    )

    fun configurationChanged() { mutableRevision.update { it + 1 } }
    fun initialized() { mutableReady.value = true; configurationChanged() }

    fun isSwitchedOn(key: String): Boolean = switchBlockReason(key) == null

    private fun switchBlockReason(key: String): String? = try {
        when {
            key !in positions -> "unknown_position"
            key in paidOnly && !paidChannel() -> "paid_channel_required"
            !slotEnabled(key) -> "remote_slot_disabled_or_missing"
            else -> null
        }
    } catch (error: Exception) {
        Log.w("MusicAds", "Slot lookup failed: $key", error)
        "slot_lookup_failed"
    }

    internal suspend fun native(activity: FragmentActivity, container: ViewGroup, slot: NativeSlot): Boolean {
        if (!ready.value || !isSwitchedOn(slot.switchKey)) return false
        return try {
            backend.native(activity, container, slot.switchKey) && isSwitchedOn(slot.switchKey)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("MusicAds", "Native failed: ${slot.switchKey}", error)
            false
        }
    }

    suspend fun showInterstitial(activity: FragmentActivity, entry: EntryInterstitial): Boolean {
        val blocked = when {
            !ready.value -> "sdk_not_initialized"
            fullscreen -> "fullscreen_in_flight"
            activity.isFinishing || activity.isDestroyed -> "activity_unavailable"
            else -> switchBlockReason(entry.switchKey)
        }
        if (blocked != null) {
            adDiagnostic("Interstitial skipped position=${entry.switchKey} reason=$blocked")
            return false
        }
        return try {
            if (!backend.interstitialReady()) {
                adDiagnostic("Interstitial skipped position=${entry.switchKey} reason=inventory_unavailable; preload requested")
                backend.preload(activity)
                return false
            }
            fullscreen = true
            adDiagnostic("Interstitial request position=${entry.switchKey}")
            backend.interstitial(activity, entry.switchKey)
        } catch (cancelled: CancellationException) {
            adDiagnostic("Interstitial cancelled position=${entry.switchKey}")
            throw cancelled
        } catch (error: Exception) {
            Log.w("MusicAds", "Interstitial failed: ${entry.switchKey}", error)
            false
        } finally {
            fullscreen = false
        }
    }
}

internal fun adDiagnostic(message: String) {
    if (BuildConfig.DEBUG) Log.d("MusicAds", message)
}

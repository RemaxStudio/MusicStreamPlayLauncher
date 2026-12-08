package com.streamplay.music.integration.ad

import android.app.Application
import com.streamplay.music.core.ads.AdSlots
import android.util.Log
import com.android.common.bill.BillConfig
import com.android.common.bill.BillConfig.adLoadingDialogRenderer
import com.android.common.bill.BillConfig.admob
import com.android.common.bill.BillConfig.admobFullScreenNativeRenderer
import com.android.common.bill.BillConfig.admobNativeRenderer
import com.android.common.bill.BillConfig.gam
import com.android.common.bill.BillConfig.gamFullScreenNativeRenderer
import com.android.common.bill.BillConfig.gamNativeRenderer
import com.android.common.bill.BillConfig.googleMobileAds
import com.android.common.bill.BillConfig.pangle
import com.android.common.bill.BillConfig.pangleFullScreenNativeRenderer
import com.android.common.bill.BillConfig.pangleNativeRenderer
import com.android.common.bill.BillConfig.topon
import com.android.common.bill.BillConfig.toponFullScreenNativeRenderer
import com.android.common.bill.BillConfig.toponNativeRenderer
import com.android.common.bill.ads.bidding.AppOpenBiddingInitializer
import com.android.common.bill.ads.AdResult
import com.android.common.bill.ui.NativeAdStyle
import com.android.common.bill.ui.pangle.PangleNativeAdStyle
import com.android.common.bill.ui.topon.ToponNativeAdStyle
import com.streamplay.music.BuildConfig
import com.streamplay.music.R
import com.streamplay.music.integration.ad.renderer.DefaultAdLoadingDialogRenderer
import com.streamplay.music.integration.ad.renderer.DefaultAdmobFullScreenNativeAdRenderer
import com.streamplay.music.integration.ad.renderer.DefaultAdmobNativeAdRenderer
import com.streamplay.music.integration.ad.renderer.DefaultGamFullScreenNativeAdRenderer
import com.streamplay.music.integration.ad.renderer.DefaultGamNativeAdRenderer
import com.streamplay.music.integration.ad.renderer.DefaultPangleFullScreenNativeAdRenderer
import com.streamplay.music.integration.ad.renderer.DefaultPangleNativeAdRenderer
import com.streamplay.music.integration.ad.renderer.DefaultToponFullScreenNativeAdRenderer
import com.streamplay.music.integration.ad.renderer.DefaultToponNativeAdRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import java.util.concurrent.atomic.AtomicBoolean

object MusicAdInitializer {

    private const val TAG = "MusicAdInitializer"
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val started = AtomicBoolean(false)
    private val runtimeUpdates = Channel<Unit>(Channel.CONFLATED)

    /** Coalesced refresh; the SDK owns ID parsing, cache and platform reinitialization. */
    fun refreshRuntimeConfig() { runtimeUpdates.trySend(Unit) }

    fun initialize(application: Application) {
        if (!started.compareAndSet(false, true)) return
        appScope.launch {
            try {
                val result = AppOpenBiddingInitializer.initialize(application, R.mipmap.ic_launcher) {
                    // Keep explicit initialization until every host ad platform is verified ready.
                    externallyInitialized = false
                    enableAdTargetEvents = false
                    googleMobileAds = BillConfig.GoogleMobileAdsConfig(
                        applicationId = BuildConfig.ADMOB_APPLICATION_ID
                    )
                    admob = BillConfig.AdmobConfig(
                        splashId = BuildConfig.ADMOB_SPLASH_ID,
                        bannerId = BuildConfig.ADMOB_BANNER_ID,
                        interstitialId = BuildConfig.ADMOB_INTERSTITIAL_ID,
                        nativeId = BuildConfig.ADMOB_NATIVE_ID,
                        fullNativeId = BuildConfig.ADMOB_FULL_NATIVE_ID,
                        rewardedId = BuildConfig.ADMOB_REWARDED_ID,
                        nativeStyleStandard = NativeAdStyle(R.layout.layout_native_ad_admob, "normal"),
                        nativeStyleLarge = NativeAdStyle(R.layout.layout_native_ad_admob, "card"),
                    )
                    gam = BillConfig.GamConfig(
                        splashId = BuildConfig.GAM_SPLASH_ID,
                        bannerId = BuildConfig.GAM_BANNER_ID,
                        interstitialId = BuildConfig.GAM_INTERSTITIAL_ID,
                        nativeId = BuildConfig.GAM_NATIVE_ID,
                        fullNativeId = BuildConfig.GAM_FULL_NATIVE_ID,
                        rewardedId = BuildConfig.GAM_REWARDED_ID,
                        nativeStyleStandard = NativeAdStyle(R.layout.layout_native_ad_admob, "normal"),
                        nativeStyleLarge = NativeAdStyle(R.layout.layout_native_ad_admob, "card"),
                    )
                    pangle = BillConfig.PangleConfig(
                        applicationId = BuildConfig.PANGLE_APPLICATION_ID,
                        splashId = BuildConfig.PANGLE_SPLASH_ID,
                        bannerId = BuildConfig.PANGLE_BANNER_ID,
                        interstitialId = BuildConfig.PANGLE_INTERSTITIAL_ID,
                        nativeId = BuildConfig.PANGLE_NATIVE_ID,
                        fullNativeId = BuildConfig.PANGLE_FULL_NATIVE_ID,
                        rewardedId = BuildConfig.PANGLE_REWARDED_ID,
                        nativeStyleStandard = PangleNativeAdStyle(R.layout.layout_native_ad_pangle),
                        nativeStyleLarge = PangleNativeAdStyle(R.layout.layout_native_ad_pangle),
                    )
                    topon = BillConfig.ToponConfig(
                        applicationId = BuildConfig.TOPON_APPLICATION_ID,
                        appKey = BuildConfig.TOPON_APP_KEY,
                        interstitialId = BuildConfig.TOPON_INTERSTITIAL_ID,
                        rewardedId = BuildConfig.TOPON_REWARDED_ID,
                        nativeId = BuildConfig.TOPON_NATIVE_ID,
                        splashId = BuildConfig.TOPON_SPLASH_ID,
                        fullNativeId = BuildConfig.TOPON_FULL_NATIVE_ID,
                        bannerId = BuildConfig.TOPON_BANNER_ID,
                        nativeStyleStandard = ToponNativeAdStyle(
                            R.layout.layout_native_ad_topon,
                            "normal",
                            60
                        ),
                        nativeStyleLarge = ToponNativeAdStyle(
                            R.layout.layout_native_ad_topon,
                            "large",
                            146
                        ),
                    )
                    admobNativeRenderer = DefaultAdmobNativeAdRenderer()
                    admobFullScreenNativeRenderer = DefaultAdmobFullScreenNativeAdRenderer()
                    gamNativeRenderer = DefaultGamNativeAdRenderer()
                    gamFullScreenNativeRenderer = DefaultGamFullScreenNativeAdRenderer()
                    pangleNativeRenderer = DefaultPangleNativeAdRenderer()
                    pangleFullScreenNativeRenderer = DefaultPangleFullScreenNativeAdRenderer()
                    toponNativeRenderer = DefaultToponNativeAdRenderer()
                    toponFullScreenNativeRenderer = DefaultToponFullScreenNativeAdRenderer()
                    adLoadingDialogRenderer = DefaultAdLoadingDialogRenderer()
                }
                if (result is AdResult.Failure) {
                    Log.e(TAG, "Ad SDK initialization failed: $result")
                } else {
                    AdSlots.initialized()
                    Log.i(TAG, "Music bill initialized; ad-source IDs resolved by SDK remote config")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (throwable: Throwable) {
                Log.e(TAG, "Failed to initialize ads", throwable)
            }
            for (ignored in runtimeUpdates) {
                try {
                    // No setup lambda: preserve renderers/local fallbacks while re-reading remote IDs.
                    val result = AppOpenBiddingInitializer.initialize(application, R.mipmap.ic_launcher)
                    if (result !is AdResult.Failure) AdSlots.initialized()
                    else Log.w(TAG, "Runtime ad configuration refresh failed: $result")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w(TAG, "Runtime ad configuration refresh failed", error)
                }
            }
        }
    }
}

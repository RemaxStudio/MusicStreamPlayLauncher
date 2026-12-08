package com.streamplay.music.integration

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.streamplay.music.StreamPlayApplication
import com.streamplay.music.glass.GlassSdk
import net.corekit.core.controller.ChannelUserController
import com.streamplay.music.core.ads.AdSlots
import com.streamplay.music.BuildConfig
import com.android.common.bill.ads.log.AdLogger
import com.streamplay.music.integration.ad.MusicAdInitializer

/** Shared custom-guide host for LocalDebug and GoogleRelease. */
class GlassStreamPlayApplication : StreamPlayApplication() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // Default business behavior to paid until the Glass attribution callback updates it.
        ChannelUserController.setDefaultChannel("paid")
        AdLogger.setLogEnabled(BuildConfig.DEBUG)
    }

    override fun initializeLauncher() {
        MusicTelemetry.install()
        GlassSdk.onCreate(this)
        GlassSdk.setNetworkEventListener { info ->
            ChannelUserController.forceSetChannel(
                if (info.organic) ChannelUserController.UserChannelType.NATURAL
                else ChannelUserController.UserChannelType.PAID,
            )
            AdSlots.configurationChanged()
        }
        GlassSdk.setErrorListener { error ->
            Log.w(TAG, "SDK error ${error.code}: ${error.message}")
        }
        GlassLauncherGuideHost.install(this)
        MusicAdInitializer.initialize(this)
        GlassSdk.initialize { result ->
            if (result.success) {
                MusicTelemetry.onSdkReady()
                GlassLauncherGuideHost.onSdkInitialized()
                Log.i(TAG, "Glass SDK initialized")
            } else {
                Log.e(TAG, "Initialization failed ${result.code}: ${result.message}")
            }
        }
    }

    override fun startActivity(intent: Intent) {
        if (!GlassSdk.handleStartActivity(intent)) super.startActivity(intent)
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        if (!GlassSdk.handleStartActivity(intent, options)) super.startActivity(intent, options)
    }

    private companion object {
        const val TAG = "StreamPlayGlass"
    }
}

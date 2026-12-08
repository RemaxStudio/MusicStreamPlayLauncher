package com.streamplay.music.core.ads

import android.content.Intent
import android.util.Log
import android.view.ViewGroup
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.streamplay.music.MainActivity
import com.streamplay.music.ui.theme.StreamPlayTheme
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Real remote configuration and bill backend. Does not change channels, switches or ad IDs. */
class RealMusicAdSmokeTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun activatedRemoteConfigReloadsStaleSlotCache(): Unit = runBlocking {
        val application = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as
            com.streamplay.music.StreamPlayApplication
        val switches = net.corekit.core.controller.AdSlotSwitchController
        switches.reload()
        Log.i("MusicAdsVerification", "channel=${net.corekit.core.controller.ChannelUserController.getCurrentChannel()}; " +
            EntryInterstitial.entries.joinToString { "${it.switchKey}=${AdSlots.isSwitchedOn(it.switchKey)}" })
        val slot = EntryInterstitial.entries.firstOrNull { switches.isEnabled(it.switchKey) }
        assertNotNull("At least one real remote interstitial slot must be enabled", slot)
        try {
            // Model an earlier missing/disabled cache; do not change Firebase values.
            switches.clearConfig()
            assertFalse(switches.isEnabled(slot!!.switchKey))
            application.container.remoteSettings.awaitStartupDecision()
            assertTrue("Activated config must reach the SDK's cached switches", switches.isEnabled(slot.switchKey))
            Log.i("MusicAdsVerification", "staleSlotCacheReloaded=true; position=${slot.switchKey}")
        } finally {
            switches.reload()
        }
    }

    @Test fun realNativeRequestCompletesWithoutCrash() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val result = AtomicReference<Boolean?>(null)
        val original = AdSlots.backend
        val observing = object : MusicAdBackend by BillAdBackend {
            override suspend fun native(activity: FragmentActivity, container: ViewGroup, position: String): Boolean {
                val shown = BillAdBackend.native(activity, container, position)
                result.set(shown)
                Log.i("MusicAdsVerification", "realBillNativeShown=$shown; position=$position")
                return shown
            }
        }
        instrumentation.runOnMainSync { AdSlots.backend = observing }
        try {
            ActivityScenario.launch<MainActivity>(Intent(instrumentation.targetContext, MainActivity::class.java)).use { scenario ->
                runBlocking { withTimeout(20_000) { AdSlots.ready.first { it } } }
                scenario.onActivity { activity ->
                    assertTrue("Remote HOME native switch is closed", AdSlots.isSwitchedOn(NativeSlot.HOME_BOTTOM.switchKey))
                    activity.setContent {
                        StreamPlayTheme {
                            MusicAdScreen(NativeSlot.HOME_BOTTOM) {
                                Box(Modifier.fillMaxSize().background(Color(0xFF101015)).padding(32.dp)) {
                                    Text("Music · native ad integration check", color = Color.White)
                                }
                            }
                        }
                    }
                }
                compose.waitUntil(45_000) { result.get() != null }
                compose.waitForIdle()
                val file = File(instrumentation.targetContext.getExternalFilesDir(null), "music-ads/real-native.png")
                file.parentFile!!.mkdirs()
                instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
                    file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                }
                // A completed no-fill is a valid SDK response, reported separately from actual fill.
                assertNotNull(result.get())
            }
        } finally {
            instrumentation.runOnMainSync { AdSlots.backend = original }
        }
    }
}

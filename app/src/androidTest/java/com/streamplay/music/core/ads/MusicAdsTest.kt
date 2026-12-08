package com.streamplay.music.core.ads

import android.content.Intent
import android.view.ViewGroup
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.streamplay.music.MainActivity
import com.streamplay.music.R
import com.streamplay.music.core.model.ArtistLink
import com.streamplay.music.core.model.Song
import com.streamplay.music.ui.components.SongRow
import com.streamplay.music.ui.app.AppNavigator
import com.streamplay.music.ui.navigation.ArtistDestination
import com.streamplay.source.model.RemotePlatform
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Synthetic fill/no-fill verifies host wiring; no production ad clicks or remote writes. */
class MusicAdsTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val originalBackend = AdSlots.backend
    private val originalEnabled = AdSlots.slotEnabled
    private val originalPaid = AdSlots.paidChannel
    private val fake = FakeAds()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before fun setup() {
        instrumentation.runOnMainSync {
            AdSlots.backend = fake
            AdSlots.slotEnabled = { it == NativeSlot.SETTINGS_BOTTOM.switchKey }
            AdSlots.paidChannel = { true }
            AdSlots.initialized()
        }
    }

    @After fun cleanup() {
        scenario?.close()
        instrumentation.runOnMainSync {
            AdSlots.backend = originalBackend
            AdSlots.slotEnabled = originalEnabled
            AdSlots.paidChannel = originalPaid
            AdSlots.configurationChanged()
        }
    }

    @Test fun switchesAndPaidAudienceGateAllKnownPositions() {
        instrumentation.runOnMainSync {
            AdSlots.slotEnabled = { true }
            AdSlots.paidChannel = { false }
            assertFalse(AdSlots.isSwitchedOn("unknown"))
            assertFalse(AdSlots.isSwitchedOn(NativeSlot.SETTINGS_BOTTOM.switchKey))
            assertFalse(AdSlots.isSwitchedOn(EntryInterstitial.FAVORITES.switchKey))
            assertFalse(AdSlots.isSwitchedOn(EntryInterstitial.ARTIST_FROM_LIST.switchKey))
            assertTrue(AdSlots.isSwitchedOn(NativeSlot.HOME_BOTTOM.switchKey))
            assertTrue(AdSlots.isSwitchedOn(EntryInterstitial.RECOMMENDED_MORE.switchKey))
            AdSlots.paidChannel = { true }
            assertTrue(AdSlots.isSwitchedOn(EntryInterstitial.ARTIST_FROM_LIST.switchKey))
            assertTrue(AdSlots.isSwitchedOn(EntryInterstitial.FAVORITES.switchKey))
            AdSlots.slotEnabled = { false }
            assertFalse(AdSlots.isSwitchedOn(EntryInterstitial.FAVORITES.switchKey))
        }
    }

    @Test fun noFillPreloadsAndReadyEntriesCanDisplayWithoutStartupOrSharedDelay() {
        launch()
        onActivitySuspend { activity ->
            AdSlots.slotEnabled = { true }
            fake.cached = false
            assertFalse(AdSlots.showInterstitial(activity, EntryInterstitial.PLAYLIST))
            assertEquals(1, fake.preloads)
            fake.cached = true
            fake.interstitialResult = false
            assertFalse(AdSlots.showInterstitial(activity, EntryInterstitial.PLAYLIST))
            fake.interstitialResult = true
            assertTrue(AdSlots.showInterstitial(activity, EntryInterstitial.PLAYLIST))
            assertTrue(AdSlots.showInterstitial(activity, EntryInterstitial.RECOMMENDED_MORE))
            assertTrue(AdSlots.showInterstitial(activity, EntryInterstitial.RECOMMENDED_MORE))
            assertEquals(listOf(EntryInterstitial.PLAYLIST.switchKey, EntryInterstitial.PLAYLIST.switchKey,
                EntryInterstitial.RECOMMENDED_MORE.switchKey, EntryInterstitial.RECOMMENDED_MORE.switchKey), fake.positions)
        }
    }

    @Test fun concurrentEntriesStayBlockedUntilCurrentDisplayCompletes() {
        launch()
        onActivitySuspend { activity ->
            AdSlots.slotEnabled = { true }
            val pending = CompletableDeferred<Unit>()
            fake.interstitialPending = pending
            coroutineScope {
                val first = async(start = CoroutineStart.UNDISPATCHED) {
                    AdSlots.showInterstitial(activity, EntryInterstitial.PLAYLIST)
                }
                try {
                    assertFalse(AdSlots.showInterstitial(activity, EntryInterstitial.RECOMMENDED_MORE))
                    assertEquals(listOf(EntryInterstitial.PLAYLIST.switchKey), fake.positions)
                    pending.complete(Unit)
                    assertTrue(first.await())
                    fake.interstitialPending = null
                    assertTrue(AdSlots.showInterstitial(activity, EntryInterstitial.RECOMMENDED_MORE))
                } finally {
                    pending.complete(Unit)
                }
            }
        }
    }

    @Test fun failuresAndCancellationReleaseFullscreenGuard() {
        launch()
        onActivitySuspend { activity ->
            AdSlots.slotEnabled = { true }
            fake.failure = IllegalStateException("synthetic SDK failure")
            assertFalse(AdSlots.showInterstitial(activity, EntryInterstitial.PLAYLIST))
            fake.failure = CancellationException("synthetic cancellation")
            try {
                AdSlots.showInterstitial(activity, EntryInterstitial.PLAYLIST)
                fail("Cancellation should propagate")
            } catch (_: CancellationException) { }
            fake.failure = null
            assertTrue(AdSlots.showInterstitial(activity, EntryInterstitial.PLAYLIST))
        }
    }

    @Test fun listArtistTapQueuesArtistPlacementWithoutPlayingSong() {
        val link = ArtistLink(RemotePlatform.AUDIUS, "test-artist", "Test Artist")
        val song = Song("AUDIUS:test", "Test Song", link.name, "https://example.invalid/song", artistLink = link)
        var plays = 0
        var placement: EntryInterstitial? = null
        launch()
        scenario!!.onActivity { activity ->
            activity.setContent {
                val nav = rememberNavController()
                val navigator = remember(nav) { AppNavigator(nav) }
                NavHost(navController = nav, startDestination = "songs") {
                    composable("songs") {
                        SongRow(song, false, onClick = { plays++ }, onArtist = { navigator.artist(it) })
                    }
                    composable<ArtistDestination> { entry ->
                        LaunchedEffect(entry) { placement = navigator.takeAd(entry.id) }
                        Text("Artist destination")
                    }
                }
            }
        }
        // Use actual pointer input: a semantic click would miss overlapping touch targets.
        compose.onNodeWithText(song.title, useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle { assertEquals(1, plays) }
        compose.onNodeWithText(song.artist, useUnmergedTree = true).performTouchInput { click() }
        compose.waitUntil(5_000) { placement != null }
        compose.runOnIdle {
            assertEquals(1, plays)
            assertEquals(EntryInterstitial.ARTIST_FROM_LIST, placement)
        }
    }

    @Test fun missingArtistLinkAndSelectionModeKeepTheRowAction() {
        val link = ArtistLink(RemotePlatform.AUDIUS, "test-artist", "Test Artist")
        val song = Song("AUDIUS:test", "Test Song", link.name, "https://example.invalid/song")
        val selecting = mutableStateOf(false)
        var rowClicks = 0
        var artistClicks = 0
        launch()
        scenario!!.onActivity { activity ->
            activity.setContent {
                SongRow(
                    song = if (selecting.value) song.copy(artistLink = link) else song,
                    isActive = false,
                    onClick = { rowClicks++ },
                    onArtist = if (selecting.value) null else { _ -> artistClicks++ },
                )
            }
        }
        compose.onNodeWithText(song.artist, useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle { selecting.value = true }
        compose.onNodeWithText(song.artist, useUnmergedTree = true).performTouchInput { click() }
        compose.runOnIdle {
            assertEquals(2, rowClicks)
            assertEquals(0, artistClicks)
        }
    }

    @Test fun favoritesNavigationRequestsLoadedInterstitialAfterDestinationResumes() {
        instrumentation.runOnMainSync {
            AdSlots.slotEnabled = { true }
        }
        launch()
        val label = instrumentation.targetContext.getString(R.string.home_favorite_songs)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(label).performScrollTo().performClick()
        compose.waitUntil(10_000) { fake.positions.isNotEmpty() }
        compose.runOnIdle {
            assertEquals(listOf(EntryInterstitial.FAVORITES.switchKey), fake.positions)
        }
    }

    @Test fun nativeFillReservesSpaceHidesForSelectionAndCleansOnExit() {
        val visible = mutableStateOf(true)
        launch()
        scenario!!.onActivity { activity ->
            activity.setContent {
                MusicAdScreen(NativeSlot.SETTINGS_BOTTOM, visible = visible.value) {
                    Box(Modifier.fillMaxSize().testTag("music-content")) { Text("Music content") }
                }
            }
        }
        compose.waitUntil(10_000) { fake.container?.height?.let { it > 0 } == true }
        capture("native-filled")
        val calls = fake.nativeCalls
        compose.runOnIdle { visible.value = false }
        compose.waitUntil(5_000) { fake.container?.height == 0 }
        compose.runOnIdle { visible.value = true }
        compose.waitUntil(5_000) { fake.container?.height?.let { it > 0 } == true }
        assertEquals(calls, fake.nativeCalls)
        scenario!!.onActivity { it.setContent { Text("Exited") } }
        compose.waitUntil(5_000) { fake.container?.childCount == 0 }
    }

    @Test fun nativeNoFillLeavesNoBlankSlotAndRetriesAfterConfigUpdate() {
        fake.nativeResult = false
        launch()
        scenario!!.onActivity { activity ->
            activity.setContent { MusicAdScreen(NativeSlot.SETTINGS_BOTTOM) { Text("Music content") } }
        }
        compose.waitUntil(10_000) { fake.nativeCalls > 0 }
        compose.runOnIdle {
            assertEquals(0, fake.container!!.height)
            assertEquals(0, fake.container!!.childCount)
            fake.nativeResult = true
            AdSlots.configurationChanged()
        }
        compose.waitUntil(5_000) { fake.container!!.height > 0 }
    }

    @Test fun leavingPageCancelsPendingNativeRequest() {
        fake.pending = CompletableDeferred()
        launch()
        scenario!!.onActivity { activity ->
            activity.setContent { MusicAdScreen(NativeSlot.SETTINGS_BOTTOM) { Text("Music content") } }
        }
        compose.waitUntil(10_000) { fake.nativeCalls > 0 }
        scenario!!.onActivity { it.setContent { Text("Exited") } }
        compose.waitUntil(5_000) { fake.cancelled }
        assertEquals(0, fake.container!!.childCount)
    }

    @Test fun reportRemoteConfigurationWithoutChangingBackend() {
        kotlinx.coroutines.runBlocking {
            val raw = net.corekit.core.utils.ConfigRemoteManager.getString("adRuntimeIdConfigJson", "").orEmpty()
            val config = runCatching { org.json.JSONObject(raw) }.getOrNull()
            val configured = listOf("admob", "gam", "pangle", "topon").filter { platform ->
                val item = config?.optJSONObject(platform)
                item != null && (item.optString("nativeId").isNotBlank() || item.optString("native_id").isNotBlank())
            }
            val switches = net.corekit.core.utils.ConfigRemoteManager.getString("ad_slot_switch", "").orEmpty()
            val slotConfig = runCatching { org.json.JSONObject(switches) }.getOrNull()
            val keys = NativeSlot.entries.map { it.switchKey } + EntryInterstitial.entries.map { it.switchKey }
            val counts = listOf("paid", "organic").associateWith { audience ->
                keys.count { slotConfig?.optJSONObject(audience)?.has(it) == true }
            }
            android.util.Log.i("MusicAdsVerification", "remoteAdConfigPresent=${config != null}; nativePlatforms=$configured; musicSwitchCounts=$counts")
        }
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(instrumentation.targetContext, MainActivity::class.java))
    }

    private fun onActivitySuspend(block: suspend (MainActivity) -> Unit) {
        val latch = CountDownLatch(1)
        var error: Throwable? = null
        scenario!!.onActivity { activity ->
            activity.lifecycleScope.launch {
                try { block(activity) } catch (failure: Throwable) { error = failure } finally { latch.countDown() }
            }
        }
        assertTrue(latch.await(15, TimeUnit.SECONDS))
        error?.let { throw it }
    }

    private fun capture(name: String) {
        val file = File(instrumentation.targetContext.getExternalFilesDir(null), "music-ads/$name.png")
        file.parentFile!!.mkdirs()
        instrumentation.uiAutomation.takeScreenshot()?.let { bitmap ->
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }

    private class FakeAds : MusicAdBackend {
        @Volatile var nativeCalls = 0
        @Volatile var container: ViewGroup? = null
        var nativeResult = true
        var pending: CompletableDeferred<Unit>? = null
        @Volatile var cancelled = false
        var cached = true
        var preloads = 0
        var interstitialResult = true
        var interstitialPending: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        val positions = mutableListOf<String>()
        override suspend fun native(activity: FragmentActivity, container: ViewGroup, position: String): Boolean {
            this.container = container
            nativeCalls++
            try { pending?.await() } catch (cancel: CancellationException) { cancelled = true; throw cancel }
            if (nativeResult) container.addView(TextView(activity).apply { text = "Ad · test creative" })
            return nativeResult
        }
        override fun interstitialReady() = cached
        override fun preload(activity: FragmentActivity) { preloads++ }
        override suspend fun interstitial(activity: FragmentActivity, position: String): Boolean {
            failure?.let { throw it }
            positions += position
            interstitialPending?.await()
            return interstitialResult
        }
    }
}

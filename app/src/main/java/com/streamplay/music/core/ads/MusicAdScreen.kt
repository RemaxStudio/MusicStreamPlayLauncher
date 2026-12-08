package com.streamplay.music.core.ads

import android.view.ViewGroup
import com.google.android.libraries.ads.mobile.sdk.common.BaseAdAssetViewContainer
import android.view.View
import android.widget.FrameLayout
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CancellationException

/** Allocates space only after fill, keeping both music content and mini player above the ad. */
@Composable
fun MusicAdScreen(
    slot: NativeSlot,
    eligible: Boolean = true,
    visible: Boolean = true,
    content: @Composable () -> Unit,
) {
    val activity = LocalActivity.current as? FragmentActivity
    val owner = LocalLifecycleOwner.current
    val revision by AdSlots.revision.collectAsStateWithLifecycle()
    val ready by AdSlots.ready.collectAsStateWithLifecycle()
    val enabled = ready && eligible && AdSlots.isSwitchedOn(slot.switchKey)
    val holder = remember(activity, slot) { activity?.let { FrameLayout(it).apply { visibility = View.GONE } } }
    var filled by remember(holder) { mutableStateOf(false) }
    var resumed by remember(owner) { mutableStateOf(false) }
    var attemptedRevision by remember(holder) { mutableStateOf<Int?>(null) }

    LaunchedEffect(holder, enabled, revision, owner) {
        if (holder == null || activity == null) return@LaunchedEffect
        if (!enabled) {
            filled = false
            holder.releaseAdViews()
            holder.visibility = View.GONE
            attemptedRevision = null
            return@LaunchedEffect
        }
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            resumed = true
            try {
                if (!filled && attemptedRevision != revision) {
                    attemptedRevision = revision
                    filled = AdSlots.native(activity, holder, slot)
                    if (!filled) holder.releaseAdViews()
                }
                awaitCancellation()
            } catch (cancelled: CancellationException) {
                if (!filled) {
                    attemptedRevision = null
                    holder.releaseAdViews()
                }
                throw cancelled
            } finally {
                resumed = false
                holder.visibility = View.GONE
            }
        }
    }
    DisposableEffect(holder) {
        onDispose {
            holder?.visibility = View.GONE
            holder?.releaseAdViews()
        }
    }
    val show = filled && enabled && visible && resumed
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        if (holder != null) {
            Box(if (show) Modifier.fillMaxWidth().navigationBarsPadding() else Modifier.fillMaxWidth()) {
                AndroidView(
                    factory = { holder },
                    modifier = Modifier.fillMaxWidth().height(if (show) 60.dp else 0.dp),
                    update = { it.visibility = if (show) View.VISIBLE else View.GONE },
                    onRelease = { it.releaseAdViews() },
                )
            }
        }
    }
}

/** bill owns ad objects until Activity destruction; release public Google view resources here. */
private fun ViewGroup.releaseAdViews() {
    for (index in childCount - 1 downTo 0) {
        val child = getChildAt(index)
        if (child is BaseAdAssetViewContainer) child.destroy()
        else if (child is ViewGroup) child.releaseAdViews()
    }
    removeAllViews()
}

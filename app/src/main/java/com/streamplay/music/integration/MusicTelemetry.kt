package com.streamplay.music.integration

import android.util.Log
import com.streamplay.music.BuildConfig
import com.streamplay.music.core.telemetry.BufferedTelemetrySink
import com.streamplay.music.core.telemetry.Telemetry
import com.streamplay.music.glass.GlassSdk
import net.corekit.core.report.ReportDataManager

/** Uses the same Glass reporting channel as the launcher guide. */
internal object MusicTelemetry {
    private const val TAG = "MusicTelemetry"
    private sealed interface Submission {
        val label: String
        data class Event(val name: String, val params: Map<String, Any>) : Submission {
            override val label: String get() = "$name params=$params"
        }
        data class CommonParams(val params: Map<String, Any>) : Submission {
            override val label = "common properties"
        }
        data class UserParams(val params: Map<String, Any>) : Submission {
            override val label = "user properties"
        }
    }

    private val sink = BufferedTelemetrySink<Submission>(
        submit = { submission ->
            when (submission) {
                is Submission.Event -> GlassSdk.trackEvent(submission.name, submission.params)
                is Submission.CommonParams -> GlassSdk.setAnalyticsSuperProperties(submission.params)
                is Submission.UserParams -> GlassSdk.setAnalyticsUserProperties(submission.params)
            }
            // Submission is not a server acknowledgement.
            if (BuildConfig.DEBUG) Log.d(TAG, "Submitted to Glass: ${submission.label}")
        },
        onFailure = { submission, error -> Log.e(TAG, "Submission failed: ${submission.label}", error) },
        onOverflow = { submission -> Log.w(TAG, "Startup queue full; dropped oldest: ${submission.label}") },
    )
    private val billReporter = GlassBillReporter(
        report = { name, params -> sink(Submission.Event(name, params)) },
        commonParams = { sink(Submission.CommonParams(it)) },
        userParams = { sink(Submission.UserParams(it)) },
    )

    fun install() {
        Telemetry.sink = { event -> sink(Submission.Event(event.name, event.params.toMap())) }
        // Own the app's public core reporting manager; Glass owns its internal analytics SDK.
        // Register before MusicAdInitializer starts so load and bidding events are also retained.
        ReportDataManager.setReporters(listOf(billReporter))
        if (BuildConfig.DEBUG) Log.d(TAG, "Business events and bill ThinkingData reporter bound to Glass; buffering until initialization succeeds")
    }

    fun onSdkReady() {
        sink.onReady()
        if (BuildConfig.DEBUG) Log.d(TAG, "Glass ready; startup events submitted")
    }
}

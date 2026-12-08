package com.streamplay.music.core.telemetry

/** Keeps startup events until the SDK is ready; delivery after submission belongs to the SDK. */
internal class BufferedTelemetrySink<T>(
    private val submit: (T) -> Unit,
    private val onFailure: (T, Exception) -> Unit,
    private val onOverflow: (T) -> Unit,
    private val capacity: Int = 100,
) : (T) -> Unit {
    private val pending = ArrayDeque<T>()
    private var ready = false

    init { require(capacity > 0) }

    @Synchronized
    override fun invoke(event: T) {
        if (ready) {
            submitSafely(event)
        } else {
            if (pending.size == capacity) onOverflow(pending.removeFirst())
            pending.addLast(event)
        }
    }

    @Synchronized
    fun onReady() {
        if (ready) return
        ready = true
        while (pending.isNotEmpty()) submitSafely(pending.removeFirst())
    }

    private fun submitSafely(event: T) {
        try {
            submit(event)
        } catch (error: Exception) {
            onFailure(event, error)
        }
    }
}

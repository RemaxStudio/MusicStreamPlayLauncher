package com.streamplay.music.core.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferedTelemetrySinkTest {
    @Test fun `startup events wait for readiness and flush once in order`() {
        val submitted = mutableListOf<TelemetryEvent>()
        val sink = BufferedTelemetrySink(submitted::add, { _, error -> throw error }, { error("Unexpected overflow") })
        val home = ScreenViewed(Screen.HOME)
        val search = ScreenViewed(Screen.SEARCH)
        val player = ScreenViewed(Screen.PLAYER)

        sink(home)
        sink(search)
        assertTrue(submitted.isEmpty())
        sink.onReady()
        sink.onReady()
        sink(player)

        assertEquals(listOf(home, search, player), submitted)
    }

    @Test fun `submission failure is reported without blocking remaining events`() {
        val submitted = mutableListOf<TelemetryEvent>()
        val failures = mutableListOf<TelemetryEvent>()
        val home = ScreenViewed(Screen.HOME)
        val search = ScreenViewed(Screen.SEARCH)
        val sink = BufferedTelemetrySink<TelemetryEvent>(
            submit = { if (it == home) error("SDK failure") else submitted.add(it) },
            onFailure = { event, _ -> failures.add(event) },
            onOverflow = { error("Unexpected overflow") },
        )

        sink(home)
        sink(search)
        sink.onReady()
        sink(home)
        sink(search)

        assertEquals(listOf(home, home), failures)
        assertEquals(listOf(search, search), submitted)
    }

    @Test fun `initialization that never completes has a bounded observable queue`() {
        val submitted = mutableListOf<TelemetryEvent>()
        val dropped = mutableListOf<TelemetryEvent>()
        val sink = BufferedTelemetrySink(submitted::add, { _, error -> throw error }, dropped::add, capacity = 2)
        val home = ScreenViewed(Screen.HOME)
        val search = ScreenViewed(Screen.SEARCH)
        val player = ScreenViewed(Screen.PLAYER)

        sink(home)
        sink(search)
        sink(player)
        assertTrue(submitted.isEmpty())
        assertEquals(listOf(home), dropped)
        sink.onReady()
        assertEquals(listOf(search, player), submitted)
    }
}

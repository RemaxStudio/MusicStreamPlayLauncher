package com.streamplay.music.integration

import net.corekit.core.report.ReportDataManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassBillReporterTest {
    @After fun cleanup() = ReportDataManager.setReporters(emptyList())

    @Test fun `broadcast load events and ThinkingData-only impressions both reach the bridge`() {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        val reporter = GlassBillReporter({ name, params -> events.add(name to params) }, {}, {})
        ReportDataManager.setReporters(listOf(reporter))
        val params = mapOf(
            "position" to "home_bottom_native", "ad_platform" to "Admob",
            "value" to 0.000047, "currency" to "USD", "number" to 1,
        )

        ReportDataManager.reportData("ad_loaded", params)
        ReportDataManager.reportDataByName("ThinkingData", "ad_impression", params)
        ReportDataManager.reportDataByName("Firebase", "ad_impression", params)

        assertTrue(ReportDataManager.isInitialized())
        assertEquals(listOf("ad_loaded" to params, "ad_impression" to params), events)
    }

    @Test fun `repeat registration does not duplicate an ad event`() {
        val names = mutableListOf<String>()
        val reporter = GlassBillReporter({ name, _ -> names.add(name) }, {}, {})
        repeat(2) { ReportDataManager.setReporters(listOf(reporter)) }
        ReportDataManager.reportDataByName("ThinkingData", "ad_impression", emptyMap())
        assertEquals(listOf("ad_impression"), names)
    }

    @Test fun `events and profile updates snapshot mutable SDK parameter maps`() {
        val events = mutableListOf<Map<String, Any>>()
        val common = mutableListOf<Map<String, Any>>()
        val users = mutableListOf<Map<String, Any>>()
        ReportDataManager.setReporters(listOf(GlassBillReporter(
            { _, params -> events.add(params) }, common::add, users::add,
        )))
        val params = mutableMapOf<String, Any>("channel" to "paid")
        ReportDataManager.setCommonParams(params)
        ReportDataManager.setUserParams(params)
        ReportDataManager.reportData("ad_start_load", params)
        params["channel"] = "organic"

        assertEquals(listOf(mapOf("channel" to "paid")), common)
        assertEquals(common, users)
        assertEquals(common, events)
    }
}

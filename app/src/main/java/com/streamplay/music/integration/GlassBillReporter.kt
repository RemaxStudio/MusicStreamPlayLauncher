package com.streamplay.music.integration

import net.corekit.core.report.ReporterData

/** bill routes impressions specifically to a reporter named ThinkingData. */
internal class GlassBillReporter(
    private val report: (String, Map<String, Any>) -> Unit,
    private val commonParams: (Map<String, Any>) -> Unit,
    private val userParams: (Map<String, Any>) -> Unit,
) : ReporterData {
    override fun getName(): String = "ThinkingData"

    override fun reportData(eventName: String, data: Map<String, Any>) = report(eventName, data.toMap())

    override fun setCommonParams(params: Map<String, Any>) = commonParams(params.toMap())

    override fun setUserParams(params: Map<String, Any>) = userParams(params.toMap())
}

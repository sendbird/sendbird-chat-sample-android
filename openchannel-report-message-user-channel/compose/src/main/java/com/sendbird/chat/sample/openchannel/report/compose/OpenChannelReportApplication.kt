package com.sendbird.chat.sample.openchannel.report.compose

import com.sendbird.chat.compose.SampleApplication

class OpenChannelReportApplication : SampleApplication() {
    override fun createCustomization() = ReportCustomization(this)
}

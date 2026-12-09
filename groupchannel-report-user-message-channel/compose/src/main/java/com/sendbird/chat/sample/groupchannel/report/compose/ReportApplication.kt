package com.sendbird.chat.sample.groupchannel.report.compose

import com.sendbird.chat.compose.SampleApplication

class ReportApplication : SampleApplication() {
    override fun createCustomization() = ReportCustomization(this)
}

package com.sendbird.chat.sample.openchannel.structureddata.compose

import com.sendbird.chat.compose.SampleApplication

class OpenChannelStructuredDataApplication : SampleApplication() {
    override fun createCustomization() = StructuredDataCustomization()
}

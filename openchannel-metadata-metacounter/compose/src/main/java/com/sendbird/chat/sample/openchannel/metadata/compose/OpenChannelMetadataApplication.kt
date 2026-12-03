package com.sendbird.chat.sample.openchannel.metadata.compose

import com.sendbird.chat.compose.SampleApplication

class OpenChannelMetadataApplication : SampleApplication() {
    override fun createCustomization() = MetadataCustomization()
}

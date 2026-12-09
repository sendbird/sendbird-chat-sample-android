package com.sendbird.chat.sample.openchannel.categorizemessages.compose

import com.sendbird.chat.compose.SampleApplication

class CategorizeMessagesApplication : SampleApplication() {
    override fun createCustomization() = CategorizeMessagesCustomization(this)
}

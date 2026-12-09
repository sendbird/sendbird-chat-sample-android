package com.sendbird.chat.sample.groupchannel.categorizemessage.compose

import com.sendbird.chat.compose.SampleApplication

class CategorizeMessageApplication : SampleApplication() {
    override fun createCustomization() = CategorizeMessageCustomization(this)
}

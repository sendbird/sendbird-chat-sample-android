package com.sendbird.chat.sample.groupchannel.freeze.compose

import com.sendbird.chat.compose.SampleApplication

class FreezeUnfreezeApplication : SampleApplication() {
    override fun createCustomization() = FreezeCustomization(this)
}

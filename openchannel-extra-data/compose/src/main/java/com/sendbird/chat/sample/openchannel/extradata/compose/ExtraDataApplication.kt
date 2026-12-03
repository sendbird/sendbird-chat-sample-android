package com.sendbird.chat.sample.openchannel.extradata.compose

import com.sendbird.chat.compose.SampleApplication

class ExtraDataApplication : SampleApplication() {
    override fun createCustomization() = ExtraDataCustomization(this)
}

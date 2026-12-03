package com.sendbird.chat.sample.groupchannel.mute.compose

import com.sendbird.chat.compose.SampleApplication

class MuteUserApplication : SampleApplication() {
    override fun createCustomization() = MuteUserCustomization()
}

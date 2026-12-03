package com.sendbird.chat.sample.groupchannel.updateoperator.compose

import com.sendbird.chat.compose.SampleApplication

class UpdateMessageOperatorApplication : SampleApplication() {
    override fun createCustomization() = UpdateMessageOperatorCustomization(this)
}

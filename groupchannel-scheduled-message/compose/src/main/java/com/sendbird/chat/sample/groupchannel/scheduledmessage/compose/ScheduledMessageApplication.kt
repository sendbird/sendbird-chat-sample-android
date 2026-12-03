package com.sendbird.chat.sample.groupchannel.scheduledmessage.compose

import com.sendbird.chat.compose.SampleApplication

class ScheduledMessageApplication : SampleApplication() {
    override fun createCustomization() = ScheduledMessageCustomization()
}

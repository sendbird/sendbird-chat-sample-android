package com.sendbird.chat.sample.groupchannel.polls.compose

import com.sendbird.chat.compose.SampleApplication

class PollsApplication : SampleApplication() {
    override fun createCustomization() = PollsCustomization()
}

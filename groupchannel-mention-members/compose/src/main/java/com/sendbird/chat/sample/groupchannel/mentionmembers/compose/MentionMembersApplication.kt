package com.sendbird.chat.sample.groupchannel.mentionmembers.compose

import com.sendbird.chat.compose.SampleApplication

class MentionMembersApplication : SampleApplication() {
    override fun createCustomization() = MentionMembersCustomization(this)
}

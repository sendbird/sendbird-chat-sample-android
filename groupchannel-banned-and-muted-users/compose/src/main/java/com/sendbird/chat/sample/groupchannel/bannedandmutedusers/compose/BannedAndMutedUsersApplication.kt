package com.sendbird.chat.sample.groupchannel.bannedandmutedusers.compose

import com.sendbird.chat.compose.SampleApplication

class BannedAndMutedUsersApplication : SampleApplication() {
    override fun createCustomization() = BannedAndMutedUsersCustomization()
}

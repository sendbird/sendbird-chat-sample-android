package com.sendbird.chat.sample.openchannel.profileimage.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

/**
 * The shared app already changes the profile image of the current user: see the settings screen in
 * composecommonmodule (`SettingsScreen.kt` and `SettingsViewModel.changeProfileImage`). Open chats
 * show the profile images of the senders next to their messages (`MessageList.kt`).
 */
class OpenChannelProfileImageApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}

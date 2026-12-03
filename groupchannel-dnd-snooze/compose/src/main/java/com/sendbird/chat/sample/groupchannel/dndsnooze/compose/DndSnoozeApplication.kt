package com.sendbird.chat.sample.groupchannel.dndsnooze.compose

import com.sendbird.chat.compose.SampleApplication

/**
 * Adds snoozing, which turns off push notifications until a time the user picks. Do Not Disturb, a
 * daily time range without push notifications, is already in the shared settings screen: see
 * composecommonmodule's `ui/settings/SettingsScreen.kt` and `data/DoNotDisturb.kt`.
 */
class DndSnoozeApplication : SampleApplication() {
    override fun createCustomization() = SnoozeCustomization()
}

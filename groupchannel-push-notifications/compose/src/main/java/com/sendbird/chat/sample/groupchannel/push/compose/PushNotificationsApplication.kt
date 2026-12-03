package com.sendbird.chat.sample.groupchannel.push.compose

import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.push.PushSupport
import com.sendbird.chat.sample.groupchannel.push.compose.push.FcmPushSupport

/**
 * The shared group channel app with push notifications. The settings screen of the shared app turns
 * the pushes of the user on and off, hides message previews and sets Do Not Disturb.
 */
class PushNotificationsApplication : SampleApplication() {
    override fun createPushSupport(): PushSupport = FcmPushSupport()
}

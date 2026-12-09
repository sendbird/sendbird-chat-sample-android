package com.sendbird.chat.sample.groupchannel.localcaching.ui

import com.sendbird.android.LogLevel
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.InitResultHandler
import com.sendbird.android.params.InitParams
import com.sendbird.chat.module.ui.base.BaseApplication
import com.sendbird.chat.module.ui.base.SENDBIRD_APP_ID

/**
 * Turns local caching on with InitParams.useCaching. The SDK then keeps the channels and messages
 * of the current user in a database on the device. The collections of the screens show them at
 * once and while offline, keep the pending and failed messages across app restarts, and fill in
 * what was missed once connected. connect() also logs in with the cached user while offline.
 */
class CachingApplication : BaseApplication() {

    override fun sendbirdChatInit() {
        val initParams = InitParams(SENDBIRD_APP_ID, applicationContext, useCaching = true)
        initParams.logLevel = LogLevel.ERROR
        SendbirdChat.init(
            initParams,
            object : InitResultHandler {
                // The database of an older SDK version is being migrated, which can take a while.
                // onInitSucceed() or onInitFailed() follows.
                override fun onMigrationStarted() = Unit

                // The SDK turns local caching off, and the app still works without it, unless the
                // SDK could not start. onInitFinished() then runs init again.
                override fun onInitFailed(e: SendbirdException) {
                    onInitFinished(e)
                }

                override fun onInitSucceed() {
                    onInitFinished()
                }
            })
    }
}

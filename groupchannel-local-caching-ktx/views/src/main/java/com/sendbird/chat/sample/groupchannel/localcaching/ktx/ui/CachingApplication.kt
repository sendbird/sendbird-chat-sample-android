package com.sendbird.chat.sample.groupchannel.localcaching.ktx.ui

import com.sendbird.android.LogLevel
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.ktx.InitResult
import com.sendbird.android.ktx.extension.initFlow
import com.sendbird.android.params.InitParams
import com.sendbird.chat.module.ui.base.BaseApplication
import com.sendbird.chat.module.ui.base.SENDBIRD_APP_ID
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/** Turns local caching on with InitParams.useCaching, and initializes the SDK with initFlow(). */
class CachingApplication : BaseApplication() {
    /** For work that must finish even when the screen that started it is gone. */
    val appScope = MainScope()

    override fun sendbirdChatInit() {
        val initParams = InitParams(SENDBIRD_APP_ID, applicationContext, useCaching = true)
        initParams.logLevel = LogLevel.ERROR
        // Collects right away so that init() has been called when onCreate() returns. A screen
        // restored by the system connects from its onCreate(), and connect() throws before init().
        appScope.launch(Dispatchers.Main.immediate, start = CoroutineStart.UNDISPATCHED) {
            SendbirdChat.initFlow(initParams)
                // A failed init turns local caching off, and the app still works without it, unless
                // the SDK could not start. onInitFinished() then runs init again.
                .catch { e -> onInitFinished(e as? SendbirdException) }
                .collect { result ->
                    when (result) {
                        // The database of an older SDK version is being migrated, which can take a
                        // while. Success or a failure follows.
                        InitResult.Migrating -> Unit
                        InitResult.Success -> onInitFinished()
                    }
                }
        }
    }
}

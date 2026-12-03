package com.sendbird.chat.module.ui.base

import android.app.Application
import android.content.Intent
import com.sendbird.android.LogLevel
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.InitResultHandler
import com.sendbird.android.params.InitParams
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import com.sendbird.chat.module.utils.showToast
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

const val SENDBIRD_APP_ID = "9636C4B7-4F4E-4024-A076-B531C21EF4AF" // US-1 Demo

open class BaseApplication : Application() {
    private val _isInitialized = MutableStateFlow(false)

    /** True once SendbirdChat.init() has finished, whether it succeeded or not. */
    val isInitialized: StateFlow<Boolean> = _isInitialized.asStateFlow()

    /** For the samples that override [sendbirdChatInit]. Call it once the init has finished. */
    protected fun onInitFinished() {
        _isInitialized.value = true
    }

    override fun onCreate() {
        super.onCreate()
        SharedPreferenceUtils.init(applicationContext)
        sendbirdChatInit()
        MainScope().launch {
            ChatSession.rejections.collect { e ->
                showToast("${e.message}")
                // Closes every screen of the rejected user.
                val intent = Intent(this@BaseApplication, BaseSignUpActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(intent)
            }
        }
    }

    open fun sendbirdChatInit() {
        val initParams = InitParams(SENDBIRD_APP_ID, applicationContext, true)
        initParams.logLevel = LogLevel.ERROR
        SendbirdChat.init(
            initParams,
            object : InitResultHandler {
                // With useCaching, a failed init turns local caching off, and the app still works.
                override fun onInitFailed(e: SendbirdException) = onInitFinished()

                // Not called without useCaching.
                override fun onMigrationStarted() = Unit

                override fun onInitSucceed() = onInitFinished()
            })
    }

    /**
     * Called at logout while still connected. The push notification samples remove this device's
     * push token here. Logout waits for [onFinished], so call it once in every case: when done, when
     * it failed, and when the server does not answer in time.
     */
    open fun unregisterPushToken(onFinished: () -> Unit) {
        onFinished()
    }

}

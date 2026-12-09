package com.sendbird.chat.module.ui.base

import android.app.Application
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.sendbird.android.LogLevel
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdError
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.InitResultHandler
import com.sendbird.android.params.InitParams
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.InitState
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import com.sendbird.chat.module.utils.showToast
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

const val SENDBIRD_APP_ID = "9636C4B7-4F4E-4024-A076-B531C21EF4AF" // US-1 Demo

open class BaseApplication : Application() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var initAttempts = 0

    /**
     * For the samples that override [sendbirdChatInit]. Call it on the main thread once each init has
     * finished, with the error of a failed one.
     *
     * When the SDK could not start, it reports ERR_INITIALIZATION_CANCELED and asks to call init()
     * again, which this does a few times, waiting longer each time. Until then connect() throws.
     * Other failures turn local caching off, and the app still works.
     */
    protected fun onInitFinished(e: SendbirdException? = null) {
        // After ERR_INITIALIZATION_CANCELED, the SDK can report success for the next init() with the
        // same params without having started, and connect() then throws. isInitialized tells.
        if (e?.code != SendbirdError.ERR_INITIALIZATION_CANCELED && SendbirdChat.isInitialized) {
            initAttempts = 0
            ChatSession.onInitStateChanged(InitState.Finished, ::restartInit)
            onSdkReady()
            return
        }
        val error = e ?: SendbirdException(
            "SendbirdChat.init() finished, but the SDK did not start.",
            SendbirdError.ERR_INITIALIZATION_CANCELED,
        )
        Log.w(TAG, "SendbirdChat.init() could not start the SDK", error)
        initAttempts++
        if (initAttempts < MAX_INIT_ATTEMPTS) {
            mainHandler.postDelayed(::sendbirdChatInit, INIT_RETRY_DELAY_MS shl (initAttempts - 1))
        } else {
            initAttempts = 0
            ChatSession.onInitStateChanged(InitState.Failed(error), ::restartInit)
        }
    }

    private fun restartInit() {
        ChatSession.onInitStateChanged(InitState.Running, ::restartInit)
        sendbirdChatInit()
    }

    /** Called on the main thread each time init has finished and the SDK can be used. */
    protected open fun onSdkReady() = Unit

    override fun onCreate() {
        super.onCreate()
        SharedPreferenceUtils.init(applicationContext)
        ChatSession.onInitStateChanged(InitState.Running, ::restartInit)
        sendbirdChatInit()
        MainScope().launch {
            ChatSession.rejections.collect { e ->
                ChatSession.deleteUserFiles(this@BaseApplication)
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
                override fun onInitFailed(e: SendbirdException) = onInitFinished(e)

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

    private companion object {
        const val TAG = "BaseApplication"
        const val MAX_INIT_ATTEMPTS = 3
        const val INIT_RETRY_DELAY_MS = 1000L
    }
}

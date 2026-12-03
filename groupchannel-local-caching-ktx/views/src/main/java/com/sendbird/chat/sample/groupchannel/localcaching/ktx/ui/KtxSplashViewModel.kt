package com.sendbird.chat.sample.groupchannel.localcaching.ktx.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.ktx.extension.awaitConnect
import com.sendbird.chat.module.ui.base.SplashResult
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Logs the saved user in with awaitConnect() of sendbird-chat-ktx. */
class KtxSplashViewModel(application: Application) : AndroidViewModel(application) {

    private val _result = MutableStateFlow<SplashResult?>(null)
    val result: StateFlow<SplashResult?> = _result.asStateFlow()

    private var loginJob: Job? = null

    /**
     * With local caching, awaitConnect() also returns the user while offline when the user has
     * connected on this device before, with AuthUser.socketConnected false. The SDK then keeps
     * connecting by itself, and the app shows the cached channels meanwhile.
     */
    fun login() {
        if (loginJob != null || _result.value != null) return
        val userId = SharedPreferenceUtils.userId
        if (userId.isNullOrBlank()) {
            _result.value = SplashResult(SplashResult.Next.SIGN_UP)
            return
        }

        loginJob = viewModelScope.launch {
            _result.value = try {
                SendbirdChat.awaitConnect(userId)
                SplashResult(SplashResult.Next.MAIN)
            } catch (e: SendbirdException) {
                if (ChatSession.isRejected(e)) {
                    // Logging in again with this user cannot succeed, so another user must sign in.
                    SharedPreferenceUtils.clear()
                    SplashResult(SplashResult.Next.SIGN_UP, e.message)
                } else {
                    SplashResult(SplashResult.Next.CLOSE, e.message)
                }
            }
        }
    }
}

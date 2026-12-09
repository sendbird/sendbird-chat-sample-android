package com.sendbird.chat.module.ui.base

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Where the splash screen goes once the saved user has logged in, or failed to. */
data class SplashResult(val next: Next, val error: String? = null) {
    enum class Next { SIGN_UP, MAIN, CLOSE }
}

class SplashViewModel(application: Application) : AndroidViewModel(application) {

    private val _isReady = MutableStateFlow(false)

    /** True once the SDK is initialized and the splash has been shown for a moment. */
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _result = MutableStateFlow<SplashResult?>(null)
    val result: StateFlow<SplashResult?> = _result.asStateFlow()

    private var isLoggingIn = false

    /** Set when the SDK could not start. */
    private var initError: SendbirdException? = null

    init {
        ChatSession.whenInitialized { e ->
            initError = e
            viewModelScope.launch {
                delay(SPLASH_DURATION_MS)
                _isReady.value = true
            }
        }
    }

    /**
     * With local caching, connect() also returns the user while offline when the user has connected
     * on this device before. The SDK then keeps connecting by itself, and the app shows the cached
     * channels meanwhile.
     */
    fun login() {
        if (isLoggingIn || _result.value != null) return
        initError?.let { e ->
            // The app closes, and init runs again when it is opened.
            _result.value = SplashResult(SplashResult.Next.CLOSE, e.message)
            return
        }
        val userId = SharedPreferenceUtils.userId
        if (userId.isNullOrBlank()) {
            _result.value = SplashResult(SplashResult.Next.SIGN_UP)
            return
        }

        isLoggingIn = true
        SendbirdChat.connect(userId) { user, e ->
            isLoggingIn = false
            _result.value = when {
                user != null -> SplashResult(SplashResult.Next.MAIN)
                // Logging in again with this user cannot succeed, so another user must sign in.
                ChatSession.isRejected(e) -> {
                    SharedPreferenceUtils.clear()
                    ChatSession.deleteUserFiles(getApplication())
                    SplashResult(SplashResult.Next.SIGN_UP, e?.message)
                }
                else -> SplashResult(SplashResult.Next.CLOSE, e?.message)
            }
        }
    }

    private companion object {
        const val SPLASH_DURATION_MS = 1000L
    }
}

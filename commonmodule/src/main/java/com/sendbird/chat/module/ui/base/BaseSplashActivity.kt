package com.sendbird.chat.module.ui.base

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatActivity
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdError
import com.sendbird.android.exception.SendbirdException
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import com.sendbird.chat.module.utils.showToast

open class BaseSplashActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as BaseApplication).initLiveData.observe(this) {
            if (it) {
                startTimer()
            }
        }
    }

    private fun startTimer() {
        Handler(Looper.getMainLooper()).postDelayed({
            checkUserId()
        }, 1000)
    }

    open fun checkUserId() {
        val userId = SharedPreferenceUtils.userId
        if (userId.isNullOrBlank()) {
            openSignUp()
        } else {
            SendbirdChat.connect(userId, SharedPreferenceUtils.accessToken) { _, e ->
                if (e != null) {
                    onConnectFailed(e)
                    return@connect
                }
                val intent = Intent("$packageName.MAIN")
                startActivity(intent)
                finish()
            }
        }
    }

    protected fun openSignUp() {
        startActivity(Intent(this, BaseSignUpActivity::class.java))
        finish()
    }

    /**
     * The server refuses the saved user, for example when the access token expired or was revoked.
     * That user signs in again.
     */
    protected fun onConnectFailed(e: Throwable) {
        if (e is SendbirdException && e.code in REFUSED_USER_ERRORS) {
            SharedPreferenceUtils.userId = null
            SharedPreferenceUtils.accessToken = null
            openSignUp()
            return
        }
        showToast("$e")
        finish()
    }

    private companion object {
        val REFUSED_USER_ERRORS = setOf(
            SendbirdError.ERR_USER_DEACTIVATED,
            SendbirdError.ERR_USER_NOT_EXIST,
            SendbirdError.ERR_TOKEN_EXPIRED,
            SendbirdError.ERR_INVALID_TOKEN,
            SendbirdError.ERR_SESSION_TOKEN_REVOKED,
        )
    }
}

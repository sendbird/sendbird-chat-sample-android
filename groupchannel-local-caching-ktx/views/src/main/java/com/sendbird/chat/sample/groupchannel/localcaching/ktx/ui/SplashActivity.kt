package com.sendbird.chat.sample.groupchannel.localcaching.ktx.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import com.sendbird.chat.module.ui.base.BaseSignUpActivity
import com.sendbird.chat.module.ui.base.BaseSplashActivity
import com.sendbird.chat.module.ui.base.SplashResult
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.showToast
import kotlinx.coroutines.flow.filterNotNull

/**
 * The base screen waits for the init and calls [checkUserId], also again after a recreation, which
 * the view model ignores while the login runs or once it has finished.
 */
class SplashActivity : BaseSplashActivity() {
    private val ktxViewModel: KtxSplashViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        collectWhileStarted(ktxViewModel.result.filterNotNull()) { result ->
            result.error?.let { showToast(it) }
            when (result.next) {
                SplashResult.Next.SIGN_UP -> startActivity(Intent(this, BaseSignUpActivity::class.java))
                SplashResult.Next.MAIN -> startActivity(Intent("$packageName.MAIN").setPackage(packageName))
                SplashResult.Next.CLOSE -> Unit
            }
            finish()
        }
    }

    override fun checkUserId() {
        ktxViewModel.login()
    }
}

package com.sendbird.chat.module.ui.base

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.showToast
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

open class BaseSplashActivity : AppCompatActivity() {
    private val viewModel: SplashViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            viewModel.isReady.first { it }
            checkUserId()
        }
        collectWhileStarted(viewModel.result.filterNotNull()) { result ->
            result.error?.let { showToast(it) }
            when (result.next) {
                SplashResult.Next.SIGN_UP -> startActivity(Intent(this, BaseSignUpActivity::class.java))
                SplashResult.Next.MAIN -> startActivity(Intent("$packageName.MAIN").setPackage(packageName))
                SplashResult.Next.CLOSE -> Unit
            }
            finish()
        }
    }

    /** Logs the saved user in, or opens the sign-up screen when there is none. */
    open fun checkUserId() {
        viewModel.login()
    }
}

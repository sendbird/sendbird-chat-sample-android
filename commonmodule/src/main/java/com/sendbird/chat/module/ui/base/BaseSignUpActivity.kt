package com.sendbird.chat.module.ui.base

import android.content.Intent
import android.os.Bundle
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.sendbird.chat.module.databinding.ActivitySignUpBinding
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast

class BaseSignUpActivity : AppCompatActivity() {
    private val viewModel: SignUpViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySignUpBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.buttonSignin.setOnClickListener {
            viewModel.signIn(binding.tagEdittextUserId.getText())
        }

        collectWhileStarted(viewModel.isConnecting, ProgressIndicator(this)::setShowing)
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is SignUpEvent.ShowError -> showToast(event.text)
                is SignUpEvent.SignedIn -> {
                    val intent = Intent("$packageName.MAIN").setPackage(packageName)
                    intent.putExtra(Constants.INTENT_KEY_NICKNAME_REQUIRE, event.isNicknameRequired)
                    startActivity(intent)
                    finish()
                }
            }
        }
    }
}

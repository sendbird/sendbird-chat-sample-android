package com.sendbird.chat.module.ui.base

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.sendbird.android.SendbirdChat
import com.sendbird.chat.module.R
import com.sendbird.chat.module.databinding.ActivitySignUpBinding
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import com.sendbird.chat.module.utils.showToast

class BaseSignUpActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySignUpBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySignUpBinding.inflate(layoutInflater)
        setContentView(binding.root)

        SharedPreferenceUtils.userId?.let { binding.tagEdittextUserId.setText(it) }
        // Keeps the token out of the saved instance state. Both fields also use the same view ID
        // inside, so the token would be restored into the user ID field.
        binding.tagEdittextAccessToken.isSaveFromParentEnabled = false

        binding.buttonSignin.setOnClickListener {
            val userId = binding.tagEdittextUserId.getText()
            val accessToken = binding.tagEdittextAccessToken.getText().trim()
            signIn(userId, accessToken.ifEmpty { null })
        }
    }

    private fun signIn(userId: String, accessToken: String?) {
        if (userId.isBlank()) {
            showToast(R.string.user_id_empty_msg)
            return
        }
        SendbirdChat.connect(userId, accessToken) { user, e ->
            if (e != null) {
                showToast("$e")
                return@connect
            }
            if (user != null) {
                SharedPreferenceUtils.userId = user.userId
                SharedPreferenceUtils.accessToken = accessToken
                val intent = Intent("$packageName.MAIN")
                if (user.nickname.isBlank()) {
                    intent.putExtra(Constants.INTENT_KEY_NICKNAME_REQUIRE, true)
                } else {
                    intent.putExtra(Constants.INTENT_KEY_NICKNAME_REQUIRE, false)
                }
                startActivity(intent)
                finish()
            }
        }
    }
}
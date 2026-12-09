package com.sendbird.chat.module.ui.base

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.sendbird.chat.module.databinding.ActivityUserInfoBinding
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast

class BaseUserInfoActivity : AppCompatActivity() {
    private val viewModel: UserInfoViewModel by viewModels()
    private lateinit var binding: ActivityUserInfoBinding

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        ChatSession.keepConnectedInBackground(false)
        if (uri != null) viewModel.onProfileImagePicked(uri)
    }

    private val logoutBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityUserInfoBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()
        onBackPressedDispatcher.addCallback(this, logoutBackCallback)

        binding.toolbar.title = ""
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        binding.circularImageviewEditProfile.setOnClickListener {
            ChatSession.keepConnectedInBackground(true)
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        binding.purpleButtonSave.setOnClickListener {
            viewModel.save(binding.tagEdittextNickname.getText())
        }
        binding.textviewSignOut.setOnClickListener {
            viewModel.signOut()
        }

        val progress = ProgressIndicator(this)
        var shownProfile = ""
        collectWhileStarted(viewModel.state) { state ->
            progress.setShowing(state.isBusy)
            logoutBackCallback.isEnabled = state.isLoggingOut
            // The image is loaded again only when it changes.
            val pickedUri = state.pickedProfileUri
            val profile = pickedUri?.toString() ?: state.profileUrl
            if (profile != shownProfile) {
                shownProfile = profile
                if (pickedUri != null) {
                    binding.circularImageviewProfile.setImageUri(pickedUri)
                } else {
                    binding.circularImageviewProfile.setImageUrl(state.profileUrl, state.profileCacheKey)
                }
            }
            // After a recreation, the entered nickname is restored with the view state instead.
            val nickname = state.nickname
            if (nickname != null && binding.tagEdittextNickname.getText().isEmpty() && nickname.isNotBlank()) {
                binding.tagEdittextNickname.setText(nickname)
            }
        }
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is UserInfoEvent.ShowError -> showToast(event.text)
                UserInfoEvent.Close -> finish()
                UserInfoEvent.LoggedOut -> {
                    val intent = Intent(this, BaseSignUpActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    startActivity(intent)
                }
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                onBackPressedDispatcher.onBackPressed()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}

package com.sendbird.chat.sample.openchannel.categorizechannels.ui.openchannel

import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.sendbird.chat.module.utils.Constants.INTENT_KEY_CHANNEL_TITLE
import com.sendbird.chat.module.utils.Constants.INTENT_KEY_CHANNEL_URL
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.openchannel.categorizechannels.R
import com.sendbird.chat.sample.openchannel.categorizechannels.databinding.ActivityOpenChannelCreateBinding

class OpenChannelCreateActivity : AppCompatActivity() {
    private val viewModel: CreateOpenChannelViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityOpenChannelCreateBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.open_channel_create)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        binding.buttonCreate.setOnClickListener {
            viewModel.createOpenChannel(binding.tagEdittextChannelName.getText())
        }

        collectWhileStarted(viewModel.isCreating, ProgressIndicator(this)::setShowing)
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is CreateOpenChannelEvent.ShowError -> showToast(event.text)
                is CreateOpenChannelEvent.Created -> {
                    val intent = Intent(this, OpenChannelChatActivity::class.java)
                    intent.putExtra(INTENT_KEY_CHANNEL_URL, event.channelUrl)
                    intent.putExtra(INTENT_KEY_CHANNEL_TITLE, event.channelTitle)
                    startActivity(intent)
                    finish()
                }
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }
}

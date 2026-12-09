package com.sendbird.chat.sample.groupchannel.categorizemessage.ui.pinned

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.categorizemessage.R
import com.sendbird.chat.sample.groupchannel.categorizemessage.databinding.ActivityPinnedMessageBinding
import kotlinx.coroutines.launch

class GroupChannelPinnedMessagesActivity : AppCompatActivity() {
    private val viewModel: PinnedMessagesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityPinnedMessageBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.pinned_messages)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        val adapter = GroupChannelPinnedMessagesAdapter()
        binding.listItem.itemAnimator = null
        binding.listItem.adapter = adapter
        binding.listItem.doOnLastItemVisible(viewModel::loadNext)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        collectWhileStarted(viewModel.state) { state ->
            adapter.submitList(state.items)
            binding.textviewEmpty.isVisible = state.isEmpty
        }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is PinnedMessagesEvent.Close -> {
                    showToast(event.error)
                    finish()
                }
            }
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    companion object {
        fun newIntent(context: Context, channelUrl: String): Intent =
            Intent(context, GroupChannelPinnedMessagesActivity::class.java)
                .putExtra(Constants.INTENT_KEY_CHANNEL_URL, channelUrl)
    }
}

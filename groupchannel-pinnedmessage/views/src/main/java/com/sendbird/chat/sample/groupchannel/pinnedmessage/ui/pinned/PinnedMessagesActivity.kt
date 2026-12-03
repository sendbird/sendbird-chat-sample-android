package com.sendbird.chat.sample.groupchannel.pinnedmessage.ui.pinned

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.ActivityPinnedMessageBinding
import kotlinx.coroutines.launch

class PinnedMessagesActivity : AppCompatActivity() {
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

        val adapter = PinnedMessagesAdapter { item ->
            AlertDialogFragment.show(
                supportFragmentManager,
                REQUEST_UNPIN,
                items = arrayOf(getString(R.string.unpin)),
                extras = bundleOf(EXTRA_MESSAGE_ID to item.messageId),
            )
        }
        binding.listItem.itemAnimator = null
        binding.listItem.adapter = adapter
        binding.listItem.doOnLastItemVisible(viewModel::loadNext)

        // Set in onCreate(), so that a dialog restored after a recreation still reaches the view model.
        supportFragmentManager.setFragmentResultListener(REQUEST_UNPIN, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) != 0) return@setFragmentResultListener
            val messageId = result.getBundle(AlertDialogFragment.RESULT_EXTRAS)?.getLong(EXTRA_MESSAGE_ID) ?: return@setFragmentResultListener
            viewModel.unpin(messageId)
        }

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
        private const val REQUEST_UNPIN = "unpin"
        private const val EXTRA_MESSAGE_ID = "message_id"

        fun newIntent(context: Context, channelUrl: String): Intent =
            Intent(context, PinnedMessagesActivity::class.java)
                .putExtra(Constants.INTENT_KEY_CHANNEL_URL, channelUrl)
    }
}

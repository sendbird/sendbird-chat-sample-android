package com.sendbird.chat.sample.openchannel.copymessage.ui.openchannel

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.openchannel.copymessage.R
import com.sendbird.chat.sample.openchannel.copymessage.databinding.ActivitySelectChannelBinding
import kotlinx.coroutines.launch

/**
 * Picks the open channel to copy a message to, and returns its URL with the message ID it was
 * started with. The chat screen copies the message.
 */
class SelectChannelActivity : AppCompatActivity() {
    private val viewModel: OpenChannelListViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySelectChannelBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.copy_to_channel)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        val adapter = OpenChannelListAdapter { item ->
            // A second tap before the screen is gone picks nothing more.
            if (isFinishing) return@OpenChannelListAdapter
            val result = Intent()
                .putExtra(Constants.INTENT_KEY_CHANNEL_URL, item.url)
                .putExtra(EXTRA_MESSAGE_ID, intent.getLongExtra(EXTRA_MESSAGE_ID, 0L))
            setResult(RESULT_OK, result)
            finish()
        }
        binding.recyclerviewOpenChannel.adapter = adapter
        binding.recyclerviewOpenChannel.itemAnimator = null
        binding.recyclerviewOpenChannel.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))
        binding.recyclerviewOpenChannel.doOnLastItemVisible(viewModel::loadNext)
        binding.swipeRefreshLayout.setOnRefreshListener(viewModel::onPullToRefresh)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        collectWhileStarted(viewModel.state) { state ->
            adapter.submitList(state.items)
            binding.swipeRefreshLayout.isRefreshing = state.isRefreshing
        }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            finish()
            return true
        }
        return super.onOptionsItemSelected(item)
    }

    companion object {
        const val EXTRA_MESSAGE_ID = "message_id"

        fun newIntent(context: Context, messageId: Long): Intent =
            Intent(context, SelectChannelActivity::class.java).putExtra(EXTRA_MESSAGE_ID, messageId)
    }
}

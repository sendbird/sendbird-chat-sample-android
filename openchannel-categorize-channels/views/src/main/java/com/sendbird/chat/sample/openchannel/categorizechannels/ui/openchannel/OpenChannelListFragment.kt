package com.sendbird.chat.sample.openchannel.categorizechannels.ui.openchannel

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.ui.base.BaseFragment
import com.sendbird.chat.module.utils.Constants.INTENT_KEY_CHANNEL_TITLE
import com.sendbird.chat.module.utils.Constants.INTENT_KEY_CHANNEL_URL
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.openchannel.categorizechannels.databinding.FragmentOpenChannelListBinding
import kotlinx.coroutines.launch

class OpenChannelListFragment :
    BaseFragment<FragmentOpenChannelListBinding>(FragmentOpenChannelListBinding::inflate) {

    private val viewModel: OpenChannelListViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.circularImageviewAddChannel.setOnClickListener {
            startActivity(Intent(context, OpenChannelCreateActivity::class.java))
        }

        val adapter = OpenChannelListAdapter { item ->
            val intent = Intent(context, OpenChannelChatActivity::class.java)
            intent.putExtra(INTENT_KEY_CHANNEL_URL, item.url)
            intent.putExtra(INTENT_KEY_CHANNEL_TITLE, item.title)
            startActivity(intent)
        }
        binding.recyclerviewOpenChannel.adapter = adapter
        binding.recyclerviewOpenChannel.itemAnimator = null
        binding.recyclerviewOpenChannel.addItemDecoration(DividerItemDecoration(context, RecyclerView.VERTICAL))
        binding.recyclerviewOpenChannel.doOnLastItemVisible(viewModel::loadNext)
        binding.swipeRefreshLayout.setOnRefreshListener(viewModel::onPullToRefresh)

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        viewLifecycleOwner.collectWhileStarted(viewModel.state) { state ->
            adapter.submitList(state.items)
            binding.swipeRefreshLayout.isRefreshing = state.isRefreshing
        }
        viewLifecycleOwner.collectWhileStarted(viewModel.toasts) { showToast(it) }
    }
}

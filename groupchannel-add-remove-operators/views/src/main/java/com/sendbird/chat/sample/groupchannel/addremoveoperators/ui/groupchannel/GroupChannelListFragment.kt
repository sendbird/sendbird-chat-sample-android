package com.sendbird.chat.sample.groupchannel.addremoveoperators.ui.groupchannel

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.ui.base.BaseFragment
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.module.utils.stayAtStartOnInsert
import com.sendbird.chat.sample.groupchannel.addremoveoperators.databinding.FragmentGroupChannelListBinding
import com.sendbird.chat.sample.groupchannel.addremoveoperators.ui.user.SelectUserActivity

class GroupChannelListFragment :
    BaseFragment<FragmentGroupChannelListBinding>(FragmentGroupChannelListBinding::inflate) {

    private val viewModel: GroupChannelListViewModel by viewModels()

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.circularImageviewAddChannel.setOnClickListener {
            startActivity(SelectUserActivity.newCreateIntent(requireContext()))
        }

        val adapter = GroupChannelListAdapter { item ->
            val intent = Intent(context, GroupChannelChatActivity::class.java)
            intent.putExtra(Constants.INTENT_KEY_CHANNEL_URL, item.url)
            intent.putExtra(Constants.INTENT_KEY_CHANNEL_TITLE, item.name)
            startActivity(intent)
        }
        binding.recyclerviewChannel.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerviewChannel.itemAnimator = null
        binding.recyclerviewChannel.adapter = adapter
        binding.recyclerviewChannel.addItemDecoration(DividerItemDecoration(context, RecyclerView.VERTICAL))
        binding.recyclerviewChannel.stayAtStartOnInsert()
        binding.recyclerviewChannel.doOnLastItemVisible(viewModel::loadNext)

        viewLifecycleOwner.collectWhileStarted(viewModel.items, adapter::submitList)
        viewLifecycleOwner.collectWhileStarted(viewModel.toasts) { showToast(it) }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onScreenResumed()
    }
}

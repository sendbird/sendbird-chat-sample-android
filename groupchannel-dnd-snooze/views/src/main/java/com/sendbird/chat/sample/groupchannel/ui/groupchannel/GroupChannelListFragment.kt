package com.sendbird.chat.sample.groupchannel.ui.groupchannel

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.core.view.MenuProvider
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.ui.base.BaseFragment
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.module.utils.stayAtStartOnInsert
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.FragmentGroupChannelListBinding
import com.sendbird.chat.sample.groupchannel.ui.time.DndFragment
import com.sendbird.chat.sample.groupchannel.ui.time.SnoozeFragment
import com.sendbird.chat.sample.groupchannel.ui.user.SelectUserActivity

class GroupChannelListFragment :
    BaseFragment<FragmentGroupChannelListBinding>(FragmentGroupChannelListBinding::inflate) {

    private val viewModel: GroupChannelListViewModel by viewModels()

    private val menuProvider = object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(R.menu.list_menu, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            return when (menuItem.itemId) {
                R.id.dnd -> {
                    showOnce(TAG_DND) { DndFragment() }
                    true
                }
                R.id.snooze -> {
                    showOnce(TAG_SNOOZE) { SnoozeFragment() }
                    true
                }
                else -> false
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        requireActivity().addMenuProvider(menuProvider, viewLifecycleOwner, Lifecycle.State.RESUMED)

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

    /** The fragment manager shows a dialog again after a recreation, so a double tap must not add a second one. */
    private fun showOnce(tag: String, create: () -> DialogFragment) {
        if (childFragmentManager.findFragmentByTag(tag) != null) return
        create().show(childFragmentManager, tag)
    }

    private companion object {
        const val TAG_DND = "dnd"
        const val TAG_SNOOZE = "snooze"
    }
}

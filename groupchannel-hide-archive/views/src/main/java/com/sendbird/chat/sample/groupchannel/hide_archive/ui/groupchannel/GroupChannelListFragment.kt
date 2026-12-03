package com.sendbird.chat.sample.groupchannel.hide_archive.ui.groupchannel

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.ui.base.BaseFragment
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.module.utils.stayAtStartOnInsert
import com.sendbird.chat.sample.groupchannel.hide_archive.R
import com.sendbird.chat.sample.groupchannel.hide_archive.databinding.FragmentGroupChannelListBinding
import com.sendbird.chat.sample.groupchannel.hide_archive.ui.user.SelectUserActivity

class GroupChannelListFragment :
    BaseFragment<FragmentGroupChannelListBinding>(FragmentGroupChannelListBinding::inflate) {

    private val viewModel: GroupChannelListViewModel by viewModels()

    private val menuProvider = object : MenuProvider {
        override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
            menuInflater.inflate(if (viewModel.showsArchived.value) R.menu.archived_channels else R.menu.normal_channels, menu)
        }

        override fun onMenuItemSelected(menuItem: MenuItem): Boolean {
            return when (menuItem.itemId) {
                R.id.archived -> {
                    viewModel.setShowsArchived(true)
                    true
                }
                R.id.normal -> {
                    viewModel.setShowsArchived(false)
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

        val adapter = GroupChannelListAdapter(
            onItemClick = { item ->
                val intent = Intent(context, GroupChannelChatActivity::class.java)
                intent.putExtra(Constants.INTENT_KEY_CHANNEL_URL, item.url)
                intent.putExtra(Constants.INTENT_KEY_CHANNEL_TITLE, item.name)
                startActivity(intent)
            },
            onItemLongClick = ::showChannelOptions,
        )
        binding.recyclerviewChannel.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerviewChannel.itemAnimator = null
        binding.recyclerviewChannel.adapter = adapter
        binding.recyclerviewChannel.addItemDecoration(DividerItemDecoration(context, RecyclerView.VERTICAL))
        binding.recyclerviewChannel.stayAtStartOnInsert()
        binding.recyclerviewChannel.doOnLastItemVisible(viewModel::loadNext)

        // Set here, so that a dialog restored after a recreation still reaches the view model.
        childFragmentManager.setFragmentResultListener(REQUEST_CHANNEL_OPTIONS, viewLifecycleOwner) { _, result ->
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val url = extras.getString(EXTRA_CHANNEL_URL) ?: return@setFragmentResultListener
            val options = extras.getStringArray(EXTRA_OPTIONS) ?: return@setFragmentResultListener
            when (options.getOrNull(result.getInt(AlertDialogFragment.RESULT_WHICH))?.let(ChannelOption::valueOf)) {
                ChannelOption.HIDE -> viewModel.hide(url)
                ChannelOption.ARCHIVE -> viewModel.archive(url)
                ChannelOption.UNARCHIVE -> viewModel.unarchive(url)
                null -> Unit
            }
        }

        viewLifecycleOwner.collectWhileStarted(viewModel.items, adapter::submitList)
        viewLifecycleOwner.collectWhileStarted(viewModel.toasts) { showToast(it) }
        viewLifecycleOwner.collectWhileStarted(viewModel.showsArchived) { requireActivity().invalidateMenu() }
    }

    private fun showChannelOptions(item: GroupChannelItem) {
        val options = if (item.isArchived) listOf(ChannelOption.UNARCHIVE) else listOf(ChannelOption.HIDE, ChannelOption.ARCHIVE)
        AlertDialogFragment.show(
            childFragmentManager,
            REQUEST_CHANNEL_OPTIONS,
            items = options.map { getString(it.label) }.toTypedArray(),
            extras = Bundle().apply {
                putString(EXTRA_CHANNEL_URL, item.url)
                putStringArray(EXTRA_OPTIONS, options.map { it.name }.toTypedArray())
            },
        )
    }

    override fun onResume() {
        super.onResume()
        viewModel.onScreenResumed()
    }

    private enum class ChannelOption(val label: Int) {
        HIDE(R.string.hide),
        ARCHIVE(R.string.archive),
        UNARCHIVE(R.string.unarchive),
    }

    private companion object {
        const val REQUEST_CHANNEL_OPTIONS = "channel_options"
        const val EXTRA_CHANNEL_URL = "channel_url"
        const val EXTRA_OPTIONS = "options"
    }
}

package com.sendbird.chat.sample.groupchannel.ban.ui.user

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.android.SendbirdChat
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.ban.R
import com.sendbird.chat.sample.groupchannel.ban.databinding.ActivityChatMemberListBinding
import kotlinx.coroutines.launch

class ChatMemberListActivity : AppCompatActivity() {
    private val viewModel: MemberListViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityChatMemberListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        val adapter = ChatMemberListAdapter(onItemLongClick = ::showBanOption)
        binding.recyclerviewMember.adapter = adapter
        binding.recyclerviewMember.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))
        binding.recyclerviewMember.doOnLastItemVisible(viewModel::loadNext)

        // Set in onCreate(), so that a dialog restored after a recreation still reaches the view model.
        supportFragmentManager.setFragmentResultListener(REQUEST_BAN_OPTION, this) { _, result ->
            // The dialog has a single item, so any pick other than a cancel is that item.
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) == AlertDialogFragment.CANCELED) return@setFragmentResultListener
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val userId = extras.getString(EXTRA_USER_ID) ?: return@setFragmentResultListener
            if (extras.getBoolean(EXTRA_BAN)) viewModel.ban(userId) else viewModel.unban(userId)
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        val progress = ProgressIndicator(this)
        collectWhileStarted(viewModel.mode) { mode ->
            binding.toolbar.title = getString(
                when (mode) {
                    MemberListMode.MEMBERS -> R.string.members_list
                    MemberListMode.BANNED -> R.string.banned_users
                }
            )
        }
        collectWhileStarted(viewModel.items, adapter::submitList)
        collectWhileStarted(viewModel.isBusy, progress::setShowing)
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is MemberListEvent.Close -> {
                    showToast(event.error)
                    finish()
                }
            }
        }
    }

    /** Bans a member in the member list, and unbans a user in the banned user list. */
    private fun showBanOption(item: MemberItem) {
        if (item.userId == SendbirdChat.currentUser?.userId) return
        if (!viewModel.canBan()) {
            showToast(R.string.ban_only_msg)
            return
        }
        val ban = viewModel.mode.value == MemberListMode.MEMBERS
        AlertDialogFragment.show(
            supportFragmentManager,
            REQUEST_BAN_OPTION,
            title = item.name,
            items = arrayOf(getString(if (ban) R.string.ban else R.string.unban)),
            extras = Bundle().apply {
                putString(EXTRA_USER_ID, item.userId)
                putBoolean(EXTRA_BAN, ban)
            },
        )
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.group_channel_member_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.active_users -> {
                viewModel.setMode(MemberListMode.MEMBERS)
                true
            }
            R.id.banned -> {
                viewModel.setMode(MemberListMode.BANNED)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private companion object {
        const val REQUEST_BAN_OPTION = "ban_option"
        const val EXTRA_USER_ID = "user_id"
        const val EXTRA_BAN = "ban"
    }
}

package com.sendbird.chat.sample.groupchannel.bannedandmutedusers.ui.user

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
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.ActivityChatMemberListBinding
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

        val adapter = ChatMemberListAdapter()
        binding.recyclerviewMember.adapter = adapter
        binding.recyclerviewMember.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))
        binding.recyclerviewMember.doOnLastItemVisible(viewModel::loadNext)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        collectWhileStarted(viewModel.mode) { mode ->
            binding.toolbar.title = getString(
                when (mode) {
                    MemberListMode.MEMBERS -> R.string.members_list
                    MemberListMode.BANNED -> R.string.banned_users
                    MemberListMode.MUTED -> R.string.muted_users
                }
            )
        }
        collectWhileStarted(viewModel.items, adapter::submitList)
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
            R.id.muted -> {
                viewModel.setMode(MemberListMode.MUTED)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}

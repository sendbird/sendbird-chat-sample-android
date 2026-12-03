package com.sendbird.chat.sample.groupchannel.operators.ui.user

import android.os.Bundle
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
import com.sendbird.chat.sample.groupchannel.operators.R
import com.sendbird.chat.sample.groupchannel.operators.databinding.ActivityChatMemberListBinding
import kotlinx.coroutines.launch

class ChatMemberListActivity : AppCompatActivity() {
    private val viewModel: MemberListViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityChatMemberListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.operators)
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

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}

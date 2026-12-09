package com.sendbird.chat.sample.groupchannel.mute.ui.user

import android.os.Bundle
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
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.mute.R
import com.sendbird.chat.sample.groupchannel.mute.databinding.ActivityChatMemberListBinding
import kotlinx.coroutines.launch

class ChatMemberListActivity : AppCompatActivity() {
    private val viewModel: MemberListViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityChatMemberListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.members_list)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        val adapter = ChatMemberListAdapter(onItemClick = ::showMuteOption)
        binding.recyclerviewMember.adapter = adapter
        binding.recyclerviewMember.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))

        // Set in onCreate(), so that a dialog restored after a recreation still reaches the view model.
        supportFragmentManager.setFragmentResultListener(REQUEST_MUTE_OPTION, this) { _, result ->
            // The dialog has a single item, so any pick other than a cancel is that item.
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) == AlertDialogFragment.CANCELED) return@setFragmentResultListener
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val userId = extras.getString(EXTRA_USER_ID) ?: return@setFragmentResultListener
            viewModel.setMuted(userId, isMuted = extras.getBoolean(EXTRA_MUTE))
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        val progress = ProgressIndicator(this)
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

    private fun showMuteOption(item: MemberItem) {
        if (item.userId == SendbirdChat.currentUser?.userId) return
        if (!viewModel.canMute()) {
            showToast(R.string.operator_only_msg)
            return
        }
        val mute = !item.isMuted
        AlertDialogFragment.show(
            supportFragmentManager,
            REQUEST_MUTE_OPTION,
            title = item.name,
            items = arrayOf(getString(if (mute) R.string.mute else R.string.unmute)),
            extras = Bundle().apply {
                putString(EXTRA_USER_ID, item.userId)
                putBoolean(EXTRA_MUTE, mute)
            },
        )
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

    private companion object {
        const val REQUEST_MUTE_OPTION = "mute_option"
        const val EXTRA_USER_ID = "user_id"
        const val EXTRA_MUTE = "mute"
    }
}

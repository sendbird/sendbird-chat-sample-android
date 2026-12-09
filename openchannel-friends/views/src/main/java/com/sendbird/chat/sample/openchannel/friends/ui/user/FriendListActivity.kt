package com.sendbird.chat.sample.openchannel.friends.ui.user

import android.content.DialogInterface
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.openchannel.friends.R
import com.sendbird.chat.sample.openchannel.friends.databinding.ActivityFriendListBinding
import kotlinx.coroutines.launch

/** Tapping a friend deletes them after a confirmation, and the add button picks users to add. */
class FriendListActivity : AppCompatActivity() {
    private val viewModel: FriendListViewModel by viewModels()

    private val pickFriends = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val userIds = result.data?.getStringArrayListExtra(Constants.INTENT_KEY_SELECT_USER) ?: return@registerForActivityResult
        viewModel.addFriends(userIds)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityFriendListBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.friends)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        binding.buttonAddFriend.setOnClickListener {
            pickFriends.launch(SelectUserActivity.newIntent(this, viewModel.unselectableUserIds()))
        }

        val adapter = ChatMemberListAdapter(onItemClick = ::confirmDelete)
        binding.recyclerviewFriend.itemAnimator = null
        binding.recyclerviewFriend.adapter = adapter
        binding.recyclerviewFriend.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))
        binding.recyclerviewFriend.doOnLastItemVisible(viewModel::loadNext)

        // Set in onCreate(), so that a dialog restored after a recreation still reaches the view model.
        supportFragmentManager.setFragmentResultListener(REQUEST_DELETE_FRIEND, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) != DialogInterface.BUTTON_POSITIVE) return@setFragmentResultListener
            val userId = result.getBundle(AlertDialogFragment.RESULT_EXTRAS)?.getString(EXTRA_USER_ID) ?: return@setFragmentResultListener
            viewModel.deleteFriend(userId)
        }

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        collectWhileStarted(viewModel.items, adapter::submitList)
        collectWhileStarted(viewModel.isBusy, ProgressIndicator(this)::setShowing)
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.closed) { reason ->
            showToast(reason)
            finish()
        }
    }

    private fun confirmDelete(item: MemberItem) {
        AlertDialogFragment.show(
            supportFragmentManager,
            REQUEST_DELETE_FRIEND,
            title = getString(R.string.delete_friend),
            message = item.name,
            positiveButton = getString(R.string.delete),
            negativeButton = getString(R.string.cancel),
            extras = Bundle().apply { putString(EXTRA_USER_ID, item.userId) },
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
        const val REQUEST_DELETE_FRIEND = "delete_friend"
        const val EXTRA_USER_ID = "user_id"
    }
}

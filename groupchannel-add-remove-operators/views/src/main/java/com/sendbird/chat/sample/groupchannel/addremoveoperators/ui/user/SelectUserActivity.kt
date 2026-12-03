package com.sendbird.chat.sample.groupchannel.addremoveoperators.ui.user

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.android.SendbirdChat
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.addremoveoperators.R
import com.sendbird.chat.sample.groupchannel.addremoveoperators.databinding.ActivitySelectUserBinding
import com.sendbird.chat.sample.groupchannel.addremoveoperators.ui.groupchannel.GroupChannelChatActivity

class SelectUserActivity : AppCompatActivity() {
    private val viewModel: SelectUserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivitySelectUserBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.select_user)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        val adapter = SelectUserAdapter { item -> viewModel.toggle(item.userId) }
        binding.recyclerviewUser.itemAnimator = null
        binding.recyclerviewUser.adapter = adapter
        binding.recyclerviewUser.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))
        binding.recyclerviewUser.doOnLastItemVisible(viewModel::loadNext)

        collectWhileStarted(viewModel.items, adapter::submitList)
        collectWhileStarted(viewModel.isCreating, ProgressIndicator(this)::setShowing)
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is SelectUserEvent.ShowError -> showToast(event.text)
                is SelectUserEvent.Created -> {
                    val intent = Intent(this, GroupChannelChatActivity::class.java)
                    intent.putExtra(Constants.INTENT_KEY_CHANNEL_URL, event.channelUrl)
                    intent.putExtra(Constants.INTENT_KEY_CHANNEL_TITLE, event.channelName)
                    startActivity(intent)
                    finish()
                }
                is SelectUserEvent.Selected -> {
                    setResult(RESULT_OK, Intent().putStringArrayListExtra(Constants.INTENT_KEY_SELECT_USER, ArrayList(event.userIds)))
                    finish()
                }
                SelectUserEvent.Close -> finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onScreenResumed()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.select_user_menu, menu)
        menu.findItem(R.id.select).title = getString(if (viewModel.isCreateMode) R.string.create else R.string.select)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.select -> {
                viewModel.confirm()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    companion object {
        /** Creates a group channel with the selected users and opens it. */
        fun newCreateIntent(context: Context): Intent {
            val currentUserId = SendbirdChat.currentUser?.userId
            return Intent(context, SelectUserActivity::class.java)
                .putExtra(Constants.INTENT_KEY_SELECT_USER_MODE_CREATE, true)
                .putStringArrayListExtra(Constants.INTENT_KEY_BASE_USER, ArrayList(listOfNotNull(currentUserId)))
        }

        /**
         * Returns the IDs of the selected users in [Constants.INTENT_KEY_SELECT_USER].
         *
         * @param memberIds Shown checked and cannot be unchecked.
         */
        fun newInviteIntent(context: Context, memberIds: List<String>): Intent =
            Intent(context, SelectUserActivity::class.java)
                .putStringArrayListExtra(Constants.INTENT_KEY_BASE_USER, ArrayList(memberIds))
    }
}

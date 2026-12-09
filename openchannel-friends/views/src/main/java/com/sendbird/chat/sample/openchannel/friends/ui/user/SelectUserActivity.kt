package com.sendbird.chat.sample.openchannel.friends.ui.user

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.openchannel.friends.R
import com.sendbird.chat.sample.openchannel.friends.databinding.ActivitySelectUserBinding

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
        collectWhileStarted(viewModel.events) { event ->
            when (event) {
                is SelectUserEvent.ShowError -> showToast(event.text)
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
        /**
         * Returns the IDs of the selected users in [Constants.INTENT_KEY_SELECT_USER].
         *
         * @param friendIds Shown checked and cannot be unchecked.
         */
        fun newIntent(context: Context, friendIds: List<String>): Intent =
            Intent(context, SelectUserActivity::class.java)
                .putStringArrayListExtra(Constants.INTENT_KEY_BASE_USER, ArrayList(friendIds))
    }
}

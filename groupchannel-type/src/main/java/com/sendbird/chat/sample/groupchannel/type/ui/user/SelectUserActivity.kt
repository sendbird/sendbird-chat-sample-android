package com.sendbird.chat.sample.groupchannel.type.ui.user

import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.SampleUsers
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.type.R
import com.sendbird.chat.sample.groupchannel.type.databinding.ActivitySelectUserBinding
import com.sendbird.chat.sample.groupchannel.type.ui.groupchannel.ChannelType
import com.sendbird.chat.sample.groupchannel.type.ui.groupchannel.ChannelTypeDialog
import com.sendbird.chat.sample.groupchannel.type.ui.groupchannel.GroupChannelChatActivity


class SelectUserActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySelectUserBinding
    private lateinit var adapter: SelectUserAdapter
    private var isCreateMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySelectUserBinding.inflate(layoutInflater)
        setContentView(binding.root)

        init()
        initRecyclerView()
        adapter.submitList(SampleUsers.others())
    }

    private fun init() {
        binding.toolbar.title = getString(R.string.select_user)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        isCreateMode = intent.getBooleanExtra(Constants.INTENT_KEY_SELECT_USER_MODE_CREATE, false)
    }

    private fun initRecyclerView() {
        adapter = SelectUserAdapter(
            { _, _ -> },
            true,
            intent.getStringArrayListExtra(Constants.INTENT_KEY_SELECT_USER),
            intent.getStringArrayListExtra(Constants.INTENT_KEY_BASE_USER)
        )
        binding.recyclerviewUser.adapter = adapter
        binding.recyclerviewUser.addItemDecoration(
            DividerItemDecoration(
                this,
                RecyclerView.VERTICAL
            )
        )
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val item = menu.findItem(R.id.select)
        item.title = if (isCreateMode) getString(R.string.create) else getString(R.string.select)
        return super.onPrepareOptionsMenu(menu)
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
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
                if (isCreateMode) {
                    createChannel()
                } else {
                    selectUser()
                }
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun createChannel() {
        if (adapter.selectUserIdSet.isEmpty()) {
            showToast(R.string.select_user_msg)
            return
        }
        ChannelTypeDialog().apply {
            onChannelTypeSelected = {
                val params = GroupChannelCreateParams()
                    .apply {
                        userIds = adapter.selectUserIdSet.toList()
                    }
                when (it) {
                    ChannelType.PRIVATE -> {
                        /* are private by default */
                    }
                    ChannelType.PUBLIC -> params.isPublic = true
                    ChannelType.SUPER -> params.isSuper = true
                }
                GroupChannel.createChannel(params) createChannelLabel@{ groupChannel, e ->
                    if (e != null) {
                        showToast("${e.message}")
                        return@createChannelLabel
                    }
                    if (groupChannel != null) {
                        val intent = Intent(
                            this@SelectUserActivity,
                            GroupChannelChatActivity::class.java
                        )
                        intent.putExtra(Constants.INTENT_KEY_CHANNEL_URL, groupChannel.url)
                        intent.putExtra(Constants.INTENT_KEY_CHANNEL_TITLE, groupChannel.name)
                        startActivity(intent)
                        finish()
                    }
                }
            }
            show(supportFragmentManager, "SELECT_TYPE")
        }
    }

    private fun selectUser() {
        val intent = intent
        val arrayList = arrayListOf<String>()
        arrayList.addAll(adapter.selectUserIdSet)
        intent.putExtra(Constants.INTENT_KEY_SELECT_USER, arrayList)
        setResult(RESULT_OK, intent)
        finish()
    }
}
package com.sendbird.chat.sample.groupchannel.scheduled.message.ui.groupchannel

import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.widget.TextView
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.ui.ChatInputView
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.copy
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.module.utils.toDate
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.ActivityGroupChannelChatBinding
import com.sendbird.chat.sample.groupchannel.scheduled.message.ui.ScheduleTimePicker
import com.sendbird.chat.sample.groupchannel.scheduled.message.ui.scheduledmessages.ScheduledMessagesActivity
import com.sendbird.chat.sample.groupchannel.scheduled.message.ui.user.ChatMemberListActivity
import com.sendbird.chat.sample.groupchannel.scheduled.message.ui.user.SelectUserActivity

class GroupChannelChatActivity : AppCompatActivity() {
    private val viewModel: GroupChatViewModel by viewModels()
    private lateinit var binding: ActivityGroupChannelChatBinding

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        ChatSession.keepConnectedInBackground(false)
        if (uri != null) viewModel.sendFile(uri)
    }

    private val selectInvitees = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val userIds = result.data?.getStringArrayListExtra(Constants.INTENT_KEY_SELECT_USER) ?: return@registerForActivityResult
        viewModel.invite(userIds)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGroupChannelChatBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        binding.chatInputView.setOnSendMessageClickListener(object : ChatInputView.OnSendMessageClickListener {
            override fun onUserMessageSend() {
                if (viewModel.sendUserMessage(binding.chatInputView.getText())) binding.chatInputView.clearText()
            }

            override fun onFileMessageSend() {
                ChatSession.keepConnectedInBackground(true)
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        })
        // A long press on Send schedules the next message.
        val sendButton = binding.chatInputView.findViewById<TextView>(CommonR.id.textview_send)
        sendButton.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, ContextCompat.getDrawable(this, R.drawable.ic_chevron_right), null)
        sendButton.setOnLongClickListener {
            showScheduleOptions()
            true
        }

        val adapter = GroupChannelChatAdapter(onItemLongClick = ::showMessageOptions, onFailedItemClick = ::showFailedMessageOptions)
        val layoutManager = binding.recyclerviewChat.layoutManager as LinearLayoutManager
        binding.recyclerviewChat.itemAnimator = null
        binding.recyclerviewChat.adapter = adapter
        // onScrolled() is also called after a layout, so this loads more messages when the loaded
        // ones do not fill the screen.
        binding.recyclerviewChat.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                viewModel.onListScrolled(
                    firstVisiblePosition = layoutManager.findFirstVisibleItemPosition(),
                    isLastItemVisible = layoutManager.findLastVisibleItemPosition() >= adapter.itemCount - 1,
                )
            }
        })

        setDialogResultListeners()

        val progress = ProgressIndicator(this)
        var handledScrollRequestId = -1L
        collectWhileStarted(viewModel.state) { state ->
            binding.toolbar.title = state.title.orEmpty()
            progress.setShowing(state.isBusy || state.isScheduling)
            sendButton.text = getString(if (state.scheduledAt == null) R.string.send else R.string.send_scheduled)
            // Scrolls once the rows of these items are in the list.
            adapter.submitList(state.items) {
                val request = state.scrollRequest ?: return@submitList
                if (request.id <= handledScrollRequestId) return@submitList
                handledScrollRequestId = request.id
                val position = adapter.currentList.indexOfFirst { it.key == request.key }
                if (request.key != null && position >= 0) {
                    layoutManager.scrollToPositionWithOffset(position, binding.recyclerviewChat.height / 2)
                } else {
                    layoutManager.scrollToPosition(0)
                }
                viewModel.onScrollRequestHandled(request)
            }
        }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.inputCleared) { binding.chatInputView.clearText() }
        collectWhileStarted(viewModel.closed) { close ->
            close.reason?.let { showToast(it) }
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onScreenResumed()
    }

    override fun onPause() {
        viewModel.onScreenPaused()
        super.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        // The picker result, which turns the detection back on, never comes once this screen is closed.
        if (isFinishing) ChatSession.keepConnectedInBackground(false)
    }

    private fun showScheduleOptions() {
        val scheduledAt = viewModel.state.value.scheduledAt
        if (scheduledAt == null) {
            AlertDialogFragment.show(
                supportFragmentManager,
                REQUEST_SCHEDULE_OPTIONS,
                items = arrayOf(getString(R.string.schedule_tomorrow), getString(R.string.schedule_next_monday), getString(R.string.schedule_custom)),
            )
        } else {
            AlertDialogFragment.show(
                supportFragmentManager,
                REQUEST_CLEAR_SCHEDULE,
                title = getString(R.string.scheduled_for, "${scheduledAt.toDate()} ${scheduledAt.toTime()}"),
                items = arrayOf(getString(R.string.clear_schedule)),
            )
        }
    }

    /** Sent messages only: the menu of an unsent message is shown by its error button. */
    private fun showMessageOptions(item: GroupChatItem) {
        val isMine = item.type == GroupChatItem.Type.SEND || item.type == GroupChatItem.Type.SEND_IMAGE
        val isText = item.type == GroupChatItem.Type.SEND || item.type == GroupChatItem.Type.RECEIVE
        val options = buildList {
            if (isMine) add(MessageOption.DELETE)
            if (isMine && isText) add(MessageOption.UPDATE)
            if (isText) add(MessageOption.COPY)
        }
        if (options.isEmpty()) return
        AlertDialogFragment.show(
            supportFragmentManager,
            REQUEST_MESSAGE_OPTIONS,
            items = options.map { getString(it.label) }.toTypedArray(),
            extras = messageExtras(item, options),
        )
    }

    private fun showFailedMessageOptions(item: GroupChatItem) {
        val options = buildList {
            if (item.isResendable) add(MessageOption.RETRY)
            add(MessageOption.DELETE)
        }
        AlertDialogFragment.show(
            supportFragmentManager,
            REQUEST_FAILED_MESSAGE_OPTIONS,
            items = options.map { getString(it.label) }.toTypedArray(),
            extras = messageExtras(item, options),
        )
    }

    private fun messageExtras(item: GroupChatItem, options: List<MessageOption>) = Bundle().apply {
        putString(EXTRA_MESSAGE_KEY, item.key)
        putString(EXTRA_MESSAGE_TEXT, item.text)
        putStringArray(EXTRA_OPTIONS, options.map { it.name }.toTypedArray())
    }

    /** Set in onCreate(), so that a dialog restored after a recreation still reaches the view model. */
    private fun setDialogResultListeners() {
        supportFragmentManager.setFragmentResultListener(REQUEST_MESSAGE_OPTIONS, this) { _, result ->
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val key = extras.getString(EXTRA_MESSAGE_KEY) ?: return@setFragmentResultListener
            val text = extras.getString(EXTRA_MESSAGE_TEXT).orEmpty()
            when (extras.pickedOption(result)) {
                MessageOption.DELETE -> viewModel.deleteMessage(key)
                MessageOption.UPDATE -> AlertDialogFragment.show(
                    supportFragmentManager,
                    REQUEST_UPDATE_MESSAGE,
                    title = getString(R.string.update),
                    input = text,
                    positiveButton = getString(R.string.update),
                    negativeButton = getString(R.string.cancel),
                    extras = Bundle().apply { putString(EXTRA_MESSAGE_KEY, key) },
                )
                MessageOption.COPY -> copy(text)
                else -> Unit
            }
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_FAILED_MESSAGE_OPTIONS, this) { _, result ->
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val key = extras.getString(EXTRA_MESSAGE_KEY) ?: return@setFragmentResultListener
            when (extras.pickedOption(result)) {
                MessageOption.RETRY -> viewModel.resendMessage(key)
                MessageOption.DELETE -> viewModel.removeFailedMessage(key)
                else -> Unit
            }
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_UPDATE_MESSAGE, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) != DialogInterface.BUTTON_POSITIVE) return@setFragmentResultListener
            val key = result.getBundle(AlertDialogFragment.RESULT_EXTRAS)?.getString(EXTRA_MESSAGE_KEY) ?: return@setFragmentResultListener
            viewModel.updateMessage(key, result.getString(AlertDialogFragment.RESULT_INPUT).orEmpty())
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_UPDATE_CHANNEL_NAME, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) != DialogInterface.BUTTON_POSITIVE) return@setFragmentResultListener
            viewModel.updateChannelName(result.getString(AlertDialogFragment.RESULT_INPUT).orEmpty())
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_SCHEDULE_OPTIONS, this) { _, result ->
            when (result.getInt(AlertDialogFragment.RESULT_WHICH)) {
                0 -> viewModel.scheduleTomorrow()
                1 -> viewModel.scheduleNextMonday()
                2 -> ScheduleTimePicker.show(supportFragmentManager, REQUEST_SCHEDULE_TIME)
            }
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_CLEAR_SCHEDULE, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) == 0) viewModel.setScheduledAt(null)
        }
        ScheduleTimePicker.setResultListener(supportFragmentManager, this, REQUEST_SCHEDULE_TIME) { scheduledAt, _ ->
            viewModel.setScheduledAt(scheduledAt)
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_DELETE_CHANNEL, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) == DialogInterface.BUTTON_POSITIVE) viewModel.deleteChannel()
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_LEAVE_CHANNEL, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) == DialogInterface.BUTTON_POSITIVE) viewModel.leaveChannel()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.chat_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        val state = viewModel.state.value
        return when (item.itemId) {
            R.id.delete -> {
                AlertDialogFragment.show(
                    supportFragmentManager,
                    REQUEST_DELETE_CHANNEL,
                    title = getString(R.string.delete_channel),
                    message = getString(R.string.channel_delete_msg),
                    positiveButton = getString(R.string.delete),
                    negativeButton = getString(R.string.cancel),
                )
                true
            }
            R.id.leave -> {
                AlertDialogFragment.show(
                    supportFragmentManager,
                    REQUEST_LEAVE_CHANNEL,
                    title = getString(R.string.leave_channel),
                    message = getString(R.string.channel_leave_msg),
                    positiveButton = getString(R.string.leave),
                    negativeButton = getString(R.string.cancel),
                )
                true
            }
            R.id.update_channel_name -> {
                AlertDialogFragment.show(
                    supportFragmentManager,
                    REQUEST_UPDATE_CHANNEL_NAME,
                    title = getString(R.string.update),
                    input = state.channelName,
                    positiveButton = getString(R.string.update),
                    negativeButton = getString(R.string.cancel),
                )
                true
            }
            R.id.scheduled_messages -> {
                startActivity(ScheduledMessagesActivity.newIntent(this, viewModel.channelUrl))
                true
            }
            R.id.member_list -> {
                startActivity(
                    Intent(this, ChatMemberListActivity::class.java).putExtra(Constants.INTENT_KEY_CHANNEL_URL, viewModel.channelUrl)
                )
                true
            }
            R.id.invite -> {
                // A loaded channel has the current user as a member.
                if (state.memberIds.isEmpty()) {
                    showToast(R.string.channel_error)
                } else {
                    selectInvitees.launch(SelectUserActivity.newInviteIntent(this, state.memberIds))
                }
                true
            }
            android.R.id.home -> {
                finish()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private enum class MessageOption(val label: Int) {
        DELETE(R.string.delete),
        UPDATE(R.string.update),
        COPY(R.string.copy),
        RETRY(R.string.retry),
    }

    private companion object {
        const val REQUEST_MESSAGE_OPTIONS = "message_options"
        const val REQUEST_FAILED_MESSAGE_OPTIONS = "failed_message_options"
        const val REQUEST_UPDATE_MESSAGE = "update_message"
        const val REQUEST_UPDATE_CHANNEL_NAME = "update_channel_name"
        const val REQUEST_DELETE_CHANNEL = "delete_channel"
        const val REQUEST_LEAVE_CHANNEL = "leave_channel"
        const val REQUEST_SCHEDULE_OPTIONS = "schedule_options"
        const val REQUEST_CLEAR_SCHEDULE = "clear_schedule"
        const val REQUEST_SCHEDULE_TIME = "schedule_time"

        const val EXTRA_MESSAGE_KEY = "message_key"
        const val EXTRA_MESSAGE_TEXT = "message_text"
        const val EXTRA_OPTIONS = "options"

        /** The option at the picked index, or null when the dialog was canceled. */
        fun Bundle.pickedOption(result: Bundle): MessageOption? {
            val options = getStringArray(EXTRA_OPTIONS) ?: return null
            val name = options.getOrNull(result.getInt(AlertDialogFragment.RESULT_WHICH)) ?: return null
            return MessageOption.valueOf(name)
        }
    }
}

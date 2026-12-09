package com.sendbird.chat.sample.groupchannel.ui.thread

import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.ui.ChatInputView
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.copy
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.module.utils.stayAtStartOnInsert
import com.sendbird.chat.module.utils.toChatTime
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.ActivityThreadBinding
import com.sendbird.chat.sample.groupchannel.ui.groupchannel.GroupChannelChatAdapter
import com.sendbird.chat.sample.groupchannel.ui.groupchannel.GroupChatItem

class ThreadActivity : AppCompatActivity() {
    private val viewModel: ThreadViewModel by viewModels()
    private lateinit var binding: ActivityThreadBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityThreadBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.thread)
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        // Replies are text messages in this sample.
        binding.chatInputView.findViewById<View>(CommonR.id.imageview_send_file).isVisible = false
        binding.chatInputView.setOnSendMessageClickListener(object : ChatInputView.OnSendMessageClickListener {
            override fun onUserMessageSend() {
                if (viewModel.sendReply(binding.chatInputView.getText())) binding.chatInputView.clearText()
            }

            override fun onFileMessageSend() = Unit
        })

        val adapter = GroupChannelChatAdapter(onItemLongClick = ::showReplyOptions, onFailedItemClick = ::showFailedReplyOptions)
        val layoutManager = binding.recyclerviewReplies.layoutManager as LinearLayoutManager
        binding.recyclerviewReplies.itemAnimator = null
        binding.recyclerviewReplies.adapter = adapter
        binding.recyclerviewReplies.stayAtStartOnInsert()
        // onScrolled() is also called after a layout, so this loads more replies when the loaded
        // ones do not fill the screen.
        binding.recyclerviewReplies.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                if (layoutManager.findLastVisibleItemPosition() >= adapter.itemCount - 1) viewModel.loadPreviousReplies()
            }
        })

        setDialogResultListeners()

        collectWhileStarted(viewModel.state) { state ->
            val parent = state.parent
            binding.layoutParent.isVisible = parent != null
            if (parent != null) {
                binding.textviewParentSender.text = getString(R.string.thread_parent_sender, parent.senderName, parent.createdAt.toChatTime())
                binding.textviewParentText.text = parent.text
            }
            adapter.submitList(state.items)
        }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.closed) { reason ->
            showToast(reason)
            finish()
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.onScreenResumed()
    }

    /** Sent replies only: the menu of an unsent reply is shown by its error button. */
    private fun showReplyOptions(item: GroupChatItem) {
        val options = buildList {
            if (item.type == GroupChatItem.Type.SEND) {
                add(ReplyOption.DELETE)
                add(ReplyOption.UPDATE)
            }
            add(ReplyOption.COPY)
        }
        showOptions(REQUEST_REPLY_OPTIONS, item, options)
    }

    private fun showFailedReplyOptions(item: GroupChatItem) {
        val options = buildList {
            if (item.isResendable) add(ReplyOption.RETRY)
            add(ReplyOption.DELETE)
        }
        showOptions(REQUEST_FAILED_REPLY_OPTIONS, item, options)
    }

    private fun showOptions(requestKey: String, item: GroupChatItem, options: List<ReplyOption>) {
        AlertDialogFragment.show(
            supportFragmentManager,
            requestKey,
            items = options.map { getString(it.label) }.toTypedArray(),
            extras = Bundle().apply {
                putString(EXTRA_REPLY_KEY, item.key)
                putString(EXTRA_REPLY_TEXT, item.text)
                putStringArray(EXTRA_OPTIONS, options.map { it.name }.toTypedArray())
            },
        )
    }

    /** Set in onCreate(), so that a dialog restored after a recreation still reaches the view model. */
    private fun setDialogResultListeners() {
        supportFragmentManager.setFragmentResultListener(REQUEST_REPLY_OPTIONS, this) { _, result ->
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val key = extras.getString(EXTRA_REPLY_KEY) ?: return@setFragmentResultListener
            val text = extras.getString(EXTRA_REPLY_TEXT).orEmpty()
            when (extras.pickedOption(result)) {
                ReplyOption.DELETE -> viewModel.deleteReply(key)
                ReplyOption.UPDATE -> AlertDialogFragment.show(
                    supportFragmentManager,
                    REQUEST_UPDATE_REPLY,
                    title = getString(R.string.update),
                    input = text,
                    positiveButton = getString(R.string.update),
                    negativeButton = getString(R.string.cancel),
                    extras = Bundle().apply { putString(EXTRA_REPLY_KEY, key) },
                )
                ReplyOption.COPY -> copy(text)
                else -> Unit
            }
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_FAILED_REPLY_OPTIONS, this) { _, result ->
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val key = extras.getString(EXTRA_REPLY_KEY) ?: return@setFragmentResultListener
            when (extras.pickedOption(result)) {
                ReplyOption.RETRY -> viewModel.resendReply(key)
                ReplyOption.DELETE -> viewModel.removeFailedReply(key)
                else -> Unit
            }
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_UPDATE_REPLY, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) != DialogInterface.BUTTON_POSITIVE) return@setFragmentResultListener
            val key = result.getBundle(AlertDialogFragment.RESULT_EXTRAS)?.getString(EXTRA_REPLY_KEY) ?: return@setFragmentResultListener
            viewModel.updateReply(key, result.getString(AlertDialogFragment.RESULT_INPUT).orEmpty())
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

    private enum class ReplyOption(val label: Int) {
        DELETE(R.string.delete),
        UPDATE(R.string.update),
        COPY(R.string.copy),
        RETRY(R.string.retry),
    }

    companion object {
        private const val REQUEST_REPLY_OPTIONS = "reply_options"
        private const val REQUEST_FAILED_REPLY_OPTIONS = "failed_reply_options"
        private const val REQUEST_UPDATE_REPLY = "update_reply"

        private const val EXTRA_REPLY_KEY = "reply_key"
        private const val EXTRA_REPLY_TEXT = "reply_text"
        private const val EXTRA_OPTIONS = "options"

        /** The option at the picked index, or null when the dialog was canceled. */
        private fun Bundle.pickedOption(result: Bundle): ReplyOption? {
            val options = getStringArray(EXTRA_OPTIONS) ?: return null
            val name = options.getOrNull(result.getInt(AlertDialogFragment.RESULT_WHICH)) ?: return null
            return ReplyOption.valueOf(name)
        }

        fun newIntent(context: Context, channelUrl: String, parentMessageId: Long): Intent =
            Intent(context, ThreadActivity::class.java)
                .putExtra(Constants.INTENT_KEY_CHANNEL_URL, channelUrl)
                .putExtra(ThreadViewModel.KEY_PARENT_MESSAGE_ID, parentMessageId)
    }
}

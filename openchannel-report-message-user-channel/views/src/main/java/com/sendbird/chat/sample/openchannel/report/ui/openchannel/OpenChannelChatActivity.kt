package com.sendbird.chat.sample.openchannel.report.ui.openchannel

import android.content.DialogInterface
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.ui.ChatInputView
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.copy
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.module.utils.stayAtStartOnInsert
import com.sendbird.chat.sample.openchannel.report.R
import com.sendbird.chat.sample.openchannel.report.databinding.ActivityOpenChannelChatBinding

class OpenChannelChatActivity : AppCompatActivity() {
    private val viewModel: OpenChatViewModel by viewModels()
    private lateinit var binding: ActivityOpenChannelChatBinding

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        ChatSession.keepConnectedInBackground(false)
        if (uri != null) viewModel.sendFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOpenChannelChatBinding.inflate(layoutInflater)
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

        val adapter = OpenChannelChatAdapter(onItemLongClick = ::showMessageOptions, onFailedItemClick = ::showFailedMessageOptions)
        val layoutManager = binding.recyclerviewChat.layoutManager as LinearLayoutManager
        binding.recyclerviewChat.itemAnimator = null
        binding.recyclerviewChat.adapter = adapter
        binding.recyclerviewChat.stayAtStartOnInsert()
        binding.recyclerviewChat.doOnLastItemVisible(viewModel::loadPreviousMessages)

        setDialogResultListeners()

        val progress = ProgressIndicator(this)
        var handledScrollRequest = -1L
        collectWhileStarted(viewModel.state) { state ->
            binding.toolbar.title = state.title.orEmpty()
            progress.setShowing(state.isBusy)
            // Scrolls once the rows of these items are in the list.
            adapter.submitList(state.items) {
                val request = state.scrollRequest ?: return@submitList
                if (request <= handledScrollRequest) return@submitList
                handledScrollRequest = request
                layoutManager.scrollToPosition(0)
                viewModel.onScrollRequestHandled(request)
            }
        }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.reportCategoryRequests) { request ->
            AlertDialogFragment.show(
                supportFragmentManager,
                REQUEST_REPORT_CATEGORY,
                title = getString(R.string.report_category),
                items = request.categories.map { name -> name.replaceFirstChar(Char::uppercaseChar) }.toTypedArray(),
                extras = Bundle().apply {
                    putString(EXTRA_REPORT_TARGET, request.target.name)
                    putString(EXTRA_MESSAGE_KEY, request.messageKey)
                    putStringArray(EXTRA_OPTIONS, request.categories.toTypedArray())
                },
            )
        }
        collectWhileStarted(viewModel.closed) { close ->
            close.reason?.let { showToast(it) }
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // The picker result, which turns the detection back on, never comes once this screen is closed.
        if (isFinishing) ChatSession.keepConnectedInBackground(false)
    }

    /** Sent messages only: the menu of an unsent message is shown by its error button. */
    private fun showMessageOptions(item: OpenChatItem) {
        val isMine = item.type == OpenChatItem.Type.SEND || item.type == OpenChatItem.Type.SEND_IMAGE
        val isText = item.type == OpenChatItem.Type.SEND || item.type == OpenChatItem.Type.RECEIVE
        val options = buildList {
            if (isMine) add(MessageOption.DELETE)
            if (isMine && isText) add(MessageOption.UPDATE)
            if (isText) add(MessageOption.COPY)
            if (!isMine) {
                add(MessageOption.REPORT_MESSAGE)
                add(MessageOption.REPORT_USER)
            }
        }
        if (options.isEmpty()) return
        AlertDialogFragment.show(
            supportFragmentManager,
            REQUEST_MESSAGE_OPTIONS,
            items = options.map { getString(it.label) }.toTypedArray(),
            extras = messageExtras(item, options),
        )
    }

    private fun showFailedMessageOptions(item: OpenChatItem) {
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

    private fun messageExtras(item: OpenChatItem, options: List<MessageOption>) = Bundle().apply {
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
                MessageOption.REPORT_MESSAGE -> viewModel.startReport(ReportTarget.MESSAGE, key)
                MessageOption.REPORT_USER -> viewModel.startReport(ReportTarget.USER, key)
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
        supportFragmentManager.setFragmentResultListener(REQUEST_DELETE_CHANNEL, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) == DialogInterface.BUTTON_POSITIVE) viewModel.deleteChannel()
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_REPORT_CATEGORY, this) { _, result ->
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val target = extras.getString(EXTRA_REPORT_TARGET)?.let(ReportTarget::valueOf) ?: return@setFragmentResultListener
            val category = extras.getStringArray(EXTRA_OPTIONS)?.getOrNull(result.getInt(AlertDialogFragment.RESULT_WHICH)) ?: return@setFragmentResultListener
            viewModel.report(target, extras.getString(EXTRA_MESSAGE_KEY), category)
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.chat_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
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
            R.id.update_channel_name -> {
                AlertDialogFragment.show(
                    supportFragmentManager,
                    REQUEST_UPDATE_CHANNEL_NAME,
                    title = getString(R.string.update),
                    input = viewModel.state.value.channelName,
                    positiveButton = getString(R.string.update),
                    negativeButton = getString(R.string.cancel),
                )
                true
            }
            R.id.report_channel -> {
                viewModel.startReport(ReportTarget.CHANNEL, null)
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
        REPORT_MESSAGE(R.string.report_message),
        REPORT_USER(R.string.report_user),
    }

    private companion object {
        const val REQUEST_MESSAGE_OPTIONS = "message_options"
        const val REQUEST_FAILED_MESSAGE_OPTIONS = "failed_message_options"
        const val REQUEST_UPDATE_MESSAGE = "update_message"
        const val REQUEST_UPDATE_CHANNEL_NAME = "update_channel_name"
        const val REQUEST_DELETE_CHANNEL = "delete_channel"
        const val REQUEST_REPORT_CATEGORY = "report_category"

        const val EXTRA_MESSAGE_KEY = "message_key"
        const val EXTRA_MESSAGE_TEXT = "message_text"
        const val EXTRA_OPTIONS = "options"
        const val EXTRA_REPORT_TARGET = "report_target"

        /** The option at the picked index, or null when the dialog was canceled. */
        fun Bundle.pickedOption(result: Bundle): MessageOption? {
            val options = getStringArray(EXTRA_OPTIONS) ?: return null
            val name = options.getOrNull(result.getInt(AlertDialogFragment.RESULT_WHICH)) ?: return null
            return MessageOption.valueOf(name)
        }
    }
}

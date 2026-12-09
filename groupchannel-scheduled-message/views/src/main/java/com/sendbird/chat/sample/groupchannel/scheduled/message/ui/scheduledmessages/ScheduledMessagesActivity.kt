package com.sendbird.chat.sample.groupchannel.scheduled.message.ui.scheduledmessages

import android.content.Context
import android.content.DialogInterface
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.sendbird.chat.module.ui.AlertDialogFragment
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.doOnLastItemVisible
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.ActivityScheduledMessagesBinding
import com.sendbird.chat.sample.groupchannel.scheduled.message.ui.ScheduleTimePicker
import kotlinx.coroutines.launch

class ScheduledMessagesActivity : AppCompatActivity() {
    private val viewModel: ScheduledMessagesViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val binding = ActivityScheduledMessagesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        val adapter = ScheduledMessagesAdapter(::showMessageOptions)
        binding.recyclerviewChat.itemAnimator = null
        binding.recyclerviewChat.adapter = adapter
        binding.recyclerviewChat.doOnLastItemVisible(viewModel::loadNext)

        setDialogResultListeners()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.keepUpdated() }
        }
        collectWhileStarted(viewModel.state) { state ->
            binding.toolbar.title = state.channelTitle?.let { getString(R.string.scheduled_messages_title, it) }
                ?: getString(R.string.scheduled_messages)
            adapter.submitList(state.items)
            binding.textviewEmpty.isVisible = state.isEmpty
        }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.closed) { reason ->
            showToast(reason)
            finish()
        }
    }

    private fun showMessageOptions(item: ScheduledMessageItem) {
        val options = buildList {
            add(Option.SEND_NOW)
            add(Option.CANCEL)
            add(Option.RESCHEDULE)
            if (!item.isImage) add(Option.UPDATE)
        }
        AlertDialogFragment.show(
            supportFragmentManager,
            REQUEST_MESSAGE_OPTIONS,
            items = options.map { getString(it.label) }.toTypedArray(),
            extras = bundleOf(
                EXTRA_MESSAGE_ID to item.scheduledMessageId,
                EXTRA_MESSAGE_TEXT to item.text,
                EXTRA_OPTIONS to options.map { it.name }.toTypedArray(),
            ),
        )
    }

    /** Set in onCreate(), so that a dialog restored after a recreation still reaches the view model. */
    private fun setDialogResultListeners() {
        supportFragmentManager.setFragmentResultListener(REQUEST_MESSAGE_OPTIONS, this) { _, result ->
            val extras = result.getBundle(AlertDialogFragment.RESULT_EXTRAS) ?: return@setFragmentResultListener
            val messageId = extras.getLong(EXTRA_MESSAGE_ID)
            val option = extras.getStringArray(EXTRA_OPTIONS)
                ?.getOrNull(result.getInt(AlertDialogFragment.RESULT_WHICH))
                ?.let(Option::valueOf)
            when (option) {
                Option.SEND_NOW -> viewModel.sendNow(messageId)
                Option.CANCEL -> viewModel.cancel(messageId)
                Option.RESCHEDULE -> ScheduleTimePicker.show(supportFragmentManager, REQUEST_RESCHEDULE, bundleOf(EXTRA_MESSAGE_ID to messageId))
                Option.UPDATE -> AlertDialogFragment.show(
                    supportFragmentManager,
                    REQUEST_UPDATE_TEXT,
                    title = getString(R.string.update),
                    input = extras.getString(EXTRA_MESSAGE_TEXT).orEmpty(),
                    positiveButton = getString(R.string.update),
                    negativeButton = getString(R.string.cancel),
                    extras = bundleOf(EXTRA_MESSAGE_ID to messageId),
                )
                null -> Unit
            }
        }
        ScheduleTimePicker.setResultListener(supportFragmentManager, this, REQUEST_RESCHEDULE) { scheduledAt, extras ->
            viewModel.reschedule(extras.getLong(EXTRA_MESSAGE_ID), scheduledAt)
        }
        supportFragmentManager.setFragmentResultListener(REQUEST_UPDATE_TEXT, this) { _, result ->
            if (result.getInt(AlertDialogFragment.RESULT_WHICH) != DialogInterface.BUTTON_POSITIVE) return@setFragmentResultListener
            val messageId = result.getBundle(AlertDialogFragment.RESULT_EXTRAS)?.getLong(EXTRA_MESSAGE_ID) ?: return@setFragmentResultListener
            viewModel.updateText(messageId, result.getString(AlertDialogFragment.RESULT_INPUT).orEmpty())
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

    private enum class Option(val label: Int) {
        SEND_NOW(R.string.send_now),
        CANCEL(R.string.cancel_message),
        RESCHEDULE(R.string.reschedule),
        UPDATE(R.string.update),
    }

    companion object {
        private const val REQUEST_MESSAGE_OPTIONS = "scheduled_message_options"
        private const val REQUEST_RESCHEDULE = "reschedule"
        private const val REQUEST_UPDATE_TEXT = "update_text"
        private const val EXTRA_MESSAGE_ID = "scheduled_message_id"
        private const val EXTRA_MESSAGE_TEXT = "message_text"
        private const val EXTRA_OPTIONS = "options"

        fun newIntent(context: Context, channelUrl: String): Intent =
            Intent(context, ScheduledMessagesActivity::class.java)
                .putExtra(Constants.INTENT_KEY_CHANNEL_URL, channelUrl)
    }
}

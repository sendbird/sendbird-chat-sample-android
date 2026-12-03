package com.sendbird.chat.sample.groupchannel.polls.ui.groupchannel.polls

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.MenuItem
import android.widget.EditText
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.CompositeDateValidator
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.ProgressIndicator
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.setUpEdgeToEdge
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.ActivityCreatePollBinding
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Returns the created poll in [EXTRA_POLL_ID] and [EXTRA_POLL_TITLE]. */
class CreatePollActivity : AppCompatActivity() {
    private val viewModel: CreatePollViewModel by viewModels()
    private lateinit var binding: ActivityCreatePollBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCreatePollBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setUpEdgeToEdge()

        binding.toolbar.title = getString(R.string.create_poll_in, intent.getStringExtra(Constants.INTENT_KEY_CHANNEL_TITLE).orEmpty())
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        viewModel.optionTexts.forEachIndexed { index, text -> addOptionView(index, text) }
        binding.btnAddOption.setOnClickListener {
            viewModel.addOption()
            addOptionView(viewModel.optionTexts.lastIndex, "")
        }
        binding.btnCreatePoll.setOnClickListener {
            viewModel.create(
                title = binding.edPollTitle.text?.toString().orEmpty(),
                allowUserSuggestion = binding.cbUserSugestions.isChecked,
                allowMultipleVotes = binding.cbMultipleVotes.isChecked,
            )
        }
        binding.btnCloseAt.setOnClickListener {
            if (viewModel.state.value.closeAt != null) viewModel.clearCloseAt() else showDatePicker()
        }

        // The pickers come back after a recreation without their listeners.
        @Suppress("UNCHECKED_CAST")
        val datePicker = supportFragmentManager.findFragmentByTag(TAG_DATE_PICKER) as? MaterialDatePicker<Long>
        datePicker?.let(::listenTo)
        (supportFragmentManager.findFragmentByTag(TAG_TIME_PICKER) as? MaterialTimePicker)?.let(::listenTo)

        val progress = ProgressIndicator(this)
        collectWhileStarted(viewModel.state) { state ->
            progress.setShowing(state.isCreating)
            binding.btnCreatePoll.isEnabled = !state.isCreating
            binding.btnCloseAt.text = getString(if (state.closeAt == null) R.string.close_at else R.string.clear)
            binding.etCloseAt.text = state.closeAt?.let {
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it))
            }
        }
        collectWhileStarted(viewModel.toasts) { showToast(it) }
        collectWhileStarted(viewModel.created) { poll ->
            setResult(RESULT_OK, Intent().putExtra(EXTRA_POLL_ID, poll.pollId).putExtra(EXTRA_POLL_TITLE, poll.title))
            finish()
        }
    }

    /** The views keep no state of their own, because the ViewModel restores the texts. */
    private fun addOptionView(index: Int, text: String) {
        val editText = EditText(this).apply {
            hint = getString(R.string.option_hint, index + 1)
            isSaveEnabled = false
            setText(text)
            doAfterTextChanged { viewModel.setOptionText(index, it?.toString().orEmpty()) }
        }
        binding.llOptions.addView(editText)
    }

    /** Lets the user pick a day from today up to 30 days ahead, then the time. */
    private fun showDatePicker() {
        if (supportFragmentManager.findFragmentByTag(TAG_DATE_PICKER) != null ||
            supportFragmentManager.findFragmentByTag(TAG_TIME_PICKER) != null
        ) {
            return
        }
        val today = MaterialDatePicker.todayInUtcMilliseconds()
        val lastDay = today + MAX_DAYS_AHEAD * DAY_MILLIS
        val constraints = CalendarConstraints.Builder()
            .setStart(today)
            .setEnd(lastDay)
            .setValidator(CompositeDateValidator.allOf(listOf(DateValidatorPointForward.from(today), DateValidatorPointBackward.before(lastDay))))
            .build()
        val picker = MaterialDatePicker.Builder.datePicker()
            .setCalendarConstraints(constraints)
            .setSelection(today)
            .build()
        listenTo(picker)
        picker.show(supportFragmentManager, TAG_DATE_PICKER)
    }

    private fun listenTo(picker: MaterialDatePicker<Long>) {
        picker.addOnPositiveButtonClickListener { selection ->
            viewModel.onDatePicked(selection)
            showTimePicker()
        }
    }

    private fun showTimePicker() {
        val inOneHour = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(if (android.text.format.DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(inOneHour.get(Calendar.HOUR_OF_DAY))
            .setMinute(inOneHour.get(Calendar.MINUTE))
            .build()
        listenTo(picker)
        picker.show(supportFragmentManager, TAG_TIME_PICKER)
    }

    private fun listenTo(picker: MaterialTimePicker) {
        picker.addOnPositiveButtonClickListener { viewModel.onTimePicked(picker.hour, picker.minute) }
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

    companion object {
        const val EXTRA_POLL_ID = "poll_id"
        const val EXTRA_POLL_TITLE = "poll_title"

        private const val TAG_DATE_PICKER = "date_picker"
        private const val TAG_TIME_PICKER = "time_picker"
        private const val MAX_DAYS_AHEAD = 30
        private const val DAY_MILLIS = 24 * 60 * 60 * 1_000L

        fun newIntent(context: Context, channelTitle: String): Intent =
            Intent(context, CreatePollActivity::class.java)
                .putExtra(Constants.INTENT_KEY_CHANNEL_TITLE, channelTitle)
    }
}

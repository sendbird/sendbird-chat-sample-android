package com.sendbird.chat.sample.groupchannel.scheduled.message.ui

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.text.format.DateFormat
import android.widget.DatePicker
import android.widget.TimePicker
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.LifecycleOwner
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Picks a day, then a time on that day, in dialogs that are shown again after a configuration
 * change or process death. Days from today to 30 days ahead can be picked, the range in which the
 * server accepts scheduled messages.
 */
object ScheduleTimePicker {

    /**
     * Call [setResultListener] with the same [requestKey] in onCreate() first.
     *
     * @param extras Handed back with the picked time.
     */
    fun show(fragmentManager: FragmentManager, requestKey: String, extras: Bundle = Bundle.EMPTY) {
        DatePickerFragment.show(fragmentManager, "$requestKey.date", extras)
    }

    /** [onPicked] gets the picked time in milliseconds and the extras given to [show]. */
    fun setResultListener(
        fragmentManager: FragmentManager,
        owner: LifecycleOwner,
        requestKey: String,
        onPicked: (scheduledAt: Long, extras: Bundle) -> Unit,
    ) {
        fragmentManager.setFragmentResultListener("$requestKey.date", owner) { _, result ->
            TimePickerFragment.show(fragmentManager, "$requestKey.time", result)
        }
        fragmentManager.setFragmentResultListener("$requestKey.time", owner) { _, result ->
            val date = LocalDate.ofEpochDay(result.getLong(RESULT_EPOCH_DAY))
            val time = LocalTime.of(result.getInt(RESULT_HOUR), result.getInt(RESULT_MINUTE))
            val scheduledAt = LocalDateTime.of(date, time).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            onPicked(scheduledAt, result.getBundle(ARG_EXTRAS) ?: Bundle.EMPTY)
        }
    }

    class DatePickerFragment : DialogFragment(), DatePickerDialog.OnDateSetListener {
        override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
            val today = LocalDate.now()
            return DatePickerDialog(requireActivity(), this, today.year, today.monthValue - 1, today.dayOfMonth).apply {
                datePicker.minDate = System.currentTimeMillis()
                datePicker.maxDate = today.plusDays(MAX_DAYS_AHEAD).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }

        override fun onDateSet(view: DatePicker, year: Int, month: Int, dayOfMonth: Int) {
            val args = requireArguments()
            setFragmentResult(
                checkNotNull(args.getString(ARG_REQUEST_KEY)),
                Bundle().apply {
                    putLong(RESULT_EPOCH_DAY, LocalDate.of(year, month + 1, dayOfMonth).toEpochDay())
                    putBundle(ARG_EXTRAS, args.getBundle(ARG_EXTRAS))
                },
            )
        }

        companion object {
            fun show(fragmentManager: FragmentManager, requestKey: String, extras: Bundle) {
                if (fragmentManager.findFragmentByTag(requestKey) != null) return
                DatePickerFragment().apply { arguments = pickerArguments(requestKey, extras) }.show(fragmentManager, requestKey)
            }
        }
    }

    class TimePickerFragment : DialogFragment(), TimePickerDialog.OnTimeSetListener {
        override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
            val initial = LocalTime.now().plusMinutes(INITIAL_MINUTES_AHEAD)
            return TimePickerDialog(requireActivity(), this, initial.hour, initial.minute, DateFormat.is24HourFormat(requireActivity()))
        }

        /** The arguments hold the picked day and the extras, which are handed on with the time. */
        override fun onTimeSet(view: TimePicker, hourOfDay: Int, minute: Int) {
            val args = requireArguments()
            setFragmentResult(
                checkNotNull(args.getString(ARG_REQUEST_KEY)),
                Bundle(checkNotNull(args.getBundle(ARG_EXTRAS))).apply {
                    putInt(RESULT_HOUR, hourOfDay)
                    putInt(RESULT_MINUTE, minute)
                },
            )
        }

        companion object {
            fun show(fragmentManager: FragmentManager, requestKey: String, dateResult: Bundle) {
                if (fragmentManager.findFragmentByTag(requestKey) != null) return
                TimePickerFragment().apply { arguments = pickerArguments(requestKey, dateResult) }.show(fragmentManager, requestKey)
            }
        }
    }

    private fun pickerArguments(requestKey: String, extras: Bundle) = Bundle().apply {
        putString(ARG_REQUEST_KEY, requestKey)
        putBundle(ARG_EXTRAS, extras)
    }

    private const val MAX_DAYS_AHEAD = 30L
    private const val INITIAL_MINUTES_AHEAD = 10L

    private const val ARG_REQUEST_KEY = "requestKey"
    private const val ARG_EXTRAS = "extras"
    private const val RESULT_EPOCH_DAY = "epochDay"
    private const val RESULT_HOUR = "hour"
    private const val RESULT_MINUTE = "minute"
}

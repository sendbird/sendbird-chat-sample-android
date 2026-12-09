package com.sendbird.chat.sample.groupchannel.ui.time

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.viewModels
import com.sendbird.chat.module.utils.collectWhileStarted
import com.sendbird.chat.module.utils.showToast
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.databinding.FragmentSnoozeBinding
import java.util.Calendar

class SnoozeFragment : DialogFragment() {

    private val viewModel: SnoozeViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FragmentSnoozeBinding.inflate(inflater, container, false).root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentSnoozeBinding.bind(view)
        binding.until.setIs24HourView(true)
        binding.cancel.setOnClickListener { dismiss() }
        binding.updateSnooze.setOnClickListener { viewModel.snoozeUntil(binding.until.hour, binding.until.minute) }
        binding.deleteSnooze.setOnClickListener { viewModel.stop() }

        viewLifecycleOwner.collectWhileStarted(viewModel.state) { state ->
            val isLoaded = state.isSet != null
            binding.updateSnooze.setText(if (state.isSet == true) R.string.update else R.string.set)
            binding.updateSnooze.isEnabled = isLoaded && !state.isBusy
            binding.deleteSnooze.isVisible = state.isSet == true
            binding.deleteSnooze.isEnabled = !state.isBusy
        }
        viewLifecycleOwner.collectWhileStarted(viewModel.loadedEnd) { endTs ->
            val end = Calendar.getInstance().apply { timeInMillis = endTs }
            binding.until.hour = end.get(Calendar.HOUR_OF_DAY)
            binding.until.minute = end.get(Calendar.MINUTE)
        }
        viewLifecycleOwner.collectWhileStarted(viewModel.toasts) { showToast(it) }
        viewLifecycleOwner.collectWhileStarted(viewModel.done) { message ->
            showToast(message)
            dismiss()
        }
    }
}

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
import com.sendbird.chat.sample.groupchannel.databinding.FragmentDndBinding

class DndFragment : DialogFragment() {

    private val viewModel: DndViewModel by viewModels()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        FragmentDndBinding.inflate(inflater, container, false).root

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val binding = FragmentDndBinding.bind(view)
        binding.startTime.setIs24HourView(true)
        binding.endTime.setIs24HourView(true)
        binding.cancel.setOnClickListener { dismiss() }
        binding.updateDnd.setOnClickListener {
            viewModel.save(
                fromMinutes = binding.startTime.hour * 60 + binding.startTime.minute,
                toMinutes = binding.endTime.hour * 60 + binding.endTime.minute,
            )
        }
        binding.deleteDnd.setOnClickListener { viewModel.delete() }

        viewLifecycleOwner.collectWhileStarted(viewModel.state) { state ->
            val isLoaded = state.isSet != null
            binding.updateDnd.setText(if (state.isSet == true) R.string.update else R.string.set)
            binding.updateDnd.isEnabled = isLoaded && !state.isBusy
            binding.deleteDnd.isVisible = state.isSet == true
            binding.deleteDnd.isEnabled = !state.isBusy
        }
        viewLifecycleOwner.collectWhileStarted(viewModel.loadedRange) { range ->
            binding.startTime.hour = range.fromMinutes / 60
            binding.startTime.minute = range.fromMinutes % 60
            binding.endTime.hour = range.toMinutes / 60
            binding.endTime.minute = range.toMinutes % 60
        }
        viewLifecycleOwner.collectWhileStarted(viewModel.toasts) { showToast(it) }
        viewLifecycleOwner.collectWhileStarted(viewModel.done) { message ->
            showToast(message)
            dismiss()
        }
    }
}

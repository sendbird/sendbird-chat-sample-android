package com.sendbird.chat.sample.groupchannel.reactions.ui.groupchannel

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.os.bundleOf
import androidx.core.view.children
import androidx.fragment.app.DialogFragment
import com.sendbird.chat.sample.groupchannel.reactions.databinding.FragmentReactionBinding

/** Picks a reaction to add, or one of the current user's reactions, shown in bold, to remove. */
class ReactDialog : DialogFragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = FragmentReactionBinding.inflate(inflater, container, false)
        val args = requireArguments()
        val myReactions = args.getStringArray(KEY_MY_REACTIONS).orEmpty().toSet()
        binding.root.children.filterIsInstance<TextView>().forEach { reactionView ->
            val reaction = reactionView.text.toString()
            if (reaction in myReactions) reactionView.setTypeface(null, Typeface.BOLD)
            reactionView.setOnClickListener {
                // A fragment result reaches the activity also when the dialog was recreated.
                parentFragmentManager.setFragmentResult(
                    REQUEST_KEY,
                    bundleOf(KEY_MESSAGE_KEY to args.getString(KEY_MESSAGE_KEY), KEY_REACTION to reaction),
                )
                dismiss()
            }
        }
        return binding.root
    }

    companion object {
        const val REQUEST_KEY = "react_request"
        const val KEY_MESSAGE_KEY = "message_key"
        const val KEY_REACTION = "reaction"
        private const val KEY_MY_REACTIONS = "my_reactions"

        fun newInstance(messageKey: String, myReactions: List<String>) = ReactDialog().apply {
            arguments = bundleOf(KEY_MESSAGE_KEY to messageKey, KEY_MY_REACTIONS to myReactions.toTypedArray())
        }
    }
}

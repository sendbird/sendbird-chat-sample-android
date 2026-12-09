package com.sendbird.chat.module.ui

import android.app.Dialog
import android.content.DialogInterface
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.setFragmentResult
import com.sendbird.chat.module.utils.dp

/**
 * An AlertDialog that is shown again after a configuration change or process death. The choice is
 * sent as a fragment result to the fragment manager the dialog was shown with, under its request
 * key: [RESULT_WHICH] holds the index of the picked item, a DialogInterface.BUTTON_* value or
 * [CANCELED], [RESULT_INPUT] the entered text when the dialog has an input field, and
 * [RESULT_EXTRAS] the extras given to [show].
 */
class AlertDialogFragment : DialogFragment() {

    private var input: EditText? = null

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val args = requireArguments()
        val builder = AlertDialog.Builder(requireActivity())
        args.getString(ARG_TITLE)?.let { builder.setTitle(it) }
        args.getString(ARG_MESSAGE)?.let { builder.setMessage(it) }
        args.getStringArray(ARG_ITEMS)?.let { items -> builder.setItems(items) { _, which -> sendResult(which) } }
        args.getString(ARG_INPUT)?.let { text -> builder.setView(createInput(text, savedInstanceState)) }
        args.getString(ARG_POSITIVE)?.let { builder.setPositiveButton(it) { _, _ -> sendResult(DialogInterface.BUTTON_POSITIVE) } }
        args.getString(ARG_NEGATIVE)?.let { builder.setNegativeButton(it) { _, _ -> sendResult(DialogInterface.BUTTON_NEGATIVE) } }
        return builder.create()
    }

    /** The dialog restores the entered text by the view ID, so the initial text is set only once. */
    private fun createInput(initialText: String, savedInstanceState: Bundle?): FrameLayout {
        val editText = EditText(requireContext()).apply {
            id = android.R.id.edit
            inputType = InputType.TYPE_CLASS_TEXT
            if (savedInstanceState == null) setText(initialText)
            layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                leftMargin = 20.dp()
                rightMargin = 20.dp()
            }
        }
        input = editText
        return FrameLayout(requireContext()).apply { addView(editText) }
    }

    override fun onCancel(dialog: DialogInterface) {
        super.onCancel(dialog)
        sendResult(CANCELED)
    }

    private fun sendResult(which: Int) {
        val args = requireArguments()
        setFragmentResult(
            checkNotNull(args.getString(ARG_REQUEST_KEY)),
            Bundle().apply {
                putInt(RESULT_WHICH, which)
                input?.let { putString(RESULT_INPUT, it.text.toString()) }
                putBundle(RESULT_EXTRAS, args.getBundle(ARG_EXTRAS))
            },
        )
    }

    companion object {
        const val RESULT_WHICH = "which"
        const val RESULT_INPUT = "input"
        const val RESULT_EXTRAS = "extras"

        /** [RESULT_WHICH] when the dialog was canceled, for example with the back button. */
        const val CANCELED = Int.MIN_VALUE

        private const val ARG_REQUEST_KEY = "requestKey"
        private const val ARG_TITLE = "title"
        private const val ARG_MESSAGE = "message"
        private const val ARG_ITEMS = "items"
        private const val ARG_INPUT = "input"
        private const val ARG_POSITIVE = "positive"
        private const val ARG_NEGATIVE = "negative"
        private const val ARG_EXTRAS = "extras"

        /**
         * [requestKey] is also the fragment tag. Does nothing while a dialog with that tag is shown,
         * so that a double tap does not show two.
         *
         * @param input The initial text of an input field, or null for a dialog without one.
         */
        fun show(
            fragmentManager: FragmentManager,
            requestKey: String,
            title: String? = null,
            message: String? = null,
            items: Array<String>? = null,
            input: String? = null,
            positiveButton: String? = null,
            negativeButton: String? = null,
            extras: Bundle = Bundle.EMPTY,
        ) {
            if (fragmentManager.findFragmentByTag(requestKey) != null) return
            AlertDialogFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_REQUEST_KEY, requestKey)
                    putString(ARG_TITLE, title)
                    putString(ARG_MESSAGE, message)
                    putStringArray(ARG_ITEMS, items)
                    putString(ARG_INPUT, input)
                    putString(ARG_POSITIVE, positiveButton)
                    putString(ARG_NEGATIVE, negativeButton)
                    putBundle(ARG_EXTRAS, extras)
                }
            }.show(fragmentManager, requestKey)
        }
    }
}

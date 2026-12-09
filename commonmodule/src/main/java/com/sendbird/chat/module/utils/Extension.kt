package com.sendbird.chat.module.utils

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Context.CLIPBOARD_SERVICE
import android.content.res.Resources.getSystem
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.Toast
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.fragment.app.Fragment


fun Context.showToast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

fun Context.showToast(msgId: Int) {
    Toast.makeText(this, getString(msgId), Toast.LENGTH_SHORT).show()
}

fun Fragment.showToast(msg: String) {
    Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
}

fun Fragment.showToast(msgId: Int) {
    Toast.makeText(requireContext(), getString(msgId), Toast.LENGTH_SHORT).show()
}

fun Context.showLongToast(msgId: Int) {
    Toast.makeText(this, getString(msgId), Toast.LENGTH_LONG).show()
}

fun Int.dp(): Int {
    val metrics = getSystem().displayMetrics
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, this.toFloat(), metrics).toInt()
}

fun Activity.showProgress(): Int {
    val progressBar = ProgressBar(applicationContext)
    progressBar.id = View.generateViewId()
    val progressbarId = progressBar.id
    val params = ConstraintLayout.LayoutParams(
        ConstraintLayout.LayoutParams.WRAP_CONTENT,
        ConstraintLayout.LayoutParams.WRAP_CONTENT
    )
    params.topToTop = ConstraintLayout.LayoutParams.PARENT_ID
    params.bottomToBottom = ConstraintLayout.LayoutParams.PARENT_ID
    params.startToStart = ConstraintLayout.LayoutParams.PARENT_ID
    params.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID
    progressBar.layoutParams = params
    val viewGroup =
        (findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0) as ViewGroup
    viewGroup.addView(progressBar)
    return progressbarId
}

fun Activity.hideProgress(progressbarId: Int) {
    if (progressbarId != -1) {
        val progressBar = findViewById<ProgressBar>(progressbarId)
        val viewGroup =
            (findViewById<View>(android.R.id.content) as ViewGroup).getChildAt(0) as ViewGroup
        viewGroup.removeView(progressBar)
    }
}

fun Context.copy(text: String){
    val clipboard: ClipboardManager? = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager?
    val clip = ClipData.newPlainText("label", text)
    clipboard?.setPrimaryClip(clip)
}

fun Context.getAppName(): String = applicationInfo.loadLabel(packageManager).toString()

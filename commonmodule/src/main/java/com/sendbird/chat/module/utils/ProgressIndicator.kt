package com.sendbird.chat.module.utils

import android.app.Activity

/** The progress bar of [showProgress], shown in the center of one activity while it is busy. */
class ProgressIndicator(private val activity: Activity) {

    private var progressId = NO_PROGRESS

    fun setShowing(showing: Boolean) {
        if (showing && progressId == NO_PROGRESS) {
            progressId = activity.showProgress()
        } else if (!showing && progressId != NO_PROGRESS) {
            activity.hideProgress(progressId)
            progressId = NO_PROGRESS
        }
    }

    private companion object {
        const val NO_PROGRESS = -1
    }
}

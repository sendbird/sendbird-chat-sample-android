package com.sendbird.chat.module.utils

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel

fun AndroidViewModel.getString(@StringRes resId: Int, vararg formatArgs: Any?): String =
    getApplication<Application>().getString(resId, *formatArgs)

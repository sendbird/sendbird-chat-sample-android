package com.sendbird.chat.module.utils

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

const val SP_KEY_USER_ID = "user_id"
const val SP_KEY_CHANNEL_TIMESTAMP = "channel_time_stamp"
const val SP_KEY_NOTIFICATION_PERMISSION_REQUESTED = "notification_permission_requested"

object SharedPreferenceUtils {
    private const val TAG = "SharedPreferenceUtils"
    private lateinit var sharedPreferences: SharedPreferences

    fun init(context: Context) {
        sharedPreferences = context.getSharedPreferences(context.packageName, Context.MODE_PRIVATE)
    }

    var userId: String?
        get() = sharedPreferences.getString(SP_KEY_USER_ID, "")
        set(value) = sharedPreferences.edit { it.putString(SP_KEY_USER_ID, value) }

    var channelTSMap: ConcurrentHashMap<String, Long>
        get() {
            val outputMap = ConcurrentHashMap<String, Long>()
            val jsonString =
                sharedPreferences.getString(SP_KEY_CHANNEL_TIMESTAMP, JSONObject().toString())
                    ?: return outputMap
            try {
                val jsonObject = JSONObject(jsonString)
                val keysItr = jsonObject.keys()
                while (keysItr.hasNext()) {
                    val key = keysItr.next()
                    val value = jsonObject.getLong(key)
                    outputMap[key] = value
                }
            } catch (e: Exception) {
                Log.w(TAG, "The saved channel positions are malformed.", e)
            }
            return outputMap
        }
        set(hashMap) = sharedPreferences.edit {
            val jsonObject = JSONObject(hashMap as Map<*, *>)
            val jsonString = jsonObject.toString()
            it.remove(SP_KEY_CHANNEL_TIMESTAMP)
            it.putString(SP_KEY_CHANNEL_TIMESTAMP, jsonString)
        }

    /** Kept at logout, so that a declined permission is not asked for again. */
    var notificationPermissionRequested: Boolean
        get() = sharedPreferences.getBoolean(SP_KEY_NOTIFICATION_PERMISSION_REQUESTED, false)
        set(value) = sharedPreferences.edit { it.putBoolean(SP_KEY_NOTIFICATION_PERMISSION_REQUESTED, value) }

    /** Forgets the logged-out user. */
    fun clear() {
        sharedPreferences.edit {
            it.remove(SP_KEY_USER_ID)
            it.remove(SP_KEY_CHANNEL_TIMESTAMP)
        }
    }

    private inline fun SharedPreferences.edit(operation: (SharedPreferences.Editor) -> Unit) {
        val editor = this.edit()
        operation(editor)
        editor.apply()
    }

}
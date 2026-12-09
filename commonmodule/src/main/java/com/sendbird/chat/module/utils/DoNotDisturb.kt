package com.sendbird.chat.module.utils

import com.sendbird.android.DayOfWeek
import com.sendbird.android.DndTimeWindow
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import java.util.TimeZone

/** A daily Do Not Disturb range. [fromMinutes] and [toMinutes] are minutes of the day. */
data class DoNotDisturbRange(val fromMinutes: Int, val toMinutes: Int)

/**
 * The current user's daily Do Not Disturb on the server.
 *
 * The server applies the weekly schedule only while its do_not_disturb flag is on, and
 * setWeeklyDoNotDisturb() does not turn that flag on. Only the deprecated setDoNotDisturb() sets it,
 * and only the deprecated getDoNotDisturb() returns it.
 * Turning it off this way also keeps the other push preferences, which clearWeeklyDoNotDisturb() resets.
 * The range still goes through the weekly API because a stored weekly schedule takes precedence over
 * the range of setDoNotDisturb(), which does not replace it.
 */
@Suppress("DEPRECATION")
object DoNotDisturb {

    private const val LAST_MINUTE = 23 * 60 + 59

    /** Returns the range, or null when Do Not Disturb is off. */
    fun get(handler: (range: DoNotDisturbRange?, e: SendbirdException?) -> Unit) {
        SendbirdChat.getDoNotDisturb { isOn, startHour, startMin, endHour, endMin, _, e ->
            if (e != null || !isOn) {
                handler(null, e)
                return@getDoNotDisturb
            }
            SendbirdChat.getWeeklyDoNotDisturb { result, weeklyError ->
                if (weeklyError != null) {
                    handler(null, weeklyError)
                    return@getWeeklyDoNotDisturb
                }
                // Without a weekly schedule, such as when only setDoNotDisturb() set the range, the
                // server applies the range of setDoNotDisturb().
                val range = result?.schedules?.toDailyRange()
                    ?: DoNotDisturbRange(startHour * 60 + startMin, endHour * 60 + endMin)
                handler(range, null)
            }
        }
    }

    /** Turns Do Not Disturb on for [range] every day, or off when [range] is null. */
    fun set(range: DoNotDisturbRange?, handler: (e: SendbirdException?) -> Unit) {
        val timeZone = TimeZone.getDefault()
        val setFlag = {
            SendbirdChat.setDoNotDisturb(
                range != null,
                (range?.fromMinutes ?: 0) / 60,
                (range?.fromMinutes ?: 0) % 60,
                (range?.toMinutes ?: 0) / 60,
                (range?.toMinutes ?: 0) % 60,
                timeZone.id,
            ) { e -> handler(e) }
        }
        if (range == null) {
            setFlag()
            return
        }
        SendbirdChat.setWeeklyDoNotDisturb(range.toDailySchedule(), timeZone) { e ->
            if (e != null) handler(e) else setFlag()
        }
    }

    private fun window(fromMinutes: Int, toMinutes: Int) =
        DndTimeWindow(fromMinutes / 60, fromMinutes % 60, toMinutes / 60, toMinutes % 60)

    /**
     * The same range on every day of the week. A range that crosses midnight, such as 22:00 to 07:00,
     * becomes two windows per day, because a [DndTimeWindow] must start before it ends. A window can
     * end at 23:59 at the latest, so 23:59 stands for midnight, as in [DndTimeWindow.fullDay]. A range
     * that starts at 23:59 therefore loses its evening minute and reads back as starting at 00:00.
     */
    private fun DoNotDisturbRange.toDailySchedule(): Map<DayOfWeek, List<DndTimeWindow>> {
        val windows = when {
            fromMinutes == toMinutes -> listOf(DndTimeWindow.fullDay())
            fromMinutes < toMinutes -> listOf(window(fromMinutes, toMinutes))
            else -> buildList {
                if (toMinutes > 0) add(window(0, toMinutes))
                if (fromMinutes < LAST_MINUTE) add(window(fromMinutes, LAST_MINUTE))
            }
        }
        return DayOfWeek.entries.associateWith { windows }
    }

    /**
     * Reads back the range written by [toDailySchedule]. Null if there is none. An end of 23:59 reads
     * as midnight, so a full day reads as 00:00 to 00:00.
     */
    private fun Map<DayOfWeek, List<DndTimeWindow>>.toDailyRange(): DoNotDisturbRange? {
        val windows = values.firstOrNull { it.isNotEmpty() } ?: return null
        fun DndTimeWindow.start() = startHour * 60 + startMinute
        fun DndTimeWindow.end() = (endHour * 60 + endMinute).let { if (it == LAST_MINUTE) 0 else it }
        return if (windows.size == 1) {
            DoNotDisturbRange(windows[0].start(), windows[0].end())
        } else {
            val evening = windows.maxBy { it.start() }
            val morning = windows.minBy { it.start() }
            DoNotDisturbRange(evening.start(), morning.end())
        }
    }
}

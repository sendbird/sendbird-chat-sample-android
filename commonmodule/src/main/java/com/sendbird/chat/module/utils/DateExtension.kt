package com.sendbird.chat.module.utils

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

fun Long.toChatTime(): String {
    return if (this.equalDate(currentMillisecond())) {
        this.toTime()
    } else {
        this.toDate()
    }
}

fun Long.equalDate(compareMillisecond: Long): Boolean =
    toLocalDateTime().toLocalDate() == compareMillisecond.toLocalDateTime().toLocalDate()

fun Long.equalTime(compareMillisecond: Long): Boolean =
    toLocalDateTime().truncatedTo(ChronoUnit.MINUTES) == compareMillisecond.toLocalDateTime().truncatedTo(ChronoUnit.MINUTES)

fun Long.toTime(): String {
    val formatter = DateTimeFormatter.ofPattern("hh:mm a")
    return toLocalDateTime().format(formatter)
}

/** The date in the short form of the device locale, such as "Dec 3, 2026", as the compose apps show it in lists. */
fun Long.toDate(): String =
    toLocalDateTime().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/** The date with the day of the week, such as "Thursday, December 3, 2026", as the compose apps show it above a day of messages. */
fun Long.toFullDate(): String =
    toLocalDateTime().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL))

private fun Long.toLocalDateTime(): LocalDateTime =
    Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDateTime()

fun currentMillisecond(): Long = System.currentTimeMillis()

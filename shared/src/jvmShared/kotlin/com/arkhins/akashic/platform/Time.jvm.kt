package com.arkhins.akashic.platform

import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

actual fun localStamp(millis: Long, now: Long): String {
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val yesterday = (today.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    fun same(a: Calendar, b: Calendar) = a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    // Newer Java writes a narrow space before AM and PM, which the app's font has no glyph for.
    val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis)).replace('\u202F', ' ').replace('\u00A0', ' ')
    val date = "${then.get(Calendar.DAY_OF_MONTH)} ${MONTHS[then.get(Calendar.MONTH)]}"
    val day = when {
        same(then, today) -> "today"
        same(then, yesterday) -> "yesterday"
        then.get(Calendar.YEAR) == today.get(Calendar.YEAR) -> date
        else -> "$date ${then.get(Calendar.YEAR)}"
    }
    return "$day, $time"
}

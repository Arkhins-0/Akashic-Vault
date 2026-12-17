package com.arkhins.akashic.platform

import java.util.Calendar

actual fun localHour(): Float {
    val c = Calendar.getInstance()
    return c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60f + c.get(Calendar.SECOND) / 3600f
}

actual fun localNow(): IntArray {
    val t = java.time.LocalDateTime.now()
    return intArrayOf(t.year, t.monthValue, t.dayOfMonth, t.hour * 60 + t.minute)
}

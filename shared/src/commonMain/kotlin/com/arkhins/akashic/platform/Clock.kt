package com.arkhins.akashic.platform

/** The hour of the day on the device's clock, with minutes as a fraction: 18.5 is half past six in the evening. */
expect fun localHour(): Float

/** Today on the device's clock: year, month (1–12), day, and the minute of the day (0–1439). */
expect fun localNow(): IntArray

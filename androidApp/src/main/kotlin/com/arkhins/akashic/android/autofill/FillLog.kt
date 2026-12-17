package com.arkhins.akashic.android.autofill

import com.arkhins.akashic.android.AkashicApplication
import com.arkhins.akashic.autofill.FillNotes

/**
 * The last sign-in screens autofill was asked about, for the Autofill page to show why a site got
 * nothing. Only the site or app, which boxes were found and how many logins matched: never a
 * username or a password.
 */
object FillLog {
    const val OFFERED = FillNotes.OFFERED
    const val NOTHING_SAVED = FillNotes.NOTHING_SAVED
    const val LOCKED = FillNotes.LOCKED
    const val NO_BOXES = FillNotes.NO_BOXES
    const val NO_SITE = FillNotes.NO_SITE

    fun note(app: AkashicApplication, where: String, what: String, seen: Seen, count: Int) {
        runCatching {
            val boxes = (if (seen.username != null) "u" else "") + (if (seen.password != null) "p" else "") + (if (seen.guessed) "g" else "")
            FillNotes.add(app.platform.files, com.arkhins.akashic.platform.nowMillis(), where, what, boxes, count)
        }
    }
}

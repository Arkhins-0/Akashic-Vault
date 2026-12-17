package com.arkhins.akashic

import androidx.compose.ui.text.AnnotatedString
import com.arkhins.akashic.ui.screens.DaySlashes
import com.arkhins.akashic.ui.screens.dayDigits
import com.arkhins.akashic.ui.screens.slashed
import kotlin.test.Test
import kotlin.test.assertEquals

class DayDigitsTest {
    @Test
    fun slashesGoInAsItsTyped() {
        assertEquals("1", slashed("1"))
        assertEquals("11/0", slashed("110"))
        assertEquals("11/08", slashed("1108"))
        assertEquals("11/08/2004", slashed("11082004"))
    }

    @Test
    fun keptDaysComeBackAsDigits() {
        assertEquals("11082004", dayDigits("11/08/2004"))
        assertEquals("01082004", dayDigits("1/8/2004"))
        assertEquals("2012", dayDigits("20-12"))
        assertEquals("1108", dayDigits("1108"))
    }

    @Test
    fun theCursorStaysWhereItWas() {
        val t = DaySlashes.filter(AnnotatedString("110820"))
        assertEquals("11/08/20", t.text.text)
        for (i in 0..6) assertEquals(i, t.offsetMapping.transformedToOriginal(t.offsetMapping.originalToTransformed(i)))
        assertEquals(8, t.offsetMapping.originalToTransformed(6))
    }
}

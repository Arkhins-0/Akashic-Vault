package com.arkhins.akashic.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp

/**
 * A calendar button beside a typed date: the device's own date picker on a phone, the standard
 * Material one where the platform has none. [initial] and the day handed back are UTC midnight.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickButton(initial: Long, tint: Tint, label: String, onPicked: (Long) -> Unit) {
    val own = LocalAppState.current?.platform?.pickDate
    val haptics = LocalHapticFeedback.current
    var asking by remember { mutableStateOf(false) }
    IconButton({
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (own != null) own(initial, onPicked) else asking = true
    }, Modifier.size(40.dp)) {
        Icon(Icons.Rounded.CalendarMonth, "Pick the $label", Modifier.size(22.dp), tint = tint.ink)
    }
    if (asking) {
        val s = rememberDatePickerState(initialSelectedDateMillis = initial.takeIf { it > 0 })
        DatePickerDialog(
            onDismissRequest = { asking = false },
            confirmButton = { TextButton({ s.selectedDateMillis?.let(onPicked); asking = false }) { Text("Use this") } },
            dismissButton = { TextButton({ asking = false }) { Text("Cancel") } },
        ) { DatePicker(s) }
    }
}

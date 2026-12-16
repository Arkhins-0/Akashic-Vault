package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.components.Group
import com.arkhins.akashic.ui.components.PageTop
import com.arkhins.akashic.ui.components.Section
import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint

/** Settings → Motion and haptics: cards stacking at the edges, the ticks while scrolling, the bar, and taps. */
@Composable
fun MotionScreen(state: AppState) {
    val s by state.settings.state.collectAsState()
    Page {
        PageTop({ state.pop() }, "Settings", "Motion and haptics", motionLine(s.growRows, s.scrollHaptics), Tint.RECOVERY, Icons.Rounded.Vibration)
        Section("Scrolling")
        Group {
            row { FormToggle(Icons.Rounded.Layers, Tint.RECOVERY, "Cards stack at the edges", s.growRows, detail = "They tuck under each other at the top and bottom") { on -> state.settings.update { it.copy(growRows = on) } } }
            row { FormToggle(Icons.Rounded.Vibration, Tint.RECOVERY, "Scroll haptics", s.scrollHaptics, detail = "A light tick as each row settles") { on -> state.settings.update { it.copy(scrollHaptics = on) } } }
            if (s.scrollHaptics) row {
                FormChoice(Icons.Rounded.GraphicEq, Tint.RECOVERY, "Strength", listOf(0 to "Light", 1 to "Normal", 2 to "Strong"), s.hapticStrength) { v ->
                    state.settings.update { it.copy(hapticStrength = v) }
                }
            }
            row { FormToggle(Icons.Rounded.VerticalAlignBottom, Tint.CODE, "Hide the bar on scroll", s.hideBar, detail = "Back as soon as you scroll up") { on -> state.settings.update { it.copy(hideBar = on) } } }
        }
        Section("Taps")
        Group {
            row { FormToggle(Icons.Rounded.TouchApp, Tint.NEUTRAL, "Tap haptics", s.tapHaptics, detail = "Buttons, tabs and switches") { on -> state.settings.update { it.copy(tapHaptics = on) } } }
            row { FormToggle(Icons.Rounded.BackHand, Tint.NEUTRAL, "Hold pulse", s.holdHaptics, detail = "When a hold copies or opens something") { on -> state.settings.update { it.copy(holdHaptics = on) } } }
        }
        SoftNote("Haptics follow your device's own touch vibration setting.", Tint.RECOVERY, Icons.Rounded.Info)
    }
}

internal fun motionLine(grow: Boolean, ticks: Boolean) = when {
    grow && ticks -> "Cards stack · ticks"
    grow -> "Cards stack"
    ticks -> "Ticks while scrolling"
    else -> "Still"
}

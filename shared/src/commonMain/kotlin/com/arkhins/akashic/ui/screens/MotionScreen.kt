package com.arkhins.akashic.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BackHand
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.arkhins.akashic.ui.AppState

import com.arkhins.akashic.ui.components.PageTop

import com.arkhins.akashic.ui.components.SoftNote
import com.arkhins.akashic.ui.components.Tint

/** Settings → Motion and haptics: cards stacking at the edges, the ticks while scrolling, the bar, and taps. */
@Composable
fun MotionScreen(state: AppState) {
    val s by state.settings.state.collectAsState()
    Page {
        PageTop({ state.pop() }, "Settings", "Motion and haptics", motionLine(s.growRows, s.scrollHaptics), Tint.RECOVERY, Icons.Rounded.Vibration)
        LayerHeader(Icons.Rounded.SwipeVertical, Tint.RECOVERY, "Scrolling")
        CfgGrid {
            tile { m -> CfgTile(Icons.Rounded.Layers, Tint.RECOVERY, "Cards stack at the edges", m, line = "They tuck under each other at the top and bottom", checked = s.growRows, onToggle = { on -> state.settings.update { it.copy(growRows = on) } }) }
            tile { m -> CfgTile(Icons.Rounded.VerticalAlignBottom, Tint.CODE, "Hide the bar on scroll", m, line = "Back as soon as you scroll up", checked = s.hideBar, onToggle = { on -> state.settings.update { it.copy(hideBar = on) } }) }
            tile { m -> CfgTile(Icons.Rounded.Vibration, Tint.RECOVERY, "Scroll haptics", m, line = "A light tick as each row settles", checked = s.scrollHaptics, onToggle = { on -> state.settings.update { it.copy(scrollHaptics = on) } }) }
        }
        if (s.scrollHaptics) CfgChoice(Icons.Rounded.GraphicEq, Tint.RECOVERY, "Strength", listOf(0 to "Light", 1 to "Normal", 2 to "Strong"), s.hapticStrength) { v ->
            state.settings.update { it.copy(hapticStrength = v) }
        }
        LayerHeader(Icons.Rounded.TouchApp, Tint.NEUTRAL, "Taps")
        CfgGrid {
            tile { m -> CfgTile(Icons.Rounded.TouchApp, Tint.NEUTRAL, "Tap haptics", m, line = "Buttons, tabs and switches", checked = s.tapHaptics, onToggle = { on -> state.settings.update { it.copy(tapHaptics = on) } }) }
            tile { m -> CfgTile(Icons.Rounded.BackHand, Tint.NEUTRAL, "Hold pulse", m, line = "When a hold copies or opens something", checked = s.holdHaptics, onToggle = { on -> state.settings.update { it.copy(holdHaptics = on) } }) }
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

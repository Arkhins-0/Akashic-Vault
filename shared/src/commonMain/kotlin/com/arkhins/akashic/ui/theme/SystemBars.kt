package com.arkhins.akashic.ui.theme

import androidx.compose.runtime.Composable

/**
 * Light or dark icons in the status and navigation bars, from the app's own dark setting rather
 * than the phone's: with Dark or OLED chosen on a phone in light mode, dark icons would vanish on
 * the black page.
 */
@Composable
expect fun SystemBars(dark: Boolean)

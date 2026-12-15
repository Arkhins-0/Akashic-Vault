package com.arkhins.akashic.ui

import androidx.compose.runtime.Composable

// On the desktop, Esc goes back (handled at the app root).
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

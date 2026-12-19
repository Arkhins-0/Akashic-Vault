package com.arkhins.akashic.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.arkhins.akashic.platform.DesktopPlatform
import com.arkhins.akashic.ui.AkashicApp
import com.arkhins.akashic.ui.AppState
import com.arkhins.akashic.ui.desktop.DesktopApp
import kotlinx.coroutines.delay
import java.awt.Frame
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent

fun main(args: Array<String>) {
    // The C# Windows app runs this with --engine: the vault without a window, spoken to over stdin and stdout.
    if ("--engine" in args) {
        System.getProperty("akashic.version")?.let { v ->
            com.arkhins.akashic.update.AppInfo.version = v.substringBefore('+')
            com.arkhins.akashic.update.AppInfo.build = v.substringAfter('+', "")
        }
        com.arkhins.akashic.engine.Engine.run(args)
        return
    }
    window()
}

private fun window() = application {
    // The version this build was packaged with: 1.0.0+w347d5f.
    System.getProperty("akashic.version")?.let { v ->
        com.arkhins.akashic.update.AppInfo.version = v.substringBefore('+')
        com.arkhins.akashic.update.AppInfo.build = v.substringAfter('+', "")
    }
    // Room for the sidebar beside a full page; centred on the screen it opens on.
    val windowState = rememberWindowState(
        size = DpSize(1280.dp, 820.dp),
        position = androidx.compose.ui.window.WindowPosition(androidx.compose.ui.Alignment.Center),
    )
    var frame: Frame? = null
    // -Dakashic.ui=old opens the phone's layout in a window, as before the Windows shell.
    val oldUi = System.getProperty("akashic.ui") == "old"

    val state = remember {
        AppState(
            DesktopPlatform(
                window = { frame },
                hideWindowWhile = { block ->
                    val f = frame
                    f?.isVisible = false
                    delay(250) // let the window disappear before the screen is captured
                    try { block() } finally { f?.isVisible = true; f?.toFront() }
                },
            ),
        )
    }

    Window(onCloseRequest = ::exitApplication, state = windowState, title = "Akashic Vault") {
        frame = window
        window.minimumSize = java.awt.Dimension(if (oldUi) 420 else 900, 600)
        LaunchedEffect(window) {
            // A minimised window counts as "left the app" for the auto-lock. Losing focus doesn't:
            // a file dialog or the screen QR reader would otherwise lock the vault.
            window.addWindowListener(object : WindowAdapter() {
                override fun windowIconified(e: WindowEvent) = state.onBackground()
                override fun windowDeiconified(e: WindowEvent) = state.onForeground()
            })
        }
        if (oldUi) AkashicApp(state) else DesktopApp(state)
    }
}

package com.arkhins.akashic.desktop

import com.arkhins.akashic.engine.Engine
import com.arkhins.akashic.update.AppInfo

/**
 * The vault's engine for the Windows app (windowsApp/, C#): no window of its own. The Windows app
 * starts it hidden and talks to it over stdin and stdout, one JSON line a request.
 */
fun main(args: Array<String>) {
    // The version this build was packaged with: 1.4.4+w523c482.
    System.getProperty("akashic.version")?.let { v ->
        AppInfo.version = v.substringBefore('+')
        AppInfo.build = v.substringAfter('+', "")
    }
    Engine.run(args)
}

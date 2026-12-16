package com.arkhins.akashic.update

import kotlinx.coroutines.flow.StateFlow

/**
 * Which of the three apps this is. Each installs side by side and shows its mark after the version:
 * release "1.0.0", beta "1.0.0-β", alpha (the test build from the PC) "1.0.0-α".
 */
enum class AppChannel(val mark: String) {
    Stable(""), Beta("-β"), Alpha("-α");

    companion object {
        fun fromPackageName(packageName: String): AppChannel = when {
            packageName.endsWith(".alpha") -> Alpha
            packageName.endsWith(".beta") -> Beta
            else -> Stable
        }
    }
}

/** The running app's version, set by the platform when it starts. */
object AppInfo {
    var version: String = "0.0.0"

    /** The build it came from, after the plus sign of 1.0.0+a347d5f: a letter for the platform and the commit. */
    var build: String = ""
    var channel: AppChannel = AppChannel.Stable

    /** "1.0.0", "1.0.0-β" or "1.0.0-α". */
    fun label(): String = version + channel.mark

    /** With the build: "1.0.0+a347d5f", "1.0.0-β+a347d5f". */
    fun full(): String = label() + if (build.isBlank()) "" else "+$build"
}

/** A newer build on GitHub Releases. */
class UpdateInfo(val version: String, val notes: String, val releaseUrl: String, val hasApk: Boolean)

/** Where an offered update has got to. */
sealed interface UpdateStage {
    val info: UpdateInfo

    class Available(override val info: UpdateInfo) : UpdateStage
    /** [fraction] is 0..1, or below 0 when the size isn't known. */
    class Downloading(override val info: UpdateInfo, val fraction: Float) : UpdateStage
    class NeedsPermission(override val info: UpdateInfo) : UpdateStage
    class Installing(override val info: UpdateInfo) : UpdateStage
    class Failed(override val info: UpdateInfo, val message: String) : UpdateStage
}

enum class UpdateCheckResult { UpdateAvailable, UpToDate, Failed, Disabled }

/** Checks GitHub Releases and installs a newer build. Only Android has one; elsewhere it's null. */
interface AppUpdater {
    /** The update on offer and how far it has got; null when there's nothing to show. */
    val stage: StateFlow<UpdateStage?>

    /** Checks now, for the "Check for updates" button and the long press on the app icon. */
    fun checkNow(onResult: (UpdateCheckResult) -> Unit)

    /** Why the last check failed, in words (DNS, timeout, what GitHub answered); null after one that worked. */
    val checkError: String? get() = null

    /** Downloads the offered update and asks Android to install it. */
    fun update()

    /** Opens the setting that lets this app install updates. */
    fun openInstallSettings()

    /** Hides the offer until the next check. */
    fun dismiss()
}

object AppUpdates {
    var updater: AppUpdater? = null
}

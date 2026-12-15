package com.arkhins.akashic.platform

import android.app.Activity
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

/**
 * What decides whether the hourly check runs on a sleeping phone. Android's battery optimisation
 * puts an app on hold; on top of that many phone makers have switches of their own: an autostart
 * list (Xiaomi, Oppo, Vivo, Huawei and more) and, on Xiaomi, a battery saver whose "No
 * restrictions" is separate from Android's. Each has a page to open; only some can be read.
 */
internal class AndroidBackground(private val context: Context, private val activity: () -> Activity?) {
    private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val isXiaomi = Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")

    private fun details() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))

    /** Opens [page] over the app when it is on screen; a page that won't open gives way to the app's own settings page. */
    private fun start(page: Intent) {
        val from = activity()
        fun go(intent: Intent) = runCatching {
            if (from != null) from.startActivity(intent) else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!go(Intent(page))) go(details())
    }

    /** The phone maker's autostart page, if it has one: the first known one on this phone. */
    private val autostartPage: Intent? by lazy {
        AUTOSTART_SCREENS.firstNotNullOfOrNull { (pkg, cls) ->
            Intent().setComponent(ComponentName(pkg, cls)).takeIf { it.resolveActivity(context.packageManager) != null }
        }
    }

    /** Xiaomi's own battery saver page for this app ("No restrictions"); null on other phones. */
    private val saverPage: Intent? by lazy {
        if (!isXiaomi) null
        else Intent().setComponent(ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"))
            .putExtra("package_name", context.packageName)
            .putExtra("package_label", context.applicationInfo.loadLabel(context.packageManager))
            .takeIf { it.resolveActivity(context.packageManager) != null }
    }

    /** Whether MIUI lets the app start by itself (its hidden app-op 10008). Null when the phone can't say. */
    private fun autostartAllowed(): Boolean? {
        if (!isXiaomi) return null
        return runCatching {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val check = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            check.invoke(ops, 10008, Process.myUid(), context.packageName) as Int == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    fun switches(): List<BackgroundSwitch> = buildList {
        val exempt = power.isIgnoringBatteryOptimizations(context.packageName)
        add(BackgroundSwitch(
            BackgroundSwitch.BATTERY, "Run in the background", "Battery optimisation is off for Akashic",
            "The device may hold the hourly check back while it sleeps", exempt,
        ) {
            // Not allowed yet: Android's own "let it run in the background?" box. Allowed: the list where that can be taken back.
            start(
                if (exempt) Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                else Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
            )
        })
        // Xiaomi's saver holds an app back even with Android's optimisation off; it can't be read, only opened.
        saverPage?.let { page ->
            add(BackgroundSwitch(
                BackgroundSwitch.SAVER, "Battery saver", "", "Xiaomi's own, apart from Android's: set it to No restrictions", null,
            ) { start(page) })
        }
        autostartPage?.let { page ->
            val allowed = autostartAllowed()
            add(BackgroundSwitch(
                BackgroundSwitch.AUTOSTART, "Autostart", "Akashic starts again after recent apps are cleared",
                if (allowed == null) "Turn it on for Akashic, so the check goes on after recent apps are cleared"
                else "The hourly check stops once recent apps are cleared, until Akashic is opened", allowed,
            ) { start(page) })
        }
    }

    private companion object {
        // Known autostart managers, most common first.
        val AUTOSTART_SCREENS = listOf(
            "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
            "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            "com.oppo.safe" to "com.oppo.safe.permission.startup.StartupAppListActivity",
            "com.oplus.battery" to "com.oplus.startupapp.view.StartupAppListActivity",
            "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
            "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.huawei.systemmanager" to "com.huawei.systemmanager.optimize.process.ProtectActivity",
            "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            "com.oneplus.security" to "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity",
            "com.asus.mobilemanager" to "com.asus.mobilemanager.entry.FunctionActivity",
            "com.letv.android.letvsafe" to "com.letv.android.letvsafe.AutobootManageActivity",
            "com.meizu.safe" to "com.meizu.safe.permission.SmartBGActivity",
            "com.transsion.phonemaster" to "com.cyin.himgr.autostart.AutoStartActivity",
        )
    }
}

package com.arkhins.akashic.android.update

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.arkhins.akashic.update.AppInfo
import com.arkhins.akashic.update.AppUpdater
import com.arkhins.akashic.update.UpdateCheckResult
import com.arkhins.akashic.update.UpdateInfo
import com.arkhins.akashic.update.UpdateStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Updates the release and beta apps from GitHub Releases: checks quietly at start, offers a newer
 * build, downloads it (checking the SHA-256 when the release lists one) and hands it to Android's
 * installer. The alpha test build is debuggable and never updates itself.
 */
class AndroidUpdater(private val context: Context) : AppUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _stage = MutableStateFlow<UpdateStage?>(null)
    override val stage: StateFlow<UpdateStage?> = _stage.asStateFlow()

    var activity: Activity? = null
    private var release: GitHubReleases.Release? = null
    private var downloaded: File? = null

    private val enabled = context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0
    private val beta = context.packageName.endsWith(".beta")
    private val localVersion get() = AppInfo.version + if (beta) "-beta" else ""

    init {
        failures.value = null
        scope.launch {
            failures.collect { msg ->
                val r = release
                if (msg != null && r != null) { failures.value = null; _stage.value = UpdateStage.Failed(info(r), msg) }
            }
        }
    }

    /** The quiet check when the app starts. */
    fun check() { if (enabled) checkNow {} }

    override var checkError: String? = null
        private set

    override fun checkNow(onResult: (UpdateCheckResult) -> Unit) {
        if (!enabled) { onResult(UpdateCheckResult.Disabled); return }
        scope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { GitHubReleases.latest(beta) } }
            val found = r.getOrNull()
            if (r.isSuccess) checkError = null
            when {
                r.isFailure -> {
                    val e = r.exceptionOrNull()
                    checkError = when (e) {
                        is com.arkhins.akashic.sync.NetworkException -> "Couldn't reach GitHub. ${e.message}"
                        is IllegalStateException -> e.message
                        else -> "Reading the releases failed: ${e?.let { it::class.simpleName + (it.message?.let { m -> ": $m" } ?: "") }}."
                    }
                    onResult(UpdateCheckResult.Failed)
                }
                found != null && isNewer(found) -> {
                    release = found
                    downloaded = null
                    _stage.value = UpdateStage.Available(info(found))
                    onResult(UpdateCheckResult.UpdateAvailable)
                }
                else -> onResult(UpdateCheckResult.UpToDate)
            }
        }
    }

    /**
     * For the hourly check: the version of a newer release, or null when there is none, this build
     * doesn't update itself, or GitHub can't be reached.
     */
    suspend fun newerVersion(): String? {
        if (!enabled) return null
        val found = runCatching { withContext(Dispatchers.IO) { GitHubReleases.latest(beta) } }.getOrNull() ?: return null
        return if (isNewer(found)) found.version.substringBefore('-') else null
    }

    private suspend fun isNewer(r: GitHubReleases.Release): Boolean {
        if (GitHubReleases.isNewerVersion(r.version, localVersion)) return true
        // Same version re-released with a higher build number.
        if (r.version.substringBefore('-') != AppInfo.version) return false
        val code = r.versionCodeUrl?.let { withContext(Dispatchers.IO) { GitHubReleases.getText(it) } }?.trim()?.toLongOrNull() ?: return false
        val mine = if (Build.VERSION.SDK_INT >= 28) context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
        else @Suppress("DEPRECATION") context.packageManager.getPackageInfo(context.packageName, 0).versionCode.toLong()
        return code > mine
    }

    private fun info(r: GitHubReleases.Release) = UpdateInfo(r.version.substringBefore('-'), r.notes, r.htmlUrl, r.apkUrl != null)

    override fun update() {
        val r = release ?: return
        val url = r.apkUrl ?: return
        downloaded?.takeIf { it.exists() }?.let { install(r, it); return }
        _stage.value = UpdateStage.Downloading(info(r), 0f)
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val sha = r.sumsUrl?.let(GitHubReleases::getText)?.let { GitHubReleases.sumFor(it, r.apkName.orEmpty()) }
                    download(url, sha) { f -> _stage.value = UpdateStage.Downloading(info(r), f) }
                }
            }
            result.onSuccess { downloaded = it; install(r, it) }
                .onFailure { _stage.value = UpdateStage.Failed(info(r), it.message ?: "The download stopped. Try again.") }
        }
    }

    private fun download(url: String, sha256: String?, progress: (Float) -> Unit): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "update.apk")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 20_000
        c.readTimeout = 60_000
        c.setRequestProperty("User-Agent", "Akashic-Android")
        try {
            if (c.responseCode !in 200..299) error("The download failed (${c.responseCode}). Try again.")
            val total = c.contentLengthLong
            val digest = MessageDigest.getInstance("SHA-256")
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != shown) { shown = pct; progress(pct / 100f) }
                        } else progress(-1f)
                    }
                }
            }
            val got = digest.digest().joinToString("") { "%02x".format(it) }
            if (sha256 != null && got != sha256) { file.delete(); error("The download was damaged. Try again.") }
        } finally { c.disconnect() }
        return file
    }

    private fun install(r: GitHubReleases.Release, file: File) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _stage.value = UpdateStage.NeedsPermission(info(r))
            return
        }
        _stage.value = UpdateStage.Installing(info(r))
        val ok = runCatching { installWithSession(file) }.isSuccess
        if (!ok) {
            val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
            val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { (activity ?: context).startActivity(view) }
                .onFailure { _stage.value = UpdateStage.Failed(info(r), "Android couldn't open the installer. Try again.") }
        }
    }

    private fun installWithSession(file: File) {
        val installer = context.packageManager.packageInstaller
        installer.mySessions.forEach { runCatching { installer.abandonSession(it.sessionId) } }
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        if (Build.VERSION.SDK_INT >= 31) params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        if (Build.VERSION.SDK_INT >= 34) params.setRequestUpdateOwnership(true)
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            file.inputStream().use { input ->
                session.openWrite("akashic.apk", 0, file.length()).use { out -> input.copyTo(out); session.fsync(out) }
            }
            val intent = Intent(context, UpdateInstallReceiver::class.java).setAction(ACTION)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(context, id, intent, flags).intentSender)
        }
    }

    override fun openInstallSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { (activity ?: context).startActivity(intent) }
    }

    /** Back from the settings page: carry on with the install once it's allowed. */
    fun onResume() {
        val s = _stage.value
        val r = release
        val file = downloaded
        if (s is UpdateStage.NeedsPermission && r != null && file != null && context.packageManager.canRequestPackageInstalls()) install(r, file)
    }

    override fun dismiss() { if (_stage.value !is UpdateStage.Downloading) _stage.value = null }

    companion object {
        const val ACTION = "com.arkhins.akashic.UPDATE_INSTALL_STATUS"
        /** What went wrong in the last install, from [UpdateInstallReceiver]. */
        val failures = MutableStateFlow<String?>(null)
    }
}

/** Hears back from Android's installer: asks the person to confirm, or reports why it failed. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)
                confirm?.let { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            PackageInstaller.STATUS_FAILURE_ABORTED -> AndroidUpdater.failures.value = "The install was cancelled. Tap Try again to install it."
            PackageInstaller.STATUS_FAILURE_BLOCKED -> AndroidUpdater.failures.value = "Android blocked the install."
            PackageInstaller.STATUS_FAILURE_STORAGE -> AndroidUpdater.failures.value = "There isn't enough space to install the update."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> AndroidUpdater.failures.value = "This update doesn't work on this device."
            PackageInstaller.STATUS_FAILURE_CONFLICT -> AndroidUpdater.failures.value =
                "The update is signed with a different key than this app, so Android won't install it over it."
            else -> AndroidUpdater.failures.value = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "The install failed. Try again."
        }
    }
}

package com.arkhins.akashic

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.arkhins.akashic.platform.Biometrics
import com.arkhins.akashic.platform.FileStore
import com.arkhins.akashic.platform.Platform
import com.arkhins.akashic.platform.QrResult
import com.arkhins.akashic.platform.SecureClipboard
import com.arkhins.akashic.ui.AppState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** Work started with AppState.run keeps going without its page. Fake "ZZ" data only. */
class JobsTest {
    private class MemoryStore : FileStore {
        val map = mutableMapOf<String, String>()
        override fun read(name: String) = map[name]
        override fun write(name: String, text: String) { map[name] = text }
        override fun delete(name: String) { map.remove(name) }
    }

    private class FakeDevice(override val files: FileStore) : Platform {
        override val inFront get() = true
        override val notify: (Int, String, String, String) -> Unit = { _, _, _, _ -> }
        override val name = "phone"
        override val debugBuild = false
        override val clipboard = object : SecureClipboard { override fun copySecret(text: String, clearAfterMillis: Long) {} }
        override val biometrics: Biometrics? = null
        override val qrScanner: (@Composable (onResult: (String) -> Unit, onClose: () -> Unit) -> Unit)? = null
        override val scanScreen: (suspend () -> String?)? = null
        override fun pickQrImage(onResult: (QrResult) -> Unit) {}
        override fun pickTextFile(onResult: (String?) -> Unit) {}
        override fun saveTextFile(suggestedName: String, text: String, onResult: (Boolean) -> Unit) {}
        override fun pickFile(onResult: (com.arkhins.akashic.platform.PickedFile?) -> Unit) {}
        override fun saveFile(suggestedName: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {}
        override val dynamicColors: (@Composable (dark: Boolean) -> ColorScheme)? = null
    }

    private fun state() = AppState(FakeDevice(MemoryStore())).also { it.jobDispatcher = Dispatchers.Default }

    @Test fun aJobOutlivesThePageThatStartedIt() = runBlocking {
        val s = state()
        // The "page": a scope that is cancelled right after the start, like a popped screen.
        val page = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob())
        val gate = CompletableDeferred<Unit>()
        var finished = false
        page.launch2 { s.run("ZZ-push") { gate.await(); finished = true } }
        withTimeout(5_000) { while (!s.isRunning("ZZ-push")) kotlinx.coroutines.delay(5) }
        page.coroutineContext[kotlinx.coroutines.Job]!!.cancel()
        assertTrue(s.isRunning("ZZ-push"))
        gate.complete(Unit)
        val job = s.run("ZZ-push") { }   // still running or just done; either way no second body is needed
        joinAll(job)
        withTimeout(5_000) { while (s.isRunning("ZZ-push")) kotlinx.coroutines.delay(5) }
        assertTrue(finished)
        assertFalse(s.isRunning("ZZ-push"))
    }

    @Test fun aSecondStartWithTheSameKeyDoesNotRunTwice() = runBlocking {
        val s = state()
        val gate = CompletableDeferred<Unit>()
        var runs = 0
        val a = s.run("ZZ-sync") { runs++; gate.await() }
        val b = s.run("ZZ-sync") { runs++ }
        assertSame(a, b)
        assertTrue(s.isRunning("ZZ-sync"))
        assertTrue(s.isRunningAny("ZZ-"))
        gate.complete(Unit)
        a.join()
        withTimeout(5_000) { while (s.isRunning("ZZ-sync")) kotlinx.coroutines.delay(5) }
        assertEquals(1, runs)
        s.run("ZZ-sync") { runs++ }.join()
        assertEquals(2, runs)   // free again once the first has finished
    }

    @Test fun aFailureIsReportedAndFreesTheKey() = runBlocking {
        val s = state()
        val job = s.run("ZZ-fail", failed = "ZZ push failed") { error("ZZ boom") }
        job.join()
        withTimeout(5_000) { while (s.isRunning("ZZ-fail")) kotlinx.coroutines.delay(5) }
        // The message goes to the snackbar host: the text is queued there while no screen shows it.
        withTimeout(5_000) { while (s.snackbar.currentSnackbarData == null) kotlinx.coroutines.delay(5) }
        assertEquals("ZZ push failed: ZZ boom", s.snackbar.currentSnackbarData!!.visuals.message)
        assertFalse(s.isRunning("ZZ-fail"))
    }

    @Test fun lockingCancelsRunningJobs() = runBlocking {
        val s = state()
        s.vault.create("zz test password".toCharArray())
        s.setupInProgress = false
        val gate = CompletableDeferred<Unit>()
        var wrote = false
        val job = s.run("ZZ-import") { gate.await(); wrote = true }
        s.lock()
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(wrote)
        assertFalse(s.isRunning("ZZ-import"))
    }

    private fun kotlinx.coroutines.CoroutineScope.launch2(block: () -> Unit) { this.launch(Dispatchers.Default) { block() } }
}

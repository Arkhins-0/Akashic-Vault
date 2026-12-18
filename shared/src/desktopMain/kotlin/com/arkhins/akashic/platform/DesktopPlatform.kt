package com.arkhins.akashic.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.image.BufferedImage
import java.io.File
import java.util.Timer
import javax.imageio.ImageIO
import kotlin.concurrent.schedule

class DesktopPlatform(
    /** The app window, so file dialogs open over it. */
    private val window: () -> Frame?,
    /** Hides the app window for a moment while the screen is read. */
    private val hideWindowWhile: suspend (suspend () -> String?) -> String?,
) : Platform {

    override val name = "PC"

    /** Run with -Dakashic.debug=true for the same no-lock testing mode as Android debug builds. */
    override val debugBuild = System.getProperty("akashic.debug") == "true"

    override val files: FileStore = JvmFileStore(dataDir())

    override val http: com.arkhins.akashic.sync.Http = com.arkhins.akashic.sync.DesktopHttp

    override val firebaseApp: com.arkhins.akashic.sync.FirebaseApp? = com.arkhins.akashic.sync.FirebaseApp.desktop()

    /** Runs `gh auth token` and reads what it prints. Nothing else of gh's is touched. */
    override val ghCli: (suspend () -> com.arkhins.akashic.sync.CliToken)? = {
        withContext(Dispatchers.IO) {
            try {
                val p = ProcessBuilder("gh", "auth", "token").redirectError(ProcessBuilder.Redirect.DISCARD).start()
                p.outputStream.close()
                if (!p.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)) {
                    p.destroyForcibly()
                    com.arkhins.akashic.sync.CliToken.SignedOut
                } else {
                    com.arkhins.akashic.sync.GitHubCli.read(p.exitValue(), p.inputStream.bufferedReader().readText())
                }
            } catch (e: java.io.IOException) {
                com.arkhins.akashic.sync.GitHubCli.read(null, "")
            }
        }
    }

    /**
     * Reads the token the Vercel CLI keeps in its auth.json, from where the CLI puts it on each
     * system. Nothing else in that folder is read.
     */
    override val vercelCli: (suspend () -> com.arkhins.akashic.sync.CliToken)? = {
        withContext(Dispatchers.IO) {
            val home = System.getProperty("user.home")
            val os = System.getProperty("os.name").lowercase()
            val dirs = buildList {
                if ("win" in os) System.getenv("APPDATA")?.let { add("$it/xdg.data/com.vercel.cli"); add("$it/com.vercel.cli/Data") }
                else if ("mac" in os) add("$home/Library/Application Support/com.vercel.cli")
                else add((System.getenv("XDG_DATA_HOME") ?: "$home/.local/share") + "/com.vercel.cli")
            }
            val file = dirs.map { java.io.File(it, "auth.json") }.firstOrNull { it.isFile }
            if (file == null) com.arkhins.akashic.sync.CliToken.NoCli
            else com.arkhins.akashic.sync.VercelAccount.cliToken(runCatching { file.readText() }.getOrDefault(""))
                ?.let { com.arkhins.akashic.sync.CliToken.Found(it) } ?: com.arkhins.akashic.sync.CliToken.SignedOut
        }
    }

    override val clipboard: SecureClipboard = object : SecureClipboard {
        private val timer = Timer("clipboard-clear", true)
        override fun copySecret(text: String, clearAfterMillis: Long) {
            val cb = Toolkit.getDefaultToolkit().systemClipboard
            cb.setContents(StringSelection(text), null)
            if (clearAfterMillis <= 0) return
            timer.schedule(clearAfterMillis) {
                runCatching {
                    // Only clear it if it still holds what we put there.
                    if (cb.getData(DataFlavor.stringFlavor) == text) cb.setContents(StringSelection(""), null)
                }
            }
        }
    }

    // Windows Hello unlock could come later; the desktop app uses the master password for now.
    override val biometrics: Biometrics? = null

    override val qrScanner: (@Composable (onResult: (String) -> Unit, onClose: () -> Unit) -> Unit)? = null

    override val scanScreen: (suspend () -> String?) = {
        hideWindowWhile {
            withContext(Dispatchers.IO) {
                val screens = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
                val bounds = screens.map { it.defaultConfiguration.bounds }.reduce { a, b -> a.union(b) }
                decodeQr(Robot().createScreenCapture(Rectangle(bounds)))
            }
        }
    }

    override fun qrGrid(text: String): List<BooleanArray>? = qrGridOf(text)

    override fun pickQrImage(onResult: (QrResult) -> Unit) {
        val file = chooseFile("Choose a QR image", "*.png;*.jpg;*.jpeg;*.bmp;*.gif") ?: return onResult(QrResult.Cancelled)
        val image = runCatching { ImageIO.read(file) }.getOrNull() ?: return onResult(QrResult.NotFound)
        onResult(decodeQr(image)?.let { QrResult.Found(it) } ?: QrResult.NotFound)
    }

    override fun pickTextFile(onResult: (String?) -> Unit) {
        val file = chooseFile("Choose a file", "*.json;*.txt;*.2fas;*.csv;*.plist;*.env")
        onResult(file?.let { runCatching { it.readText() }.getOrNull() })
    }

    override fun saveTextFile(suggestedName: String, text: String, onResult: (Boolean) -> Unit) {
        val dialog = FileDialog(window(), "Save as", FileDialog.SAVE)
        dialog.file = suggestedName
        dialog.isVisible = true
        val name = dialog.file ?: return onResult(false)
        onResult(runCatching { File(dialog.directory, name).writeText(text) }.isSuccess)
    }

    override fun pickFile(onResult: (PickedFile?) -> Unit) {
        val file = chooseFile("Choose a file", "*.jks;*.keystore;*.p12;*.pfx;*.p8;*.mobileprovision;*.provisionprofile;*.akashic")
        onResult(file?.let { f -> runCatching { PickedFile(f.name, f.readBytes()) }.getOrNull() })
    }

    override fun pickPicture(onResult: (PickedFile?) -> Unit) {
        val file = chooseFile("Choose a picture", "*.png;*.jpg;*.jpeg;*.webp;*.gif;*.bmp;*.svg")
        onResult(file?.let { f -> runCatching { PickedFile(f.name, f.readBytes()) }.getOrNull() })
    }

    override fun pickConfigFile(onResult: (PickedFile?) -> Unit) {
        val file = chooseFile("Choose a file", "*.env;.env*;*.properties;*.xcconfig;*.json;*.txt")
        onResult(file?.let { f -> runCatching { PickedFile(f.name, f.readBytes()) }.getOrNull() })
    }

    override fun pickBigFile(onResult: (BigFileIn?) -> Unit) {
        val file = chooseFile("Choose a zip of the source code", "*.zip")
        onResult(file?.let { f ->
            runCatching {
                val input = f.inputStream().buffered(1 shl 20)
                object : BigFileIn {
                    override val name = f.name
                    override val size = f.length()
                    override fun read(buf: ByteArray) = fillFrom(buf) { b, off, len -> input.read(b, off, len) }
                    override fun close() = input.close()
                }
            }.getOrNull()
        })
    }

    override fun saveBigFile(suggestedName: String, onResult: (BigFileOut?) -> Unit) {
        val dialog = FileDialog(window(), "Save as", FileDialog.SAVE)
        dialog.file = suggestedName
        dialog.isVisible = true
        val name = dialog.file ?: return onResult(null)
        val file = File(dialog.directory, name)
        onResult(runCatching {
            val out = file.outputStream().buffered(1 shl 20)
            object : BigFileOut {
                override fun write(bytes: ByteArray) = out.write(bytes)
                override fun close() = out.close()
                override fun discard() {
                    runCatching { out.close() }
                    file.delete()
                }
            }
        }.getOrNull())
    }

    override fun saveFile(suggestedName: String, bytes: ByteArray, onResult: (Boolean) -> Unit) {
        val dialog = FileDialog(window(), "Save as", FileDialog.SAVE)
        dialog.file = suggestedName
        dialog.isVisible = true
        val name = dialog.file ?: return onResult(false)
        onResult(runCatching { File(dialog.directory, name).writeBytes(bytes) }.isSuccess)
    }

    override val dynamicColors: (@Composable (dark: Boolean) -> ColorScheme)? = null

    /**
     * Hands the PDF to Windows to print with the computer's PDF app, or opens it there to print when
     * Windows can't print it straight away. The copy is deleted when the app closes.
     */
    override val printPdf: (String, ByteArray) -> Unit = { name, bytes ->
        runCatching {
            val dir = java.nio.file.Files.createTempDirectory("akashic-print").toFile().apply { deleteOnExit() }
            val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "copy.pdf" }
            val file = File(dir, safe).apply { writeBytes(bytes); deleteOnExit() }
            val desktop = java.awt.Desktop.getDesktop()
            val printed = desktop.isSupported(java.awt.Desktop.Action.PRINT) && runCatching { desktop.print(file) }.isSuccess
            if (!printed) desktop.open(file)
        }
    }

    /** Opens the file in the app Windows uses for its kind. The copy is deleted when the app closes. */
    override val openFile: (String, ByteArray, String) -> Unit = { name, bytes, _ ->
        runCatching {
            val dir = java.nio.file.Files.createTempDirectory("akashic-open").toFile().apply { deleteOnExit() }
            val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifEmpty { "file" }
            val file = File(dir, safe).apply { writeBytes(bytes); deleteOnExit() }
            java.awt.Desktop.getDesktop().open(file)
        }
    }

    private fun chooseFile(title: String, filter: String): File? {
        val dialog = FileDialog(window(), title, FileDialog.LOAD)
        dialog.file = filter
        dialog.isVisible = true
        val name = dialog.file ?: return null
        return File(dialog.directory, name)
    }

    companion object {
        fun dataDir(): File {
            // -Dakashic.data=<folder> keeps a test run away from the real vault.
            System.getProperty("akashic.data")?.takeIf { it.isNotBlank() }?.let { return File(it) }
            val base = System.getenv("APPDATA")?.let(::File) ?: File(System.getProperty("user.home"), ".config")
            return File(base, "Akashic Vault")
        }

        fun decodeQr(image: BufferedImage): String? {
            val pixels = image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
            val bitmap = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(image.width, image.height, pixels)))
            val hints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(com.google.zxing.BarcodeFormat.QR_CODE))
            return try {
                MultiFormatReader().decode(bitmap, hints).text
            } catch (e: NotFoundException) {
                null
            }
        }
    }
}

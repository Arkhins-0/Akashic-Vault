package com.arkhins.akashic.platform

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Files in one folder. A write goes to a temp file first, then replaces the old file. */
class JvmFileStore(private val dir: File) : FileStore {
    init { dir.mkdirs() }

    override fun read(name: String): String? = File(dir, name).takeIf { it.exists() }?.readText()

    override fun write(name: String, text: String) {
        val target = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        tmp.writeText(text)
        try {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (e: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    override fun delete(name: String) {
        File(dir, name).delete()
    }
}

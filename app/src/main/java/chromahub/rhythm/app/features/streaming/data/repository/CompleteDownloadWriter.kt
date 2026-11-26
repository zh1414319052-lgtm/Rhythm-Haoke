/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.features.streaming.data.repository

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Publish a complete transfer with a same-filesystem atomic rename. Never expose a partial track. */
internal object CompleteDownloadWriter {
    private const val PREFIX = ".rhythm-download-"
    private val activeParts = mutableSetOf<File>()

    fun write(target: File, input: InputStream, expectedBytes: Long = -1L, checkActive: () -> Unit = {}) {
        val part = synchronized(activeParts) {
            File.createTempFile(PREFIX, ".part", target.parentFile).also { activeParts.add(it) }
        }
        try {
            var total = 0L
            FileOutputStream(part).use { output ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    checkActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read == 0) continue
                    output.write(buffer, 0, read)
                    total += read
                }
                if (total == 0L || (expectedBytes >= 0L && expectedBytes != total))
                    throw IOException("Incomplete download: expected $expectedBytes bytes, received $total")
                output.fd.sync()
            }
            checkActive()
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            synchronized(activeParts) {
                part.delete()
                activeParts.remove(part)
            }
        }
    }

    /** Only our own abandoned temporary files; in-process transfers remain protected. */
    fun cleanAbandonedParts(directory: File) = synchronized(activeParts) {
        directory.listFiles()?.filter {
            it.name.startsWith(PREFIX) && it.name.endsWith(".part") &&
                it.isFile && !Files.isSymbolicLink(it.toPath()) && it !in activeParts
        }?.forEach { it.delete() }
    }
}

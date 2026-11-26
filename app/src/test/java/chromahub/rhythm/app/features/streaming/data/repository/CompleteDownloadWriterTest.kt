package chromahub.rhythm.app.features.streaming.data.repository

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CompleteDownloadWriterTest {
    @get:Rule val folder = TemporaryFolder()
    private fun file() = File(folder.root, "SUBSONIC__qa.flac")
    private fun assertNoParts() = assertFalse(folder.root.listFiles().orEmpty().any { it.name.endsWith(".part") })

    @Test fun validTransferAppearsOnlyAfterTheFinalRead() {
        val target = file()
        val bytes = byteArrayOf(1,2,3,4)
        val input = object : ByteArrayInputStream(bytes) {
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                assertFalse(DownloadFiles.resolve(folder.root, "SUBSONIC::qa").exists())
                CompleteDownloadWriter.cleanAbandonedParts(folder.root)
                return super.read(buffer, offset, length)
            }
        }
        CompleteDownloadWriter.write(target,input,4)
        assertArrayEquals(bytes,target.readBytes())
        assertEquals(target,DownloadFiles.resolve(folder.root,"SUBSONIC::qa"))
        assertNoParts()
    }
    @Test fun shortTransferPreservesPreviouslyCompletedFile() {
        val target=file().apply { writeText("previous") }
        assertThrows(IOException::class.java) { CompleteDownloadWriter.write(target,ByteArrayInputStream(byteArrayOf(1)),10) }
        assertEquals("previous",target.readText())
        assertNoParts()
    }
    @Test fun emptyAndOversizedTransfersAreNotPublished() {
        for ((bytes, expected) in listOf(byteArrayOf() to 0L, byteArrayOf(1,2) to 1L)) {
            assertThrows(IOException::class.java) { CompleteDownloadWriter.write(file(),ByteArrayInputStream(bytes),expected) }
            assertFalse(file().exists())
            assertNoParts()
        }
    }
    @Test fun chunkedTransferAndRetryAreSupported() {
        CompleteDownloadWriter.write(file(),ByteArrayInputStream(byteArrayOf(1,2)), -1)
        assertArrayEquals(byteArrayOf(1,2),file().readBytes())
        CompleteDownloadWriter.write(file(),ByteArrayInputStream(byteArrayOf(3,4,5)),3)
        assertArrayEquals(byteArrayOf(3,4,5),file().readBytes())
    }
    @Test fun readFailureDoesNotLeavePlayableAudio() {
        val input=object : InputStream() { override fun read():Int=throw IOException("synthetic disconnect") }
        assertThrows(IOException::class.java) { CompleteDownloadWriter.write(file(),input,3) }
        assertFalse(file().exists())
        assertNoParts()
    }
    @Test fun cancellationDoesNotPublishPartialAudio() {
        var checks=0
        assertThrows(CancellationException::class.java) {
            CompleteDownloadWriter.write(file(),ByteArrayInputStream(byteArrayOf(1,2)),2) {
                if (++checks>1) throw CancellationException("synthetic cancel")
            }
        }
        assertFalse(file().exists())
        assertNoParts()
    }
    @Test fun indexReplacementKeepsOldJsonUntilNewJsonIsComplete() {
        val index=File(folder.root,"downloaded_songs.json").apply {writeText("[old]")}
        val input=object : ByteArrayInputStream("[new]".toByteArray()) {
            override fun read(buffer:ByteArray,offset:Int,length:Int):Int {
                assertEquals("[old]",index.readText())
                return super.read(buffer,offset,length)
            }
        }
        CompleteDownloadWriter.write(index,input,5)
        assertEquals("[new]",index.readText())
    }
    @Test fun cleanupDoesNotTouchUserAudioOrForeignTemporaryFiles() {
        file().writeText("audio")
        val foreign=File(folder.root,"other.part").apply {writeText("foreign")}
        File(folder.root,".rhythm-download-abandoned.part").writeText("partial")
        CompleteDownloadWriter.cleanAbandonedParts(folder.root)
        assertTrue(file().exists())
        assertTrue(foreign.exists())
        assertFalse(File(folder.root,".rhythm-download-abandoned.part").exists())
    }
}

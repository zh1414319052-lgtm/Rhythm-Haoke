package chromahub.rhythm.app

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import chromahub.rhythm.app.core.domain.model.SourceType
import chromahub.rhythm.app.features.streaming.data.repository.StreamingMusicRepositoryImpl
import chromahub.rhythm.app.features.streaming.domain.model.StreamingServiceId
import chromahub.rhythm.app.features.streaming.domain.model.StreamingSong
import com.google.gson.Gson
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Synthetic repository + real loopback HTTP. No UI success is inferred from these tests. */
@RunWith(AndroidJUnit4::class)
class DownloadRecoveryTest {
    private fun fixture(): Context {
        val target=InstrumentationRegistry.getInstrumentation().targetContext
        val name="qa_download_${UUID.randomUUID()}"
        val directory=File(target.cacheDir,name).apply {mkdirs()}
        val isolated=object:ContextWrapper(target) {
            override fun getFilesDir()=directory
            override fun getCacheDir()=directory
            override fun getApplicationContext():Context=this
            override fun getSharedPreferences(key:String,mode:Int):SharedPreferences=
                target.getSharedPreferences("${name}_$key",mode)
        }
        isolated.getSharedPreferences("streaming_subsonic_credentials",Context.MODE_PRIVATE).edit()
            .putString("server_url","http://127.0.0.1:19894")
            .putString("username","synthetic-qa").putString("password","synthetic-qa").commit()
        return isolated
    }
    private fun song(id:String)=StreamingSong(
        id="${StreamingServiceId.SUBSONIC}::$id",title="QA $id",artist="Synthetic",album="QA Downloads",
        duration=18000,artworkUri=null,sourceType=SourceType.SUBSONIC,streamingUrl=null,previewUrl=null
    )
    private fun directory(context:Context)=File(context.filesDir,"streaming_downloads").apply {mkdirs()}

    @Test fun allFormatsRecoverFromAnExistingIndexAndPartialFilesStayHidden()=runBlocking {
        val context=fixture()
        val tracks=listOf(song("seed-flac"),song("seed-mp3"),song("partial"))
        val dir=directory(context)
        for ((i,ext) in listOf(".flac",".mp3").withIndex())
            File(dir,tracks[i].id.replace(":","_")+ext).writeBytes(byteArrayOf(1,2,3))
        File(dir,tracks[2].id.replace(":","_")+".flac.part").writeBytes(byteArrayOf(1,2))
        File(dir,"downloaded_songs.json").writeText(Gson().toJson(tracks))
        val repository=StreamingMusicRepositoryImpl(context)
        assertEquals(tracks.take(2).map{it.id},repository.getDownloadedSongs().first().map{it.id})
        assertTrue(repository.getStreamingUrl(tracks[0].id)!!.endsWith(".flac"))
        assertFalse(repository.isDownloaded(tracks[2].id))
        assertTrue(repository.removeDownload(tracks[1].id))
        val restarted=StreamingMusicRepositoryImpl(context)
        assertEquals(listOf(tracks[0].id),restarted.getDownloadedSongs().first().map{it.id})
    }

    @Test fun interruptedHttpDownloadCanBeRetriedAndRecovered()=runBlocking {
        val context=fixture()
        val repository=StreamingMusicRepositoryImpl(context)
        val track=song("retry-${UUID.randomUUID()}")
        assertFalse(repository.downloadSong(track))
        assertFalse(repository.isDownloaded(track.id))
        assertTrue(repository.getDownloadedSongs().first().isEmpty())
        assertTrue(repository.downloadSong(track))
        assertTrue(repository.isDownloaded(track.id))
        assertEquals(track.id,StreamingMusicRepositoryImpl(context).getDownloadedSongs().first().single().id)
        assertTrue(directory(context).listFiles().orEmpty().none{it.name.endsWith(".part")})
    }

    @Test fun concurrentDownloadsKeepEveryIndexEntryAndDuplicateRequestsRemainSafe()=runBlocking {
        val context=fixture()
        val repository=StreamingMusicRepositoryImpl(context)
        val tracks=(1..8).map{song("parallel-$it-${UUID.randomUUID()}")}
        val results=coroutineScope{(tracks+tracks.first()).map{async{repository.downloadSong(it)}}.awaitAll()}
        assertTrue(results.all{it})
        val restored=StreamingMusicRepositoryImpl(context).getDownloadedSongs().first()
        assertEquals(tracks.map{it.id}.toSet(),restored.map{it.id}.toSet())
        assertEquals(8,restored.size)
    }

    @Test fun indexWriteFailureDoesNotReportACompletedDownload()=runBlocking {
        val context=fixture()
        File(directory(context),"downloaded_songs.json").mkdir()
        val repository=StreamingMusicRepositoryImpl(context)
        val track=song("index-failure-${UUID.randomUUID()}")
        assertFalse(repository.downloadSong(track))
        assertFalse(repository.isDownloaded(track.id))
        assertTrue(repository.getDownloadedSongs().first().isEmpty())
    }

    @Test fun retryRegistersCompleteUnindexedAudioWithoutNetworkOrChangingBytes()=runBlocking {
        val context=fixture()
        context.getSharedPreferences("streaming_subsonic_credentials",Context.MODE_PRIVATE)
            .edit().clear().commit()
        val track=song("broken-orphan-${UUID.randomUUID()}")
        val audio=File(directory(context),track.id.replace(":","_")+".flac")
        val bytes=byteArrayOf(102,76,97,67,1,2,3)
        audio.writeBytes(bytes)
        val repository=StreamingMusicRepositoryImpl(context)
        assertTrue(repository.getDownloadedSongs().first().isEmpty())
        assertTrue(repository.downloadSong(track))
        assertArrayEquals(bytes,audio.readBytes())
        assertEquals(track.id,repository.getDownloadedSongs().first().single().id)
        val restored=StreamingMusicRepositoryImpl(context).getDownloadedSongs().first().single()
        assertEquals(track.id,restored.id)
        assertTrue(restored.streamingUrl!!.endsWith(".flac"))
    }

    @Test fun failedOrphanRegistrationKeepsExistingCompleteAudioForRetry()=runBlocking {
        val context=fixture()
        val track=song("broken-orphan-failure-${UUID.randomUUID()}")
        val audio=File(directory(context),track.id.replace(":","_")+".flac")
        val bytes=byteArrayOf(102,76,97,67,4,5,6)
        audio.writeBytes(bytes)
        File(directory(context),"downloaded_songs.json").mkdir()
        val repository=StreamingMusicRepositoryImpl(context)
        assertFalse(repository.downloadSong(track))
        assertArrayEquals(bytes,audio.readBytes())
        assertTrue(repository.getDownloadedSongs().first().isEmpty())
        assertTrue(repository.isDownloaded(track.id))
    }
}

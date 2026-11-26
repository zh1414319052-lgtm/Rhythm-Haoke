/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import com.kyant.taglib.Picture
import com.kyant.taglib.TagLib

/** Only synthetic files created by this test package are eligible for cleanup. */
internal object FormalMediaFixture {
    private const val folder="Music/HaokeRhythmFormal20261126/"
    private fun prefs(context: Context)=context.getSharedPreferences("haoke_formal_test_ownership",Context.MODE_PRIVATE)
    fun seed(context: Context) {
        check(Build.VERSION.SDK_INT>=29)
        check(prefs(context).getStringSet("uris",emptySet()).orEmpty().isEmpty())
        context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.Audio.Media.RELATIVE_PATH}=?",arrayOf(folder),null)!!.use { check(it.count==0) }
        val assets=InstrumentationRegistry.getInstrumentation().context.assets
        val owned=mutableSetOf<String>()
        for((asset,title,art) in listOf(Triple("light.mp3","雨后散步","moon-forest"),Triple("calm.flac","晚风","sunset"))) {
            val type=if(asset.endsWith("mp3")) "audio/mpeg" else "audio/flac"
            val values=ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME,title+"."+asset.substringAfterLast('.'))
                put(MediaStore.Audio.Media.TITLE,title); put(MediaStore.Audio.Media.ARTIST,"浩科演示")
                put(MediaStore.Audio.Media.ALBUM,"城市微光"); put(MediaStore.Audio.Media.MIME_TYPE,type)
                put(MediaStore.Audio.Media.RELATIVE_PATH,folder); put(MediaStore.Audio.Media.IS_PENDING,1)
            }
            val uri=context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,values)!!
            owned+=uri.toString(); check(prefs(context).edit().putStringSet("uris",owned.toSet()).commit())
            context.contentResolver.openOutputStream(uri,"w")!!.use { out -> assets.open("haoke/$asset").use { it.copyTo(out) } }
            context.contentResolver.openFileDescriptor(uri,"rw")!!.use { fd ->
                check(TagLib.savePropertyMap(fd.detachFd(),hashMapOf("TITLE" to arrayOf(title),"ARTIST" to arrayOf("浩科演示"),"ALBUM" to arrayOf("城市微光"))))
            }
            context.contentResolver.openFileDescriptor(uri,"rw")!!.use { fd ->
                check(TagLib.savePictures(fd.detachFd(),arrayOf(Picture(data=assets.open("studio/$art.jpg").use { it.readBytes() },description="Front Cover",pictureType="Front Cover",mimeType="image/jpeg"))))
            }
            check(context.contentResolver.update(uri,ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING,0) },null,null)==1)
        }
        check(context.getSharedPreferences("rhythm_language_policy",Context.MODE_PRIVATE).edit().putString("selection","zh-CN").commit())
        check(context.getSharedPreferences("rhythm_preferences",Context.MODE_PRIVATE).edit().putBoolean("use_system_theme",false).putBoolean("dark_mode",true).commit())
    }
    fun cleanup(context: Context) {
        check(Build.VERSION.SDK_INT>=29)
        for(value in prefs(context).getStringSet("uris",emptySet()).orEmpty()) {
            val uri=Uri.parse(value)
            check(uri.scheme=="content" && uri.authority=="media" && uri.lastPathSegment!!.all(Char::isDigit))
            context.contentResolver.query(uri,arrayOf(MediaStore.Audio.Media.RELATIVE_PATH,MediaStore.Audio.Media.OWNER_PACKAGE_NAME),null,null,null)!!.use {
                if(it.moveToFirst()) { check(it.getString(0)==folder && it.getString(1)==context.packageName); check(context.contentResolver.delete(uri,null,null)==1) }
            }
            context.contentResolver.query(uri,arrayOf(MediaStore.Audio.Media._ID),null,null,null)!!.use { check(it.count==0) }
        }
        check(prefs(context).edit().remove("uris").commit())
    }
}

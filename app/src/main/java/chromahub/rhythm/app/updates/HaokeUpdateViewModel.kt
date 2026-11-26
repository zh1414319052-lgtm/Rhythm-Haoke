/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.updates

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.mutableStateOf
import chromahub.rhythm.app.BuildConfig
import com.google.gson.Gson
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.*
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class HaokeUpdateViewModel(app: Application): AndroidViewModel(app) {
    private val busy=mutableStateOf(emptySet<Any>())
    val busyCount get()=busy.value.size
    fun busy(token: Any,visible: Boolean) { busy.value=if(visible) busy.value+token else busy.value-token }
    private val device=UpdateDevice(app.packageName,HaokeIdentity.softwareId,HaokeIdentity.channel,
        HaokeIdentity.certificate,BuildConfig.VERSION_CODE.toLong(),Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS.toSet())
    private var automaticAllowed = false
    private var autoGuard: () -> Boolean = { false }
    private val manualScreens = mutableMapOf<Any, () -> Boolean>()
    private val session=device.let { d ->
        val prefs=app.getSharedPreferences("haoke_updates_v1.${d.applicationId}.${d.channel}.${d.certificate}",Context.MODE_PRIVATE)
        val gson=Gson()
        HaokeUpdateSession(viewModelScope,d,object: HaokeUpdateStore {
            override fun read(): HaokeUpdateState = prefs.getString("state",null)?.let {
                gson.fromJson(it,HaokeUpdateState::class.java).also { s -> require(s.valid()) }
            } ?: HaokeUpdateState()
            override fun write(state: HaokeUpdateState) { check(prefs.edit().putString("state",gson.toJson(state)).commit()) }
        },::fetch,canInteract={ manual ->
            if (manual) manualScreens.values.any { it() } else autoGuard()
        },verifyInstallation={ check(installedDevice(app)==d) })
    }
    val ui=session.ui
    fun automaticGuard(guard: () -> Boolean) { autoGuard = guard }
    fun automaticEligibility(allowed: Boolean) {
        automaticAllowed = allowed
        session.eligibility(allowed, manualScreens.isNotEmpty())
    }
    fun manualEligibility(screen: Any, guard: (() -> Boolean)?) {
        if (guard == null) manualScreens.remove(screen) else manualScreens[screen] = guard
        session.eligibility(automaticAllowed, manualScreens.isNotEmpty())
    }
    fun check() { session.check(true) }
    fun dismiss() { session.dismiss() }
    fun later() { session.later() }
    fun ignore() { session.ignore() }
    override fun onCleared() { session.close(); super.onCleared() }
    companion object {
        private val client=OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .callTimeout(12,TimeUnit.SECONDS).connectTimeout(8,TimeUnit.SECONDS).build()
        @Suppress("DEPRECATION")
        private fun installedDevice(context: Context): UpdateDevice {
            require(context.packageName==HaokeIdentity.applicationId)
            val flags=if(Build.VERSION.SDK_INT>=28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
            val info=context.packageManager.getPackageInfo(context.packageName,flags)
            val signatures=if(Build.VERSION.SDK_INT>=28) info.signingInfo!!.apkContentsSigners else info.signatures!!
            require(signatures.size==1)
            val cert=sha256(signatures.single().toByteArray())
            require(cert==HaokeIdentity.certificate)
            val version=if(Build.VERSION.SDK_INT>=28) info.longVersionCode else info.versionCode.toLong()
            return UpdateDevice(context.packageName,HaokeIdentity.softwareId,HaokeIdentity.channel,cert,version,Build.VERSION.SDK_INT,Build.SUPPORTED_ABIS.toSet())
        }
        private suspend fun fetch(): ByteArray=suspendCancellableCoroutine { continuation ->
            val call=client.newCall(Request.Builder().url(HaokeIdentity.feed).header("Accept","application/json").build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object: Callback {
                override fun onFailure(call: Call,e: IOException) { if(continuation.isActive) continuation.resumeWithException(IOException("Update unavailable")) }
                override fun onResponse(call: Call,response: Response) {
                    try {
                        val bytes=response.use {
                            require(it.code==200)
                            val body=it.body ?: throw IOException("Update unavailable")
                            require(body.contentLength()<=65536)
                            body.byteStream().use { input ->
                                val buffer=ByteArray(65537); var size=0
                                while(size<buffer.size) { val n=input.read(buffer,size,buffer.size-size); if(n<0) break; size+=n }
                                require(size in 1..65536); buffer.copyOf(size)
                            }
                        }
                        if(continuation.isActive) continuation.resume(bytes)
                    } catch(_: Exception) { if(continuation.isActive) continuation.resumeWithException(IOException("Update unavailable")) }
                }
            })
        }
    }
}

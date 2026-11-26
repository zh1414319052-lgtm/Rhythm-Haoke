/* SPDX-License-Identifier: GPL-3.0-or-later
 * Haoke update contract v1, adapted from the maintained Anx Reader implementation.
 */
package chromahub.rhythm.app.updates

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.Gson
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest
import java.time.Instant
import java.util.Base64

object HaokeIdentity {
    const val applicationId = "org.haoke.rhythm"
    const val softwareId = "94c5ebb353ca11e3"
    const val channel = "stable"
    const val certificate = "26677bbe6db01ba38b09146c261c2286b06108d7dc58f1aedadb7c02e76d8758"
    const val keyId = "haoke-updates-000ef7a45a5a58d5"
    const val publicKey = "+8cSV1C+t+6GipgPi3a2zjZ4T3W/Z+tZDKzzO4tQXOY="
    const val feed = "https://www.haoke.org/api/client-updates/v1/org.haoke.rhythm/stable"
    const val detailPage = "https://www.haoke.org/software/94c5ebb353ca11e3"
}

data class UpdateDevice(val applicationId: String, val softwareId: String, val channel: String,
    val certificate: String, val version: Long, val sdk: Int, val abis: Set<String>)
@androidx.annotation.Keep
data class HaokeRelease(val id: String, val softwareId: String, val version: Long, val name: String,
    val publishedAt: String, val zh: String, val en: String, val pageUrl: String, val hash: String,
    val certificate: String, val size: Long, val minSdk: Int, val abis: Set<String>) {
    fun compatible(device: UpdateDevice) = device.sdk >= minSdk && abis.any { it in device.abis }
}
data class HaokeManifest(val revision: Long, val status: String, val expiresAt: Instant, val release: HaokeRelease?) {
    // Feed renewal changes validity/signature without changing revision content.
    val contentDigest: String get() = sha256(Gson().toJson(listOf(status, release?.let {
        listOf(it.id,it.softwareId,it.version,it.name,it.publishedAt,it.zh,it.en,it.pageUrl,
            it.hash,it.certificate,it.size,it.minSdk,it.abis.sorted())
    })).toByteArray(Charsets.UTF_8))
}
class InvalidUpdate : Exception("Update validation failed")
internal fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

class HaokeManifestVerifier(private val keys: Map<String, ByteArray> = mapOf(
    HaokeIdentity.keyId to Base64.getDecoder().decode(HaokeIdentity.publicKey))) {
    fun verify(envelope: ByteArray, device: UpdateDevice, now: Instant): HaokeManifest {
        try {
            require(envelope.size in 1..65536)
            val e = parse(envelope)
            require(text(e,"algorithm",16)=="Ed25519")
            val key = keys[text(e,"keyId",80)] ?: throw InvalidUpdate()
            require(key.size==32)
            val payload = base64(e,"payload",32768)
            val signature = base64(e,"signature",64)
            require(signature.size==64)
            val verifier = Ed25519Signer()
            verifier.init(false,Ed25519PublicKeyParameters(key,0))
            verifier.update(payload,0,payload.size)
            require(verifier.verifySignature(signature))
            val p = parse(payload)
            require(number(p,"schemaVersion")==1L)
            require(text(p,"applicationId",128)==device.applicationId && text(p,"channel",16)==device.channel)
            val revision = number(p,"revision")
            val issued = date(p,"issuedAt"); val expires = date(p,"expiresAt")
            require(issued <= now.plusSeconds(300) && expires > now && expires > issued && expires <= issued.plusSeconds(172800))
            val status = text(p,"status",16)
            require(status in setOf("published","withdrawn","none"))
            val release = if (status=="published") {
                require(revision>0)
                val r = p.getAsJsonObject("release")
                val id = text(r,"releaseId",80); val software = text(r,"softwareId",80)
                require(slug.matches(id) && software==device.softwareId)
                val page = text(r,"pageUrl",512); val uri = URI(page)
                require(uri.scheme=="https" && uri.host=="haoke.org" && uri.port==-1 && uri.userInfo==null &&
                    uri.rawQuery==null && uri.rawFragment==null && uri.rawPath=="/software/$software/releases/$id")
                val cert = text(r,"certificateSha256",64); val hash = text(r,"apkSha256",64)
                require(sha.matches(cert) && sha.matches(hash) && cert==device.certificate)
                val a = r.getAsJsonArray("abis")
                require(a.size() in 1..4)
                val abis = a.map { string(it,20) }
                require(abis.toSet().size==abis.size && abis.all { it in supportedAbis })
                val notes = r.getAsJsonObject("notes")
                val published = date(r,"publishedAt")
                require(published <= issued.plusSeconds(300))
                HaokeRelease(id,software,number(r,"versionCode",1),text(r,"versionName",80),published.toString(),
                    text(notes,"zh",4000),text(notes,"en",4000),page,hash,cert,number(r,"sizeBytes",1),
                    number(r,"minSdk",21,1000).toInt(),abis.toSet())
            } else { require(p.has("release") && p["release"].isJsonNull); null }
            return HaokeManifest(revision,status,expires,release)
        } catch (_: Exception) { throw InvalidUpdate() }
    }
    private fun parse(bytes: ByteArray): JsonObject {
        val decoder=Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
        return JsonParser.parseString(decoder.decode(ByteBuffer.wrap(bytes)).toString()).asJsonObject
    }
    private fun string(v: JsonElement?, max: Int): String {
        require(v!=null && v.isJsonPrimitive && v.asJsonPrimitive.isString)
        return v.asString.also { require(it.isNotBlank() && it.length<=max) }
    }
    private fun text(o: JsonObject,k: String,max: Int) = string(o[k],max)
    private fun number(o: JsonObject,k: String,min: Long=0,max: Long=9007199254740991): Long {
        val v=o[k]; require(v!=null && v.isJsonPrimitive && v.asJsonPrimitive.isNumber)
        require(Regex("0|[1-9][0-9]*").matches(v.asString))
        return v.asString.toLong().also { require(it in min..max) }
    }
    private fun date(o: JsonObject,k: String): Instant {
        val s=text(o,k,32)
        require(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}(\\.[0-9]{1,6})?Z").matches(s))
        return Instant.parse(s).also { require(it.toString().take(19)==s.take(19)) }
    }
    private fun base64(o: JsonObject,k: String,max: Int): ByteArray {
        val s=text(o,k,((max+2)/3)*4)
        return Base64.getDecoder().decode(s).also { require(it.size<=max && Base64.getEncoder().encodeToString(it)==s) }
    }
    companion object {
        private val sha=Regex("[a-f0-9]{64}")
        private val slug=Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,79}")
        private val supportedAbis=setOf("arm64-v8a","armeabi-v7a","x86","x86_64")
    }
}

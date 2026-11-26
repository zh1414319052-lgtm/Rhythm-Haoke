/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.updates

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64

/** All signing keys here are ephemeral test identities generated in memory. */
@OptIn(ExperimentalCoroutinesApi::class)
class HaokeUpdateTest {
    private val key=Ed25519PrivateKeyParameters(SecureRandom())
    private val verifier=HaokeManifestVerifier(mapOf("fixture" to key.generatePublicKey().encoded))
    private val now=Instant.parse("2026-11-26T10:00:00Z")
    private val device=UpdateDevice(HaokeIdentity.applicationId,HaokeIdentity.softwareId,"stable",HaokeIdentity.certificate,10,35,setOf("x86_64"))
    private fun payload(time: Instant=now,version: Long=11,revision: Long=1): JsonObject = JsonParser.parseString("""
        {"schemaVersion":1,"applicationId":"org.haoke.rhythm","channel":"stable","revision":$revision,
        "issuedAt":"$time","expiresAt":"${time.plusSeconds(86400)}","status":"published","release":{
        "releaseId":"fixture-1","softwareId":"94c5ebb353ca11e3","versionCode":$version,"versionName":"Fixture $version",
        "publishedAt":"2026-11-26T09:00:00Z","notes":{"zh":"更新说明","en":"Release notes"},
        "pageUrl":"https://haoke.org/software/94c5ebb353ca11e3/releases/fixture-1",
        "apkSha256":"${"a".repeat(64)}","certificateSha256":"${device.certificate}","sizeBytes":1024,"minSdk":26,"abis":["x86_64"]}}
    """).asJsonObject
    private fun signed(p: JsonObject=payload()): ByteArray {
        val bytes=p.toString().toByteArray()
        val signer=Ed25519Signer().also { it.init(true,key); it.update(bytes,0,bytes.size) }
        return JsonObject().apply {
            addProperty("algorithm","Ed25519"); addProperty("keyId","fixture")
            addProperty("payload",Base64.getEncoder().encodeToString(bytes))
            addProperty("signature",Base64.getEncoder().encodeToString(signer.generateSignature()))
        }.toString().toByteArray()
    }
    private fun rejected(change: (JsonObject)->Unit) {
        val p=payload(); change(p)
        assertThrows(InvalidUpdate::class.java) { verifier.verify(signed(p),device,now) }
    }
    @Test fun productionPinVerifiesRecordedLiveNoneEnvelope() {
        val envelope=javaClass.getResourceAsStream("/haoke/rhythm-none-v1.json")!!.use { it.readBytes() }
        val m=HaokeManifestVerifier().verify(envelope,device,now)
        assertEquals("none",m.status); assertEquals(0L,m.revision); assertNull(m.release)
    }
    @Test fun verifiesExactBytesAndVersionBoundPage() {
        val m=verifier.verify(signed(),device,now)
        assertEquals(11L,m.release!!.version); assertTrue(m.release.compatible(device))
        val envelope=JsonParser.parseString(signed().toString(Charsets.UTF_8)).asJsonObject
        envelope.addProperty("payload",Base64.getEncoder().encodeToString(payload().toString().replace("Fixture","Changed").toByteArray()))
        assertThrows(InvalidUpdate::class.java) { verifier.verify(envelope.toString().toByteArray(),device,now) }
    }
    @Test fun rejectsAnotherProductChannelSoftwareAndCertificate() {
        rejected { it.addProperty("applicationId","org.haoke.anxreader") }
        rejected { it.addProperty("channel","qa") }
        rejected { it.getAsJsonObject("release").addProperty("softwareId","other") }
        rejected { it.getAsJsonObject("release").addProperty("certificateSha256","0".repeat(64)) }
    }
    @Test fun rejectsUntrustedKeysAndOversizeEnvelopes() {
        assertThrows(InvalidUpdate::class.java) { HaokeManifestVerifier().verify(signed(),device,now) }
        assertThrows(InvalidUpdate::class.java) { verifier.verify(ByteArray(65537),device,now) }
        val p=payload(); p.getAsJsonObject("release").getAsJsonObject("notes").addProperty("zh","字".repeat(20000))
        assertThrows(InvalidUpdate::class.java) { verifier.verify(signed(p),device,now) }
    }
    @Test fun rejectsExpiredFutureOverlongAndNormalizedInvalidDates() {
        rejected { it.addProperty("expiresAt",now.toString()) }
        rejected { it.addProperty("issuedAt",now.plusSeconds(301).toString()) }
        rejected { it.addProperty("expiresAt",now.plusSeconds(172801).toString()) }
        rejected { it.addProperty("issuedAt","2026-11-31T10:00:00Z") }
    }
    @Test fun rejectsInvalidSchemaTypesStatusAndReleaseShape() {
        rejected { it.addProperty("schemaVersion",2) }
        rejected { it.addProperty("revision","1") }
        rejected { it.addProperty("status","draft") }
        rejected { it.addProperty("status","none") }
        rejected { it.getAsJsonObject("release").addProperty("sizeBytes",0) }
    }
    @Test fun rejectsForeignOrMutableDownloadPages() {
        for(url in listOf("http://haoke.org/software/94c5ebb353ca11e3/releases/fixture-1","https://evil.example/a",
            "https://haoke.org/software/94c5ebb353ca11e3","https://haoke.org/software/94c5ebb353ca11e3/releases/fixture-1?download=1",
            "https://user@haoke.org/software/94c5ebb353ca11e3/releases/fixture-1")) {
            rejected { it.getAsJsonObject("release").addProperty("pageUrl",url) }
        }
    }
    @Test fun withdrawalAndNoneRequireNullRelease() {
        val p=payload(); p.addProperty("status","none"); p.add("release",com.google.gson.JsonNull.INSTANCE); p.addProperty("revision",0)
        assertNull(verifier.verify(signed(p),device,now).release)
        p.addProperty("status","withdrawn"); p.addProperty("revision",2)
        assertEquals("withdrawn",verifier.verify(signed(p),device,now).status)
    }
    @Test fun validatesAbiAndReportsCompatibilityLocally() {
        rejected { it.getAsJsonObject("release").add("abis",JsonParser.parseString("[\"unknown\"]")) }
        rejected { it.getAsJsonObject("release").add("abis",JsonParser.parseString("[\"x86_64\",\"x86_64\"]")) }
        val p=payload(); p.getAsJsonObject("release").addProperty("minSdk",36)
        assertFalse(verifier.verify(signed(p),device,now).release!!.compatible(device))
    }
    @Test fun preservesCheckpointsAcrossRenewalAndRejectsRollbackOrChangedRevision() {
        val m=verifier.verify(signed(),device,now); val state=HaokeUpdateState().checkpoint(m)
        val renewed=verifier.verify(signed(payload(now.plusSeconds(20))),device,now.plusSeconds(20))
        assertEquals(m.contentDigest,renewed.contentDigest); assertEquals(state,state.checkpoint(renewed))
        val changed=payload(); changed.getAsJsonObject("release").addProperty("versionName","Changed")
        assertThrows(InvalidUpdate::class.java) { state.checkpoint(verifier.verify(signed(changed),device,now)) }
        assertThrows(InvalidUpdate::class.java) { state.checkpoint(m.copy(revision=0)) }
        val older=payload(version=10,revision=2)
        assertThrows(InvalidUpdate::class.java) { state.checkpoint(verifier.verify(signed(older),device,now)) }
    }
    private class Store: HaokeUpdateStore {
        var state=HaokeUpdateState(); var fail=false; var onWrite: ((HaokeUpdateState)->Unit)?=null
        override fun read()=state
        override fun write(state: HaokeUpdateState) { if(fail) error("fixture storage unavailable"); this.state=state; onWrite?.invoke(state) }
    }
    private fun TestScope.session(store: Store,fetch: suspend ()->ByteArray) = HaokeUpdateSession(backgroundScope,device,store,fetch,verifier,
        { now.plusMillis(testScheduler.currentTime) }, StandardTestDispatcher(testScheduler))
    @Test fun automaticOfferAcknowledgesOnceAcrossRestartAndNewerVersionStillShows() = runTest {
        val store=Store(); var version=11L
        val s=session(store) { signed(payload(now.plusMillis(testScheduler.currentTime),version,version)) }
        s.eligibility(true,false); runCurrent(); assertNotNull(s.ui.value.offer); s.dismiss(); s.close()
        val restarted=session(store) { signed(payload(now.plusMillis(testScheduler.currentTime),version,version)) }
        advanceTimeBy(60001); restarted.eligibility(true,false); runCurrent(); assertNull(restarted.ui.value.offer)
        version=12; restarted.eligibility(false,false); advanceTimeBy(60001); restarted.eligibility(true,false); runCurrent()
        assertEquals(12L,restarted.ui.value.offer!!.release.version)
    }
    @Test fun laterExpiresAfter24HoursIgnorePersistsAndManualBypassesBoth() {
        var state=HaokeUpdateState().acknowledge(11).later(11,1000)
        assertTrue(state.suppressed(11,86_400_999)); assertFalse(state.suppressed(11,86_401_000))
        state=state.ignore(11); assertTrue(state.suppressed(11,999_999_999)); assertFalse(state.suppressed(12,1000))
    }
    @Test fun manualBypassesDebounceAndIgnoredVersionWithoutDuplicatingFlight() = runTest {
        val store=Store().apply { state=state.ignore(11).copy(lastCheck=now.toEpochMilli()) }
        val gate=CompletableDeferred<Unit>(); var calls=0
        val s=session(store) { calls++; gate.await(); signed() }
        s.eligibility(false,true); s.check(true); s.check(true); runCurrent(); assertEquals(1,calls)
        gate.complete(Unit); runCurrent(); assertNotNull(s.ui.value.offer)
    }
    @Test fun routeExitCancelsNetworkAndDiscardsLateResults() = runTest {
        val store=Store(); var cancelled=false
        val s=session(store) { try { awaitCancellation() } finally { cancelled=true } }
        s.eligibility(true,false); runCurrent(); s.eligibility(false,false); runCurrent()
        assertTrue(cancelled); assertNull(s.ui.value.offer); assertEquals(0L,store.state.prompted)
    }
    @Test fun unsafeTransitionDuringPersistenceRestoresUnseenReminder() = runTest {
        val store=Store(); val s=session(store) { signed() }
        store.onWrite={ if(it.prompted==11L) s.eligibility(false,false) }
        s.eligibility(true,false); runCurrent()
        assertNull(s.ui.value.offer); assertEquals(0L,store.state.prompted); assertEquals(1L,store.state.revision)
    }
    @Test fun storageFailurePreventsPromptAndCanRecover() = runTest {
        val store=Store().apply { fail=true }; val s=session(store) { signed(payload(now.plusMillis(testScheduler.currentTime))) }
        s.eligibility(false,true); s.check(true); runCurrent(); assertNull(s.ui.value.offer); assertEquals(HaokeCheckStatus.FAILED,s.ui.value.status)
        store.fail=false; s.check(true); runCurrent(); assertNotNull(s.ui.value.offer)
    }
    @Test fun boundedForegroundRetriesRecoverWithoutTapAndStopAfterTwo() = runTest {
        val store=Store(); var calls=0
        val s=session(store) { calls++; if(calls<3) error("offline"); signed(payload(now.plusMillis(testScheduler.currentTime))) }
        s.eligibility(true,false); runCurrent(); assertEquals(1,calls)
        advanceTimeBy(60_001); runCurrent(); assertEquals(2,calls)
        advanceTimeBy(300_001); runCurrent(); assertEquals(3,calls); assertNotNull(s.ui.value.offer)
        val failing=session(Store()) { calls++; error("offline") }
        val start=calls; failing.eligibility(true,false); runCurrent()
        advanceTimeBy(60_001); runCurrent(); advanceTimeBy(300_001); runCurrent(); advanceTimeBy(900_000); runCurrent()
        assertEquals(3,calls-start)
    }
    @Test fun backgroundCancelsRetryTimerAndSuccessDoesNotPoll() = runTest {
        var calls=0; val s=session(Store()) { calls++; error("offline") }
        s.eligibility(true,false); runCurrent(); s.eligibility(false,false)
        advanceTimeBy(600_000); runCurrent(); assertEquals(1,calls)
        val p=payload(); p.addProperty("status","none"); p.addProperty("revision",0); p.add("release",com.google.gson.JsonNull.INSTANCE)
        val current=session(Store()) { calls++; signed(p) }; current.eligibility(true,false); runCurrent()
        advanceTimeBy(600_000); runCurrent(); assertEquals(2,calls)
    }
    @Test fun withdrawalOrRefreshFailureNeverRevivesOldOffer() = runTest {
        val store=Store(); var response=signed(); var fail=false
        val s=session(store) { if(fail) error("offline") else response }
        s.eligibility(true,true); runCurrent(); assertNotNull(s.ui.value.offer); s.dismiss()
        val p=payload(revision=2); p.addProperty("status","withdrawn"); p.add("release",com.google.gson.JsonNull.INSTANCE)
        response=signed(p); s.check(true); runCurrent(); assertNull(s.ui.value.offer); assertEquals(2L,store.state.revision)
        fail=true; s.check(true); runCurrent(); assertNull(s.ui.value.offer); assertEquals(HaokeCheckStatus.FAILED,s.ui.value.status)
    }
    @Test fun liveSafetyGuardRejectsPlaybackOrRouteChangeBeforeComposeCatchesUp() = runTest {
        val store=Store(); val gate=CompletableDeferred<Unit>(); var safe=true
        val s=HaokeUpdateSession(backgroundScope,device,store,{ gate.await(); signed() },verifier,
            {now},StandardTestDispatcher(testScheduler),{safe})
        s.eligibility(true,false); runCurrent(); safe=false; gate.complete(Unit); runCurrent()
        assertNull(s.ui.value.offer); assertEquals(0L,store.state.prompted)
    }
    @Test fun transientPlatformInitializationRecoversInTheSameForegroundSession() = runTest {
        var attempts=0; var requests=0
        val s=HaokeUpdateSession(backgroundScope,device,Store(),{ requests++; signed(payload(now.plusMillis(testScheduler.currentTime))) },verifier,
            {now.plusMillis(testScheduler.currentTime)},StandardTestDispatcher(testScheduler),verifyInstallation={ attempts++; if(attempts==1) error("Temporary platform initialization failure") })
        s.eligibility(true,false); runCurrent(); assertEquals(0,requests)
        advanceTimeBy(60_001); runCurrent(); assertEquals(2,attempts); assertEquals(1,requests); assertNotNull(s.ui.value.offer)
    }
}

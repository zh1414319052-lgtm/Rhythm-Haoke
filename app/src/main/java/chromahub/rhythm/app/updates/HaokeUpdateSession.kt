/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.updates

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

interface HaokeUpdateStore {
    fun read(): HaokeUpdateState
    /** Must atomically persist or throw. */
    fun write(state: HaokeUpdateState)
}
enum class HaokeCheckStatus { IDLE, CHECKING, CURRENT, INCOMPATIBLE, FAILED }
@androidx.annotation.Keep
data class HaokeOffer(val release: HaokeRelease, val expiresAt: Instant)
@androidx.annotation.Keep
data class HaokeUpdateUi(val status: HaokeCheckStatus=HaokeCheckStatus.IDLE,
    val offer: HaokeOffer?=null, val saving: Boolean=false)

/** Foreground-only coordinator. No cached offer survives a refresh or unsafe route. */
class HaokeUpdateSession(private val scope: CoroutineScope, private val device: UpdateDevice,
    private val store: HaokeUpdateStore, private val fetch: suspend () -> ByteArray,
    private val verifier: HaokeManifestVerifier=HaokeManifestVerifier(),
    private val clock: () -> Instant = Instant::now, private val io: CoroutineDispatcher=Dispatchers.IO,
    private val canInteract: (Boolean)->Boolean = { true }, private val verifyInstallation: ()->Unit = {}) {
    private val _ui=MutableStateFlow(HaokeUpdateUi())
    val ui=_ui.asStateFlow()
    private val writes=Mutex()
    private var request: Job?=null
    private var timer: Job?=null
    private var automaticSafe=false
    private var manualSafe=false
    private var manual=false
    private var generation=0
    private var retries=0
    private var offerWasManual=false

    fun eligibility(automatic: Boolean, manual: Boolean) {
        val entered=automatic && !automaticSafe
        automaticSafe=automatic; manualSafe=manual
        if ((this.manual && !manual) || (!this.manual && !automatic)) {
            generation++; request?.cancel(); request=null
            if (_ui.value.offer==null || !(if (offerWasManual) manual else automatic)) _ui.value=HaokeUpdateUi()
        }
        if (!automatic) { timer?.cancel(); timer=null }
        if (entered && _ui.value.offer==null) check(false)
    }
    fun check(manual: Boolean) {
        if (!(if(manual) manualSafe else automaticSafe) || !canInteract(manual)) return
        if (_ui.value.offer!=null) return
        if (request?.isActive==true) {
            if(manual) this.manual=true // Promote the same request; never run two.
            return
        }
        timer?.cancel(); timer=null
        this.manual=manual
        val epoch=++generation
        request=scope.launch {
            try {
                withContext(io) { verifyInstallation() }
                ensureActive()
                var deferred=0L
                writes.withLock {
                    withContext(io) {
                        val state=store.read().also { require(it.valid()) }
                        deferred=if(this@HaokeUpdateSession.manual) 0 else state.debounce(clock().toEpochMilli())
                        if(deferred==0L) store.write(state.copy(lastCheck=clock().toEpochMilli()))
                    }
                }
                if(deferred>0) { retry(deferred); return@launch }
                _ui.value=HaokeUpdateUi(HaokeCheckStatus.CHECKING)
                val envelope=fetch()
                val manifest=withContext(io) { verifier.verify(envelope,device,clock()) }
                ensureActive()
                writes.withLock { withContext(io) { store.write(store.read().also { require(it.valid()) }.checkpoint(manifest)) } }
                ensureActive()
                if(!safe(epoch)) return@launch
                val release=manifest.release
                if(release==null || release.version<=device.version) {
                    retries=0; _ui.value=HaokeUpdateUi(HaokeCheckStatus.CURRENT)
                } else if(!release.compatible(device)) {
                    retries=0; _ui.value=HaokeUpdateUi(HaokeCheckStatus.INCOMPATIBLE)
                } else {
                    val offer=HaokeOffer(release,manifest.expiresAt)
                    present(offer,epoch)
                    retries=0
                }
            } catch(e: CancellationException) { throw e }
            catch (_: Exception) {
                if(safe(epoch)) {
                    _ui.value=HaokeUpdateUi(if(this@HaokeUpdateSession.manual) HaokeCheckStatus.FAILED else HaokeCheckStatus.IDLE)
                    if(!this@HaokeUpdateSession.manual) retry(if(retries==0) 60_000 else 300_000)
                }
            } finally {
                if(generation==epoch) {
                    request=null
                    if(_ui.value.status==HaokeCheckStatus.CHECKING) _ui.value=HaokeUpdateUi()
                }
            }
        }
    }
    private fun safe(epoch: Int)=generation==epoch && (if(manual) manualSafe else automaticSafe) && canInteract(manual)
    private fun retry(delayMs: Long) {
        if(!automaticSafe || retries>=2) return
        retries++
        timer=scope.launch { delay(delayMs); if(automaticSafe) check(false) }
    }
    private suspend fun present(offer: HaokeOffer,epoch: Int) {
        writes.withLock {
            val previous=withContext(io) { store.read().also { require(it.valid()) } }
            if(!safe(epoch) || offer.expiresAt<=clock() || (!manual && previous.suppressed(offer.release.version,clock().toEpochMilli()))) {
                if(safe(epoch)) _ui.value=HaokeUpdateUi()
                return
            }
            // Keep persistence and synchronous UI publication in one serialized transaction.
            // Cancellation/route exit during the disk write restores the unseen reminder.
            var persisted=false
            try {
                persisted=true
                withContext(NonCancellable+io) { store.write(previous.acknowledge(offer.release.version)) }
                currentCoroutineContext().ensureActive()
                if(!safe(epoch) || offer.expiresAt<=clock()) return
                offerWasManual=manual
                _ui.value=HaokeUpdateUi(offer=offer)
                persisted=false
            } finally {
                if(persisted) withContext(NonCancellable+io) { store.write(previous) }
            }
        }
    }
    /** Dismiss/View/Back already acknowledged at presentation. */
    fun dismiss() { _ui.value=HaokeUpdateUi() }
    fun later()=choose(true)
    fun ignore()=choose(false)
    private fun choose(later: Boolean) {
        val offer=_ui.value.offer ?: return
        if(_ui.value.saving) return
        _ui.value=_ui.value.copy(saving=true)
        scope.launch {
            try {
                writes.withLock { withContext(io) {
                    val state=store.read().also { require(it.valid()) }
                    store.write(if(later) state.later(offer.release.version,clock().toEpochMilli()) else state.ignore(offer.release.version))
                } }
                if(_ui.value.offer==offer) dismiss()
            } catch (_: Exception) {
                if(_ui.value.offer==offer) _ui.value=_ui.value.copy(status=HaokeCheckStatus.FAILED,saving=false)
            }
        }
    }
    fun close() { generation++; request?.cancel(); timer?.cancel(); request=null; timer=null; _ui.value=HaokeUpdateUi() }
}

/* SPDX-License-Identifier: GPL-3.0-or-later */
package chromahub.rhythm.app.updates

/** Immutable state stored atomically, separately for product/channel/certificate. */
data class HaokeUpdateState(val revision: Long = -1, val digest: String = "", val maxVersion: Long = 0,
    val lastCheck: Long = 0, val prompted: Long = 0, val ignored: Long = 0,
    val snoozed: Long = 0, val snoozeUntil: Long = 0) {
    fun valid(): Boolean = revision >= -1 && maxVersion>=0 && lastCheck>=0 && prompted>=0 && ignored>=0 && snoozed>=0 && snoozeUntil>=0 &&
        (revision<0 || Regex("[a-f0-9]{64}").matches(digest))
    fun checkpoint(manifest: HaokeManifest): HaokeUpdateState {
        if (manifest.revision<revision || (manifest.revision==revision && manifest.contentDigest!=digest)) throw InvalidUpdate()
        val version=manifest.release?.version ?: 0
        if (version>0 && version<maxVersion) throw InvalidUpdate()
        return copy(revision=manifest.revision,digest=manifest.contentDigest,maxVersion=maxOf(maxVersion,version))
    }
    fun suppressed(version: Long, now: Long): Boolean {
        if (ignored==version) return true
        if (snoozed==version && snoozeUntil>0) return now<snoozeUntil
        return prompted==version
    }
    fun acknowledge(version: Long)=copy(prompted=version,snoozed=0,snoozeUntil=0)
    fun later(version: Long,now: Long)=copy(snoozed=version,snoozeUntil=now+86_400_000)
    fun ignore(version: Long)=copy(ignored=version)
    fun debounce(now: Long): Long = (60_000-(now-lastCheck)).takeIf { lastCheck>0 && now>=lastCheck && it>0 } ?: 0
}

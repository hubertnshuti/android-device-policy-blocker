package io.github.hubertnshuti.focuslock.core

class FakeClock(var now: TimeSnapshot) : Clock {
    override fun now() = now
    fun advance(ms: Long) { now = now.copy(wallMs = now.wallMs + ms, elapsedMs = now.elapsedMs + ms) }
    fun reboot(offMs: Long, uptimeMs: Long = 15_000L) {
        now = TimeSnapshot(now.wallMs + offMs + uptimeMs, uptimeMs, now.bootCount + 1)
    }
}

/** Stores the encoded JSON, so every test also exercises the codec like the real store does. */
class FakeStore : StateStore {
    var json: String? = null
    override fun load() = json?.let { StateCodec.decode(it) } ?: EnforcementState.EMPTY
    override fun save(state: EnforcementState) { json = StateCodec.encode(state) }
}

class FakePolicy : PolicyGateway {
    override var isDeviceOwner = true
    val suspended = linkedSetOf<String>()
    val restrictions = linkedSetOf<String>()
    var alwaysOn = false
    var unsuspendable = setOf<String>()
    override fun setSuspended(packages: Collection<String>, suspended: Boolean): Set<String> {
        val refused = packages.filter { it in unsuspendable }.toSet()
        val ok = packages - refused
        if (suspended) this.suspended += ok else this.suspended -= ok.toSet()
        return refused
    }
    override fun addRestriction(key: String) = restrictions.add(key).let { true }
    override fun clearRestriction(key: String) = restrictions.remove(key).let { true }
    override fun prepareForSession() = emptyList<String>()
    override fun setAlwaysOnFilter(enabled: Boolean): Boolean { alwaysOn = enabled; return true }
}

class FakeFilter : FilterGateway {
    var domains: Set<String>? = null
    var startOk = true
    override fun start(domains: Set<String>): Boolean { if (startOk) this.domains = domains; return startOk }
    override fun stop() { domains = null }
}

class FakeAlarms : AlarmGateway {
    var scheduledAt: Long? = null
    override fun scheduleExpiry(elapsedRealtimeMs: Long) { scheduledAt = elapsedRealtimeMs }
    override fun cancelExpiry() { scheduledAt = null }
}

class MemoryLog : EventLog {
    val lines = mutableListOf<String>()
    override fun info(message: String) { lines += "I $message" }
    override fun warn(message: String) { lines += "W $message" }
}

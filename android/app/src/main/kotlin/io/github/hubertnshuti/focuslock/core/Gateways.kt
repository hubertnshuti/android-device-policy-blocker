package io.github.hubertnshuti.focuslock.core

/**
 * Boundaries between the pure enforcement logic and Android. Each has one real implementation in
 * the `android` package and a fake in unit tests.
 */

interface Clock {
    fun now(): TimeSnapshot
}

interface StateStore {
    fun load(): EnforcementState
    fun save(state: EnforcementState)
}

interface PolicyGateway {
    val isDeviceOwner: Boolean

    /** Suspends or unsuspends [packages]. Returns the packages the system refused to change. */
    fun setSuspended(packages: Collection<String>, suspended: Boolean): Set<String>

    fun addRestriction(key: String): Boolean
    fun clearRestriction(key: String): Boolean

    /** Locks time to the network and makes Private DNS opportunistic so DNS filtering holds. */
    fun prepareForSession(): List<String>

    /** Makes the filter an always-on VPN (restarted by Android) or clears that setting. */
    fun setAlwaysOnFilter(enabled: Boolean): Boolean
}

interface FilterGateway {
    /** Starts or updates DNS filtering for [domains]. Returns false if it could not start. */
    fun start(domains: Set<String>): Boolean
    fun stop()
}

interface AlarmGateway {
    fun scheduleExpiry(elapsedRealtimeMs: Long)
    fun cancelExpiry()
}

interface EventLog {
    fun info(message: String)
    fun warn(message: String)
}

/** Decides which packages must never be suspended; returns a reason, or null if blocking is safe. */
fun interface PackageGuard {
    fun protectionReason(packageName: String): String?
}

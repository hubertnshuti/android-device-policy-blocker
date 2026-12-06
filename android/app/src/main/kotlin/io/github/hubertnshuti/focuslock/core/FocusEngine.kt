package io.github.hubertnshuti.focuslock.core

import java.util.UUID

/**
 * The single place that turns the stored intent ("this session is active until X") into device
 * policy, and undoes it when the session ends.
 *
 * Every entry point follows the same pattern: load state, decide, persist the decision, then make
 * the device match it ([reconcile]). Because the decision is persisted before it is applied, a crash
 * or reboot at any point is repaired by the next reconcile, which runs on app start, boot, app update,
 * the expiry alarm and periodically while filtering is active.
 */
class FocusEngine(
    private val store: StateStore,
    private val clock: Clock,
    private val policy: PolicyGateway,
    private val filter: FilterGateway,
    private val alarms: AlarmGateway,
    private val log: EventLog,
    private val guard: PackageGuard,
    private val sessionRestrictions: List<String>,
) {

    companion object {
        const val MIN_DURATION_MS = 60_000L
        const val MAX_DURATION_MS = 24 * 60 * 60_000L
    }

    @Synchronized
    fun state(): EnforcementState = store.load()

    @Synchronized
    fun remainingMs(): Long {
        val session = store.load().session ?: return 0
        return SessionClock.remainingMs(session.timing, clock.now())
    }

    @Synchronized
    fun startSession(request: SessionRequest): StartResult {
        if (!policy.isDeviceOwner) {
            return StartResult.Rejected("Focus Lock is not the Device Owner yet, so Android will not let it block apps.")
        }
        if (request.durationMs < MIN_DURATION_MS || request.durationMs > MAX_DURATION_MS) {
            return StartResult.Rejected("Choose a duration between 1 minute and 24 hours.")
        }
        val skipped = linkedMapOf<String, String>()
        val packages = request.packages.filterTo(linkedSetOf()) { pkg ->
            val reason = guard.protectionReason(pkg)
            if (reason != null) skipped[pkg] = reason
            reason == null
        }
        val domains = request.domains.mapNotNullTo(linkedSetOf()) { DomainRules.normalize(it) }
        if (packages.isEmpty() && domains.isEmpty()) {
            return StartResult.Rejected("Select at least one app or website to block.")
        }

        val now = clock.now()
        val state = store.load()
        val current = state.session?.takeIf { SessionClock.remainingMs(it.timing, now) > 0 }
        val session = if (current == null) {
            ActiveSession(
                id = UUID.randomUUID().toString(),
                startedAtWallMs = now.wallMs,
                plannedDurationMs = request.durationMs,
                packages = packages,
                domains = domains,
                timing = SessionClock.start(now, request.durationMs),
            )
        } else {
            // Overlapping session: it can only make things stricter. Blocks are combined and the
            // session ends at whichever end time is later.
            val remaining = maxOf(SessionClock.remainingMs(current.timing, now), request.durationMs)
            current.copy(
                plannedDurationMs = (now.wallMs - current.startedAtWallMs).coerceAtLeast(0) + remaining,
                packages = current.packages + packages,
                domains = current.domains + domains,
                timing = SessionClock.start(now, remaining),
            )
        }
        store.save(state.copy(session = session))
        log.info(
            if (current == null) "Session started: ${packages.size} apps, ${domains.size} domains, ${request.durationMs / 60_000} min"
            else "Session extended: now ${session.packages.size} apps, ${session.domains.size} domains",
        )
        val report = reconcile(if (current == null) "session start" else "session extend")
        return StartResult.Started(store.load().session ?: session, skipped, report)
    }

    /** Deliberate early exit. The UI puts friction in front of this; the engine just obeys. */
    @Synchronized
    fun emergencyEnd(): ReconcileReport {
        val now = clock.now()
        val state = store.load()
        val session = state.session ?: return reconcile("emergency end (no session)")
        store.save(finish(state, session, SessionOutcome.EMERGENCY_EXIT, now))
        log.warn("Session ended early with the emergency exit")
        return reconcile("emergency end")
    }

    @Synchronized
    fun reconcile(reason: String): ReconcileReport {
        val now = clock.now()
        var state = store.load()
        val failures = mutableListOf<String>()

        var session = state.session
        if (session != null) {
            if (SessionClock.remainingMs(session.timing, now) <= 0) {
                state = finish(state, session, SessionOutcome.COMPLETED, now)
                log.info("Session finished; restoring access")
                session = null
            } else {
                session = session.copy(timing = SessionClock.reanchor(session.timing, now))
                state = state.copy(session = session)
            }
        }
        store.save(state)

        val owner = policy.isDeviceOwner
        if (session != null && !owner) {
            failures += "Focus Lock is no longer the Device Owner; blocks cannot be enforced."
        }
        val desired = if (session != null && owner) {
            AppliedPolicy(session.packages, sessionRestrictions.toSet(), session.domains.isNotEmpty())
        } else {
            AppliedPolicy.NONE
        }
        val applied = state.applied

        if (session != null && owner) {
            failures += policy.prepareForSession()
            if (desired.packages.isNotEmpty()) {
                val refused = policy.setSuspended(desired.packages, true)
                refused.forEach { failures += "Android refused to block $it" }
            }
            releasePackages(applied.packages - desired.packages)
            if (desired.filtering) {
                if (!policy.setAlwaysOnFilter(true)) failures += "Could not make website filter always-on"
                if (!filter.start(session.domains)) failures += "Website filter could not start"
            } else {
                stopFiltering(applied.filtering)
            }
            for (key in desired.restrictions) {
                if (!policy.addRestriction(key)) failures += "Could not apply restriction $key"
            }
            for (key in applied.restrictions - desired.restrictions) policy.clearRestriction(key)
            alarms.scheduleExpiry(SessionClock.deadlineElapsedMs(session.timing, now))
        } else {
            // Teardown in reverse order: lift restrictions first so the VPN setting can be cleared.
            if (owner) for (key in applied.restrictions) policy.clearRestriction(key)
            stopFiltering(applied.filtering)
            releasePackages(applied.packages)
            alarms.cancelExpiry()
        }

        val report = ReconcileReport(now.wallMs, reason, failures.isEmpty(), failures)
        if (failures.isEmpty()) log.info("Policy in sync ($reason)") else failures.forEach { log.warn(it) }
        store.save(state.copy(applied = desired, lastReport = report))
        return report
    }

    private fun releasePackages(packages: Set<String>) {
        if (packages.isEmpty() || !policy.isDeviceOwner) return
        val refused = policy.setSuspended(packages, false)
        // A package that was uninstalled meanwhile cannot be unsuspended and needs nothing more.
        if (refused.isNotEmpty()) log.warn("Could not unblock (likely uninstalled): ${refused.joinToString()}")
    }

    private fun stopFiltering(wasApplied: Boolean) {
        if (policy.isDeviceOwner) policy.setAlwaysOnFilter(false)
        filter.stop()
        if (wasApplied) log.info("Website filter stopped")
    }

    private fun finish(
        state: EnforcementState,
        session: ActiveSession,
        outcome: SessionOutcome,
        now: TimeSnapshot,
    ): EnforcementState {
        val record = SessionRecord(
            id = session.id,
            startedAtWallMs = session.startedAtWallMs,
            endedAtWallMs = now.wallMs,
            plannedDurationMs = session.plannedDurationMs,
            packageCount = session.packages.size,
            domainCount = session.domains.size,
            outcome = outcome,
        )
        val history = (listOf(record) + state.history).take(EnforcementState.MAX_HISTORY)
        return state.copy(session = null, history = history)
    }
}

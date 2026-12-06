package io.github.hubertnshuti.focuslock.core

/** A blocking session that is currently in force. */
data class ActiveSession(
    val id: String,
    val startedAtWallMs: Long,
    val plannedDurationMs: Long,
    val packages: Set<String>,
    val domains: Set<String>,
    val timing: SessionTiming,
)

enum class SessionOutcome { COMPLETED, EMERGENCY_EXIT }

/** A finished session, kept for the history screen. */
data class SessionRecord(
    val id: String,
    val startedAtWallMs: Long,
    val endedAtWallMs: Long,
    val plannedDurationMs: Long,
    val packageCount: Int,
    val domainCount: Int,
    val outcome: SessionOutcome,
)

/**
 * What this app has actually applied to the device, so it can be undone precisely even after a
 * crash in the middle of applying or removing a policy.
 */
data class AppliedPolicy(
    val packages: Set<String>,
    val restrictions: Set<String>,
    val filtering: Boolean,
) {
    companion object {
        val NONE = AppliedPolicy(emptySet(), emptySet(), false)
    }
}

/** Result of the last reconciliation between the stored intent and the device. */
data class ReconcileReport(
    val atWallMs: Long,
    val reason: String,
    val ok: Boolean,
    val failures: List<String>,
)

/** Everything the engine persists. Written atomically as one unit. */
data class EnforcementState(
    val session: ActiveSession?,
    val applied: AppliedPolicy,
    val history: List<SessionRecord>,
    val lastReport: ReconcileReport?,
) {
    companion object {
        val EMPTY = EnforcementState(null, AppliedPolicy.NONE, emptyList(), null)
        const val MAX_HISTORY = 100
    }
}

/** A request from the UI to start (or extend) a session. */
data class SessionRequest(
    val durationMs: Long,
    val packages: Set<String>,
    val domains: Set<String>,
)

sealed interface StartResult {
    data class Started(val session: ActiveSession, val skippedPackages: Map<String, String>, val report: ReconcileReport) : StartResult
    data class Rejected(val reason: String) : StartResult
}

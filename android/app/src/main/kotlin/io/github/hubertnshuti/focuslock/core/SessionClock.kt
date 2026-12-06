package io.github.hubertnshuti.focuslock.core

/**
 * A reading of the device clocks taken at one moment.
 *
 * @property wallMs wall-clock time ([System.currentTimeMillis]); can be changed by the user or network.
 * @property elapsedMs monotonic time since boot ([android.os.SystemClock.elapsedRealtime]); never jumps,
 *   counts deep sleep, resets to zero on reboot.
 * @property bootCount the device boot counter (`Settings.Global.BOOT_COUNT`), used to tell whether
 *   [elapsedMs] still belongs to the same boot as an earlier reading.
 */
data class TimeSnapshot(val wallMs: Long, val elapsedMs: Long, val bootCount: Int)

/**
 * How much of a session is left, anchored to one clock reading.
 *
 * Within one boot the remaining time is measured with the monotonic clock only, so changing the
 * wall clock cannot shorten a session. Across a reboot the monotonic clock restarts, so the time the
 * phone was off is measured with the wall clock; during a session the wall clock is locked to
 * network time by device policy (see `SessionRestrictions`).
 */
data class SessionTiming(
    val bootCount: Int,
    val anchorElapsedMs: Long,
    val anchorWallMs: Long,
    val remainingAtAnchorMs: Long,
)

object SessionClock {

    fun start(now: TimeSnapshot, durationMs: Long): SessionTiming {
        require(durationMs > 0) { "Duration must be positive" }
        return SessionTiming(now.bootCount, now.elapsedMs, now.wallMs, durationMs)
    }

    /** Remaining time in milliseconds, never negative. */
    fun remainingMs(timing: SessionTiming, now: TimeSnapshot): Long {
        val passed = if (isSameBoot(timing, now)) {
            now.elapsedMs - timing.anchorElapsedMs
        } else {
            // Clock moved backwards (or was reset) while the phone was off: count no time as passed
            // rather than granting extra access.
            (now.wallMs - timing.anchorWallMs).coerceAtLeast(0)
        }
        return (timing.remainingAtAnchorMs - passed).coerceAtLeast(0)
    }

    /** Re-anchors [timing] to [now] so later readings in this boot use the monotonic clock. */
    fun reanchor(timing: SessionTiming, now: TimeSnapshot): SessionTiming =
        SessionTiming(now.bootCount, now.elapsedMs, now.wallMs, remainingMs(timing, now))

    /** The monotonic deadline in this boot, for scheduling the expiry alarm. */
    fun deadlineElapsedMs(timing: SessionTiming, now: TimeSnapshot): Long =
        now.elapsedMs + remainingMs(timing, now)

    private fun isSameBoot(timing: SessionTiming, now: TimeSnapshot): Boolean =
        timing.bootCount == now.bootCount && now.elapsedMs >= timing.anchorElapsedMs
}

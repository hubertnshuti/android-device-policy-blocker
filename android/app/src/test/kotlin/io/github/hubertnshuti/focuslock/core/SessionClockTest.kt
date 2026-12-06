package io.github.hubertnshuti.focuslock.core

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionClockTest {

    private val twoHours = 2 * 60 * 60_000L
    private val start = TimeSnapshot(wallMs = 1_000_000_000L, elapsedMs = 50_000L, bootCount = 7)

    @Test
    fun `new session has the full duration left`() {
        val timing = SessionClock.start(start, twoHours)
        assertEquals(twoHours, SessionClock.remainingMs(timing, start))
    }

    @Test
    fun `within one boot only monotonic time counts`() {
        val timing = SessionClock.start(start, twoHours)
        val later = start.copy(elapsedMs = start.elapsedMs + 30 * 60_000L)
        assertEquals(90 * 60_000L, SessionClock.remainingMs(timing, later))
    }

    @Test
    fun `moving the wall clock forward does not shorten a session`() {
        val timing = SessionClock.start(start, twoHours)
        val tampered = start.copy(wallMs = start.wallMs + 10 * twoHours, elapsedMs = start.elapsedMs + 60_000L)
        assertEquals(twoHours - 60_000L, SessionClock.remainingMs(timing, tampered))
    }

    @Test
    fun `remaining time never goes below zero`() {
        val timing = SessionClock.start(start, twoHours)
        val muchLater = start.copy(elapsedMs = start.elapsedMs + 3 * twoHours)
        assertEquals(0L, SessionClock.remainingMs(timing, muchLater))
    }

    @Test
    fun `time while the phone was off counts after a reboot`() {
        val timing = SessionClock.start(start, twoHours)
        val afterReboot = TimeSnapshot(wallMs = start.wallMs + 45 * 60_000L, elapsedMs = 20_000L, bootCount = 8)
        assertEquals(75 * 60_000L, SessionClock.remainingMs(timing, afterReboot))
    }

    @Test
    fun `clock set backwards across a reboot grants no extra access`() {
        val timing = SessionClock.start(start, twoHours)
        val afterReboot = TimeSnapshot(wallMs = start.wallMs - 5 * twoHours, elapsedMs = 20_000L, bootCount = 8)
        assertEquals(twoHours, SessionClock.remainingMs(timing, afterReboot))
    }

    @Test
    fun `reboot is detected even without a boot counter`() {
        val noCounter = start.copy(bootCount = -1)
        val timing = SessionClock.start(noCounter, twoHours)
        val afterReboot = TimeSnapshot(wallMs = noCounter.wallMs + 10 * 60_000L, elapsedMs = 1_000L, bootCount = -1)
        assertEquals(110 * 60_000L, SessionClock.remainingMs(timing, afterReboot))
    }

    @Test
    fun `reanchoring keeps the remaining time and switches to the new boot`() {
        val timing = SessionClock.start(start, twoHours)
        val afterReboot = TimeSnapshot(wallMs = start.wallMs + 30 * 60_000L, elapsedMs = 10_000L, bootCount = 8)
        val anchored = SessionClock.reanchor(timing, afterReboot)
        assertEquals(8, anchored.bootCount)
        assertEquals(90 * 60_000L, anchored.remainingAtAnchorMs)
        val tenMinutesLater = afterReboot.copy(elapsedMs = afterReboot.elapsedMs + 10 * 60_000L)
        assertEquals(80 * 60_000L, SessionClock.remainingMs(anchored, tenMinutesLater))
    }

    @Test
    fun `deadline is now plus remaining on the monotonic clock`() {
        val timing = SessionClock.start(start, twoHours)
        val later = start.copy(elapsedMs = start.elapsedMs + 60_000L)
        assertEquals(start.elapsedMs + twoHours, SessionClock.deadlineElapsedMs(timing, later))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `zero duration is rejected`() {
        SessionClock.start(start, 0)
    }
}

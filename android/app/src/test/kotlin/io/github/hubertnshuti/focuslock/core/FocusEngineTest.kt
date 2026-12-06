package io.github.hubertnshuti.focuslock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class FocusEngineTest {

    private val minute = 60_000L
    private val restrictions = listOf("no_control_apps", "no_config_vpn")

    private lateinit var clock: FakeClock
    private lateinit var store: FakeStore
    private lateinit var policy: FakePolicy
    private lateinit var filter: FakeFilter
    private lateinit var alarms: FakeAlarms
    private lateinit var log: MemoryLog

    @Before
    fun setUp() {
        clock = FakeClock(TimeSnapshot(wallMs = 1_700_000_000_000L, elapsedMs = 100_000L, bootCount = 3))
        store = FakeStore()
        policy = FakePolicy()
        filter = FakeFilter()
        alarms = FakeAlarms()
        log = MemoryLog()
    }

    /** A fresh engine over the same store, as after a process death or reboot. */
    private fun engine() = FocusEngine(
        store, clock, policy, filter, alarms, log,
        guard = { pkg -> if (pkg == "com.android.settings") "Needed for device settings" else null },
        sessionRestrictions = restrictions,
    )

    private fun start(minutes: Long, packages: Set<String> = setOf("com.instagram.android"), domains: Set<String> = setOf("youtube.com")) =
        engine().startSession(SessionRequest(minutes * minute, packages, domains))

    @Test
    fun `start is rejected without device owner`() {
        policy.isDeviceOwner = false
        val result = start(30)
        assertTrue(result is StartResult.Rejected)
        assertTrue(policy.suspended.isEmpty())
    }

    @Test
    fun `start is rejected for out of range durations and empty selections`() {
        assertTrue(engine().startSession(SessionRequest(30_000L, setOf("a.b"), emptySet())) is StartResult.Rejected)
        assertTrue(engine().startSession(SessionRequest(25 * 60 * minute, setOf("a.b"), emptySet())) is StartResult.Rejected)
        assertTrue(engine().startSession(SessionRequest(30 * minute, emptySet(), setOf("not a domain"))) is StartResult.Rejected)
    }

    @Test
    fun `starting a session applies every policy`() {
        val result = start(120)
        assertTrue(result is StartResult.Started)
        assertEquals(setOf("com.instagram.android"), policy.suspended)
        assertEquals(restrictions.toSet(), policy.restrictions)
        assertEquals(setOf("youtube.com"), filter.domains)
        assertTrue(policy.alwaysOn)
        assertEquals(clock.now.elapsedMs + 120 * minute, alarms.scheduledAt)
        assertTrue((result as StartResult.Started).report.ok)
    }

    @Test
    fun `protected packages are skipped and reported`() {
        val result = start(30, packages = setOf("com.android.settings", "com.zhiliaoapp.musically")) as StartResult.Started
        assertEquals(setOf("com.zhiliaoapp.musically"), policy.suspended)
        assertEquals(setOf("com.android.settings"), result.skippedPackages.keys)
    }

    @Test
    fun `session stays active until its end and then restores everything`() {
        start(120)
        clock.advance(119 * minute)
        engine().reconcile("tick")
        assertEquals(setOf("com.instagram.android"), policy.suspended)

        clock.advance(minute)
        engine().reconcile("alarm")
        assertTrue(policy.suspended.isEmpty())
        assertTrue(policy.restrictions.isEmpty())
        assertNull(filter.domains)
        assertFalse(policy.alwaysOn)
        assertNull(alarms.scheduledAt)
        val state = store.load()
        assertNull(state.session)
        assertEquals(SessionOutcome.COMPLETED, state.history.single().outcome)
        assertEquals(AppliedPolicy.NONE, state.applied)
    }

    @Test
    fun `reboot keeps the session and counts the time the phone was off`() {
        start(120)
        clock.advance(30 * minute)
        policy.suspended.clear() // pretend something cleared it; reconcile must re-apply
        clock.reboot(offMs = 20 * minute)
        engine().reconcile("boot")
        assertEquals(setOf("com.instagram.android"), policy.suspended)
        val remaining = engine().remainingMs()
        assertEquals(120 * minute - 30 * minute - 20 * minute - 15_000L, remaining)
        assertEquals(clock.now.elapsedMs + remaining, alarms.scheduledAt)
    }

    @Test
    fun `session that ended while the phone was off is finished at boot`() {
        start(60)
        clock.reboot(offMs = 3 * 60 * minute)
        engine().reconcile("boot")
        assertNull(store.load().session)
        assertTrue(policy.suspended.isEmpty())
    }

    @Test
    fun `overlapping session combines blocks and keeps the later end`() {
        start(60, packages = setOf("app.one"), domains = setOf("reddit.com"))
        clock.advance(10 * minute)
        start(30, packages = setOf("app.two"), domains = setOf("x.com"))
        val session = store.load().session
        assertNotNull(session)
        assertEquals(setOf("app.one", "app.two"), policy.suspended)
        assertEquals(setOf("reddit.com", "x.com"), filter.domains)
        assertEquals(50 * minute, engine().remainingMs())

        start(90, packages = emptySet(), domains = setOf("tiktok.com"))
        assertEquals(90 * minute, engine().remainingMs())
        assertEquals(setOf("app.one", "app.two"), policy.suspended)
    }

    @Test
    fun `emergency exit ends the session and records it`() {
        start(120)
        engine().emergencyEnd()
        assertTrue(policy.suspended.isEmpty())
        assertEquals(SessionOutcome.EMERGENCY_EXIT, store.load().history.single().outcome)
    }

    @Test
    fun `apps only session does not start the filter`() {
        start(30, domains = emptySet())
        assertNull(filter.domains)
        assertFalse(policy.alwaysOn)
    }

    @Test
    fun `refused packages are reported as failures`() {
        policy.unsuspendable = setOf("com.google.android.dialer")
        val result = start(30, packages = setOf("com.google.android.dialer", "app.ok")) as StartResult.Started
        assertFalse(result.report.ok)
        assertEquals(setOf("app.ok"), policy.suspended)
    }

    @Test
    fun `filter failure is reported, other blocks still apply`() {
        filter.startOk = false
        val result = start(30) as StartResult.Started
        assertFalse(result.report.ok)
        assertEquals(setOf("com.instagram.android"), policy.suspended)
    }

    @Test
    fun `losing device owner is reported`() {
        start(30)
        policy.isDeviceOwner = false
        val report = engine().reconcile("check")
        assertFalse(report.ok)
    }

    @Test
    fun `state left from an interrupted apply is cleaned up`() {
        policy.suspended += "stale.app"
        store.save(EnforcementState.EMPTY.copy(applied = AppliedPolicy(setOf("stale.app"), setOf("no_config_vpn"), true)))
        policy.restrictions += "no_config_vpn"
        engine().reconcile("app start")
        assertTrue(policy.suspended.isEmpty())
        assertTrue(policy.restrictions.isEmpty())
        assertEquals(AppliedPolicy.NONE, store.load().applied)
    }

    @Test
    fun `history is capped`() {
        repeat(EnforcementState.MAX_HISTORY + 5) {
            start(1)
            clock.advance(minute)
            engine().reconcile("alarm")
        }
        assertEquals(EnforcementState.MAX_HISTORY, store.load().history.size)
    }
}

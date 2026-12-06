package io.github.hubertnshuti.focuslock.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StateCodecTest {

    @Test
    fun `full state survives a round trip`() {
        val state = EnforcementState(
            session = ActiveSession(
                id = "s1", startedAtWallMs = 10, plannedDurationMs = 7_200_000,
                packages = setOf("a.b", "c.d"), domains = setOf("youtube.com", "*.reddit.com"),
                timing = SessionTiming(bootCount = 4, anchorElapsedMs = 99, anchorWallMs = 10, remainingAtAnchorMs = 7_100_000),
            ),
            applied = AppliedPolicy(setOf("a.b"), setOf("no_config_vpn"), true),
            history = listOf(SessionRecord("s0", 1, 2, 3, 4, 5, SessionOutcome.EMERGENCY_EXIT)),
            lastReport = ReconcileReport(11, "boot", false, listOf("x")),
        )
        assertEquals(state, StateCodec.decode(StateCodec.encode(state)))
    }

    @Test
    fun `empty state survives a round trip`() {
        assertEquals(EnforcementState.EMPTY, StateCodec.decode(StateCodec.encode(EnforcementState.EMPTY)))
    }

    @Test
    fun `corrupt or unknown data decodes to null`() {
        assertNull(StateCodec.decode("{not json"))
        assertNull(StateCodec.decode("{\"version\": 99}"))
        assertNull(StateCodec.decode("{\"version\": 1}"))
    }
}

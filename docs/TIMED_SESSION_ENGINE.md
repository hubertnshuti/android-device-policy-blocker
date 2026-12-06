# Timed session engine

## Requirements

A two-hour session lasts two hours under normal conditions: not shortened by restarts, process death, clock changes or Doze, and ended promptly when it expires, even if the app is closed.

## Time sources

| Source | Property | Used for |
| --- | --- | --- |
| `SystemClock.elapsedRealtime()` | Monotonic, counts deep sleep, resets at boot | Remaining time within a boot; expiry alarm (`ELAPSED_REALTIME_WAKEUP`) |
| `System.currentTimeMillis()` | Wall clock, can be changed | Measuring time the phone was off between boots; display |
| `Settings.Global.BOOT_COUNT` | Increments every boot | Telling whether an elapsed reading is from the same boot |

## Algorithm (`core/SessionClock.kt`)

A session stores an **anchor**: `(bootCount, anchorElapsedMs, anchorWallMs, remainingAtAnchorMs)`.

```
same boot   → remaining = remainingAtAnchor − (elapsedNow − anchorElapsed)
after boot  → remaining = remainingAtAnchor − max(0, wallNow − anchorWall)
```

Every reconcile re-anchors to "now", so the wall clock is only ever used across one reboot, during which it is locked to network time by policy. A wall clock moved backwards counts as zero time passed: it can only lengthen a session, never shorten it. A reboot is also detected when the elapsed clock is smaller than the anchor, in case the boot counter is unavailable.

## Expiry

1. `AlarmManager.setExactAndAllowWhileIdle(ELAPSED_REALTIME_WAKEUP, deadline)` (permission `USE_EXACT_ALARM`, granted at install for sideloaded apps; falls back to an inexact allow-while-idle alarm if denied).
2. Backups: 60-second heartbeat while filtering, `BOOT_COMPLETED`, app update, app foreground.
3. Whichever fires first runs `reconcile`, which finishes the session and releases everything.

Alarms are cleared by a reboot, so `BOOT_COMPLETED` reschedules them.

## Persistence

The session is in `focus_state.json`, written atomically before any policy is applied. Process death between "save" and "apply" is repaired by the next reconcile.

## Overlapping sessions

Starting a session while one is active merges them: apps and domains are combined and the end is the later of the two. Nothing can be removed from an active session.

## Tests

`SessionClockTest` (10 tests) and `FocusEngineTest` (15 tests) cover: duration arithmetic, wall-clock tampering within a boot, reboot with time off, clock moved backwards across reboot, missing boot counter, expiry, expiry while powered off, overlapping sessions, emergency exit and history.

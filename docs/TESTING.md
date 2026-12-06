# Testing strategy

## Automated tests

| Suite | Location | Tests | What it covers |
| --- | --- | --- | --- |
| Session clock | `android/app/src/test/.../core/SessionClockTest.kt` | 10 | Duration math, monotonic timing, clock tampering, reboot accounting |
| Domain rules | `.../core/DomainRulesTest.kt` | 9 | Normalisation, URLs, wildcards, look-alikes |
| Focus engine | `.../core/FocusEngineTest.kt` | 15 | Start/validation, protected packages, expiry restore, reboot restore, expiry while off, overlapping sessions, emergency exit, failure reporting, Device Owner loss, interrupted-apply cleanup, history cap |
| State codec | `.../core/StateCodecTest.kt` | 3 | Round trip, corrupt and unknown versions |
| DNS packets | `.../vpn/DnsPacketFilterTest.kt` | 9 | IPv4/IPv6 checksums, NXDOMAIN replies, forwarding, dropping, malformed input |
| Dart domain | `test/domain/` | 16 | Domain rules (mirrors Kotlin), list import/export, durations, config round trip, status parsing |
| Dart widgets | `test/ui/` | 7 | Setup screen when not Device Owner, starter groups, starting a session, essential apps not selectable, emergency exit code |

Run everything:

```sh
flutter analyze && flutter test
cd android && ./gradlew :app:testDebugUnitTest :app:lintDebug
```

CI runs the same on every push and pull request.

### Why there are no instrumented (on-device) tests in CI

Device Owner cannot be granted on CI emulators without provisioning a fresh image per run, and package suspension, always-on VPN and reboots are the behaviours that matter. They are verified with the checklist below on the real phone.

## Physical device checklist

Phone: Google Pixel 6a, Android 17. Mark each with ✅ or ❌ and note anything odd. Tests marked 📱 cannot be done reliably on an emulator.

### Provisioning
- [ ] 📱 1. `dpm set-device-owner` prints `Success`.
- [ ] 2. Home shows **Device Owner: Active**.
- [ ] 📱 3. After a reboot, still Device Owner.

### App blocking
- [ ] 4. Start a 5-minute session with one app (for example Instagram). Its icon greys out; opening it shows "App paused".
- [ ] 5. Settings › Apps › Instagram: Force stop, Clear storage, Uninstall are unavailable.
- [ ] 6. Settings › Apps › Focus Lock: cannot force stop, clear data or uninstall.
- [ ] 7. Phone, Messages, Clock, keyboard and Settings still open.
- [ ] 8. When the timer ends (app closed), Instagram opens again within a minute.

### Website blocking
- [ ] 9. Session with the YouTube group: youtube.com fails in Chrome.
- [ ] 10. Same in another browser (Firefox, Samsung Internet if installed).
- [ ] 11. YouTube links from other apps (WhatsApp preview, Gmail) do not load video.
- [ ] 12. wikipedia.org still loads normally and quickly.
- [ ] 13. Switch Wi-Fi off (mobile data) → still blocked. Back to Wi-Fi → still blocked.
- [ ] 14. Settings › Network › VPN: cannot turn Focus Lock off; Private DNS is locked.
- [ ] 15. After the session, youtube.com loads again and the VPN key icon disappears.

### Session integrity
- [ ] 📱 16. Start a 20-minute session, reboot, unlock: blocks still active; remaining time ≈ 20 min minus elapsed (including power-off time).
- [ ] 📱 17. Power off for 5 minutes mid-session: countdown accounts for those 5 minutes.
- [ ] 18. Swipe Focus Lock away from recents: blocks remain.
- [ ] 19. Settings › System › Date & time: cannot change during a session.
- [ ] 20. Play Store: cannot install apps during a session.
- [ ] 21. Add guest / switch user: unavailable during a session.
- [ ] 📱 22. Hold power › long-press Power off (safe mode): unavailable.
- [ ] 23. Settings › Reset options › Erase all data: unavailable during a session.
- [ ] 24. Session expires while the phone is locked and idle for >30 minutes (Doze): apps restored on time (±1 min).

### Emergency exit and removal
- [ ] 25. Emergency exit: pasting into the code field is impossible; typing the code ends the session; history shows "ended early".
- [ ] 26. Settings › Remove Device Owner is disabled during a session, works afterwards, and the app can then be uninstalled.

## Test report (this release)

| Check | Result |
| --- | --- |
| `flutter analyze` (strict) | No issues |
| `flutter test` | 23 passed, 0 failed |
| `./gradlew :app:testDebugUnitTest` | 46 passed, 0 failed |
| `./gradlew :app:lintDebug` | 0 errors, 2 warnings (Flutter-managed Gradle version; KTX suggestion) |
| `flutter build apk --debug` / `--release` | Succeeded |
| `apksigner verify` on release APK | Verified (v2/v3 scheme, CN=Hubert Nshuti) |
| Emulator tests | Not performed |
| Physical device checklist | **Not yet performed**; to be run on the Pixel 6a |

# Software requirements specification

## 1. Scope
Focus Lock is a self-managed Android Device Policy Controller for one personal phone (Google Pixel 6a, Android 17; supported from Android 10). It blocks user-selected apps and websites for a chosen duration and restores access automatically when the time ends. It works offline, with no account, server, external administrator or paid service.

**Out of scope:** parental control, remote management, multiple devices, cloud sync, root, accessibility-based blocking, blocking by IP address or content inspection, preventing recovery-mode reset.

## 2. Constraints
- C1 Device Owner provisioning requires no accounts and a single user (or a factory reset).
- C2 Only APIs available to a Device Owner on stock Android; no root.
- C3 Free and open-source toolchain: Flutter/Dart (UI), Kotlin (platform code), Gradle.
- C4 No internet dependency for enforcement.

## 3. Functional requirements

| ID | Requirement | Status | Verified by |
| --- | --- | --- | --- |
| FR-1 | List launchable installed apps with icon, name, package and blocked state | Done | Widget test, device checklist 4 |
| FR-2 | Search apps; filter installed/system | Done | UI |
| FR-3 | Select single or multiple apps; create, rename, delete named app groups | Done | UI |
| FR-4 | Distinguish user, system and essential apps; essential apps cannot be selected | Done | `app_test` "essential apps", `FocusEngineTest` protected packages |
| FR-5 | Enter domains manually; validate and normalise them | Done | `DomainRulesTest`, `domain_rules_test` |
| FR-6 | Domain groups; add/remove domains; rename/delete groups | Done | UI |
| FR-7 | Subdomain and `*.` wildcard matching | Done | `DomainRulesTest` |
| FR-8 | Import and export domain lists and the whole configuration | Done | `domain_rules_test` export round trip, `models_test` |
| FR-9 | Start a session with 15/30/60/120/180/360/720 min or custom (1 min–24 h) | Done | `durations_test`, `app_test` |
| FR-10 | On start, block selected apps and websites, record start/expiry, persist, show countdown | Done | `FocusEngineTest` |
| FR-11 | On expiry, remove the session's restrictions, restore apps, stop filtering, update UI, record history | Done | `FocusEngineTest` expiry tests |
| FR-12 | Sessions survive reboot and process death | Done | `FocusEngineTest` reboot test; checklist 16–18 |
| FR-13 | Overlapping sessions merge and can only become stricter | Done | `FocusEngineTest` overlap test |
| FR-14 | Early end only through a deliberate emergency exit | Done | `emergency_exit_test` |
| FR-15 | Dashboard: Device Owner, protection, session, remaining time, counts, filter status, last check | Done | `app_test` |
| FR-16 | Settings: Device Owner status, diagnostics, boot/restore status, VPN status, essential apps, history, event log, config import/export, Device Owner removal | Done | UI |
| FR-17 | Guided Device Owner provisioning in-app and by script | Done | `app_test` setup, `scripts/provision.sh` |
| FR-18 | Remove Device Owner from the app outside sessions | Done | Checklist 26 |

## 4. Security requirements

| ID | Requirement | Status |
| --- | --- | --- |
| SR-1 | App blocking uses package suspension by the Device Owner, not overlays or accessibility | Done |
| SR-2 | During sessions, prevent force stop, clear data and uninstall via Settings | Done (`DISALLOW_APPS_CONTROL`, Device Owner) |
| SR-3 | During sessions, prevent disabling the filter (VPN, Private DNS) | Done |
| SR-4 | During sessions, prevent clock changes, safe mode, Settings factory reset, app installs, extra users and profiles | Done |
| SR-5 | Timing cannot be shortened by wall-clock changes | Done (`SessionClockTest`) |
| SR-6 | Never leave the phone in an unexplained partially restricted state; fail open on corrupt state | Done (`FocusEngineTest`, `FileStateStore`) |
| SR-7 | Never block essential packages | Done |
| SR-8 | Log security-relevant events | Done |
| SR-9 | No secrets in source; release key outside the repository | Done |

## 5. Non-functional requirements

| ID | Requirement | Target | Status |
| --- | --- | --- | --- |
| NFR-1 | Expiry accuracy | ≤ 1 min after the planned end with exact alarms | Designed; checklist 8, 24 |
| NFR-2 | Restore after boot | Within 1 min of unlock | Designed; checklist 16 |
| NFR-3 | DNS filter overhead | Only DNS enters the tunnel; O(labels) matching | Done |
| NFR-4 | Offline operation | No network needed for enforcement | Done |
| NFR-5 | Atomic persistence | State replaced atomically | Done (`AtomicFile`) |
| NFR-6 | Testability | Core logic independent of Android | Done (46 JVM tests) |
| NFR-7 | Build reproducibility | Pinned Flutter version in CI; scripts | Done |

## 6. User stories
- As the owner, I pick YouTube and Instagram and start a 2-hour session so I can study without opening them.
- As the owner, if I restart the phone mid-session, the blocks are still there when it boots.
- As the owner, when the 2 hours end, everything works again without me opening the app.
- As the owner, in a real emergency I can end a session, but not on a whim.
- As the owner, I can remove the app entirely when no session is running.

## 7. Acceptance criteria
The release is accepted when all automated tests pass (done) and checklist items 1–26 in [TESTING.md](TESTING.md#physical-device-checklist) pass on the Pixel 6a (pending).

# Focus Lock

[![CI](https://github.com/hubertnshuti/android-device-policy-blocker/actions/workflows/ci.yml/badge.svg)](https://github.com/hubertnshuti/android-device-policy-blocker/actions/workflows/ci.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
![Platform](https://img.shields.io/badge/platform-Android%2010%2B-3DDC84)
![Flutter](https://img.shields.io/badge/Flutter-3.50-02569B)

**A self-managed Android Device Policy Controller that blocks the apps and websites you choose for a set time, and holds the block through restarts, force stops and Settings.**

Pick apps and websites, choose a duration, start. Until the timer ends, the blocked apps cannot be opened and the blocked sites do not resolve in any app or browser. When the time is up everything is restored automatically. No account, no server, no internet dependency; it runs entirely on the phone.

Built for my own Google Pixel 6a (Android 17). Works on Android 10 and newer.

---

## Why Device Owner

Most blockers use an accessibility service or an overlay. Both can be switched off in Settings in a few seconds, or killed by the system. Focus Lock is instead provisioned as the phone's **Device Owner**, which lets it use Android's enterprise management policies, the same ones companies use for managed phones:

| What you might try mid-session | What happens |
| --- | --- |
| Open a blocked app | Android shows it as paused; it cannot run (`setPackagesSuspended`). |
| Force stop / clear data / uninstall Focus Lock or a blocked app | Not allowed. The Device Owner cannot be uninstalled or cleared, and app controls in Settings are disabled (`DISALLOW_APPS_CONTROL`). |
| Restart the phone | Blocks persist; the remaining time is restored, counting the time the phone was off. |
| Turn off the VPN, change Private DNS | Settings are locked (`DISALLOW_CONFIG_VPN`, `DISALLOW_CONFIG_PRIVATE_DNS`); the filter is an always-on VPN. |
| Change the clock | Locked to network time (`DISALLOW_CONFIG_DATE_TIME`); the timer runs on the monotonic clock anyway. |
| Install another browser or a client app | Installing apps is disabled during a session. |
| Safe mode, guest user, new user, private space | Disabled during a session. |
| Factory reset from Settings | Disabled during a session (recovery mode still works; see [limitations](docs/KNOWN_LIMITATIONS.md)). |

Ending early is possible through an **emergency exit** that requires typing a random 32-character code by hand, with paste disabled: fine in a real emergency, too slow for an impulse.

## Features

- **Timed sessions:** 15 min, 30 min, 1, 2, 3, 6, 12 h or custom (up to 24 h), with a live countdown.
- **App blocking:** any launchable app, including preinstalled ones such as YouTube or Chrome; reusable app groups; search; system/essential/blocked badges.
- **Website blocking:** domains and `*.wildcard` rules, groups, import/export; starter groups for YouTube, Instagram, TikTok, Reddit, X and Facebook. Works in every app and browser, over Wi-Fi and mobile data, IPv4 and IPv6.
- **Overlapping sessions:** adding to a running session can only make it stricter (combined blocks, later end time).
- **Essential apps are never blocked:** phone, emergency, SMS, keyboard, alarms, Settings, home screen, installer, Play services.
- **Self-healing:** state is re-applied on boot, app update, alarm, app open and every minute while filtering; an interrupted change can never leave the phone partly restricted.
- **Diagnostics:** policy check, active restrictions, filter statistics, event log and session history.

## How it works

```mermaid
flowchart LR
    UI["Flutter UI<br/>(Dart)"] -- method channel --> Channel[FocusChannel]
    Channel --> Engine["FocusEngine<br/>(pure Kotlin)"]
    Engine --> Store[(Atomic JSON state)]
    Engine --> Policy["DevicePolicyManager<br/>suspension, restrictions,<br/>always-on VPN"]
    Engine --> Alarm["AlarmManager<br/>expiry on monotonic clock"]
    Engine --> VPN["DnsFilterVpnService<br/>local DNS filter"]
    Boot[Boot / update / shutdown] --> Engine
    Alarm --> Engine
```

The engine persists the intended state first, then makes the device match it. Every trigger runs the same `reconcile`, so crashes, reboots and expired sessions all converge to the right state. Details: [Architecture](docs/ARCHITECTURE.md).

The website filter is a local `VpnService` that routes **only DNS** into the tunnel. Blocked names get `NXDOMAIN`; allowed queries go to your network's normal resolver. Well-known encrypted-DNS resolvers are routed into the tunnel too, so apps fall back to system DNS instead of bypassing the filter. Details: [Website filtering](docs/WEBSITE_FILTERING.md).

## Install and set up

1. Download `focus-lock-v1.0.0-arm64.apk` (Pixel 6a) from [Releases](https://github.com/hubertnshuti/android-device-policy-blocker/releases) and install it.
2. Make it the Device Owner (once, about five minutes, needs a computer with `adb`):
   - Remove every account from the phone (Settings › Passwords & accounts) and any guest, extra user or private space.
   - Turn on USB debugging and connect the phone.
   - Run `scripts/provision.sh focus-lock-v1.0.0-arm64.apk`, or by hand:
     ```sh
     adb shell dpm set-device-owner io.github.hubertnshuti.focuslock/.admin.FocusAdminReceiver
     ```
   - Add your accounts back.
3. Open Focus Lock › **Focus**, choose a duration, apps and websites, and start.

If `adb` reports that accounts or users exist and you cannot remove them, a factory reset is required. Full guide with troubleshooting: [Provisioning](docs/PROVISIONING.md). To remove the app later, use **Settings › Remove Device Owner** when no session is running.

## Build from source

Requirements: Flutter 3.50+, JDK 17+, Android SDK 36.

```sh
scripts/verify_env.sh          # check the toolchain
scripts/build.sh               # analyze, test, build artifacts/app-debug.apk
scripts/build.sh --release     # also artifacts/app-release.apk (needs android/key.properties)
```

Release signing reads `android/key.properties` (git-ignored) or `FOCUSLOCK_*` environment variables in CI. See [Releasing](docs/RELEASING.md).

## Tests

| Suite | Command | Count |
| --- | --- | --- |
| Kotlin unit tests (engine, clock, DNS packets, codec) | `cd android && ./gradlew :app:testDebugUnitTest` | 46 |
| Dart unit and widget tests | `flutter test` | 23 |
| Static analysis | `flutter analyze` (strict casts), `./gradlew :app:lintDebug` | 0 issues / 0 errors |

Device Owner enforcement, reboot recovery and the VPN need a real phone; see the [physical test checklist](docs/TESTING.md#physical-device-checklist).

## Project structure

```
lib/                         Flutter UI (Dart)
  src/domain/                domain rules, durations, models
  src/data/engine_api.dart   method-channel client
  src/state/                 app state
  src/ui/                    pages and widgets
android/app/src/main/kotlin/io/github/hubertnshuti/focuslock/
  core/                      pure Kotlin: engine, session clock, rules, codec
  platform/                  DevicePolicyManager, storage, alarms, receivers, channel
  vpn/                       DNS filter VPN and packet handling
  admin/                     Device Owner receiver
docs/                        architecture, security, provisioning, testing
scripts/                     build, environment and provisioning helpers
```

## Documentation

- [Requirements](docs/REQUIREMENTS.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Security threat model](docs/SECURITY_THREAT_MODEL.md)
- [Provisioning (Pixel 6a, Android 17)](docs/PROVISIONING.md)
- [Website filtering](docs/WEBSITE_FILTERING.md)
- [Timed session engine](docs/TIMED_SESSION_ENGINE.md)
- [Testing](docs/TESTING.md)
- [Recovery guide](docs/RECOVERY.md)
- [Known limitations](docs/KNOWN_LIMITATIONS.md)
- [Releasing](docs/RELEASING.md)

## Author

**Hubert Nshuti** · [@hubertnshuti](https://github.com/hubertnshuti)

Released under the [MIT License](LICENSE).

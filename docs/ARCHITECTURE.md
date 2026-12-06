# Architecture

Focus Lock has two halves: a **Flutter UI** written in Dart, and a **native enforcement engine** written in Kotlin that runs whether or not the UI is open. The UI never calls Android management APIs itself.

## Components

```mermaid
flowchart TB
    subgraph Dart["Flutter UI (lib/)"]
        Pages["Pages: Home, Focus, Apps, Websites, Settings"]
        State[AppState]
        Api["EngineApi (MethodChannelEngineApi)"]
        Pages --> State --> Api
    end
    subgraph Native["Android (android/app/src/main/kotlin)"]
        Channel["platform/FocusChannel"]
        Graph["platform/FocusGraph<br/>single policy thread"]
        subgraph Core["core/ (pure Kotlin, unit tested)"]
            Engine[FocusEngine]
            Clock[SessionClock]
            Rules[DomainRules / DomainMatcher]
            Codec[StateCodec]
        end
        PolicyGW["platform/AndroidPolicyGateway<br/>DevicePolicyManager"]
        Guard[platform/ProtectedPackages]
        Store["platform/FileStateStore<br/>AtomicFile"]
        Alarms["platform/ExpiryAlarms<br/>AlarmManager"]
        Receivers["SystemEventReceiver<br/>SessionAlarmReceiver<br/>FocusAdminReceiver"]
        Filter["vpn/VpnFilterController"]
        Vpn["vpn/DnsFilterVpnService"]
    end
    Api -- "io.github.hubertnshuti.focuslock/engine" --> Channel --> Graph --> Engine
    Engine --> PolicyGW & Store & Alarms & Filter & Guard
    Filter --> Vpn
    Receivers --> Graph
```

| Layer | Responsibility | Depends on Android? |
| --- | --- | --- |
| `core/` | Session timing, merging, reconciliation, domain rules, persistence format | No (JVM unit tests) |
| `platform/` | DevicePolicyManager, storage, alarms, broadcast receivers, method channel | Yes |
| `vpn/` | Packet parsing (pure) and the VpnService | Partly |
| `lib/` | Screens, configuration (groups), state mirroring | Flutter only |

The engine talks to Android only through interfaces in `core/Gateways.kt` (`PolicyGateway`, `FilterGateway`, `AlarmGateway`, `StateStore`, `Clock`, `EventLog`, `PackageGuard`). Unit tests replace them with fakes.

## The reconcile loop

Every entry point does the same thing:

1. Load the persisted `EnforcementState`.
2. If a session exists and its remaining time is zero, finish it (record history).
3. Persist the decision **before** touching the device.
4. Make the device match: suspend/unsuspend packages, start/stop the filter, add/clear restrictions, schedule/cancel the expiry alarm.
5. Persist what was actually applied (`AppliedPolicy`) and a `ReconcileReport`.

Because the intent is saved first and `AppliedPolicy` records exactly what this app changed, any interruption is repaired by the next reconcile, and removal only undoes what Focus Lock itself applied.

Triggers: session start, emergency exit, expiry alarm, `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `ACTION_SHUTDOWN`, app foreground, a 60-second heartbeat while filtering, Device Owner enabled.

## Policy enforcement flow

```mermaid
sequenceDiagram
    participant UI
    participant Engine
    participant Store
    participant DPM as DevicePolicyManager
    participant VPN as DnsFilterVpnService
    participant AM as AlarmManager
    UI->>Engine: startSession(duration, apps, domains)
    Engine->>Engine: validate, drop protected packages, merge with active session
    Engine->>Store: save session (intent)
    Engine->>DPM: auto time on, Private DNS hostname → Automatic
    Engine->>DPM: setPackagesSuspended(apps, true)
    Engine->>DPM: setAlwaysOnVpnPackage(self)
    Engine->>VPN: start(domains)
    Engine->>DPM: addUserRestriction(each session restriction)
    Engine->>AM: setExactAndAllowWhileIdle(ELAPSED_REALTIME_WAKEUP, deadline)
    Engine->>Store: save applied policy + report
    AM-->>Engine: expiry alarm
    Engine->>DPM: clear restrictions, clear always-on VPN
    Engine->>VPN: stop
    Engine->>DPM: setPackagesSuspended(apps, false)
    Engine->>Store: session → history, applied = none
```

Teardown runs in reverse order so the VPN setting can be cleared after its restriction is lifted.

## Session lifecycle

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Active: startSession
    Active --> Active: extend (union of blocks, later end)
    Active --> Active: reboot / process death (reconcile restores)
    Active --> Finished: remaining = 0 (alarm, boot, heartbeat, app open)
    Active --> Finished: emergency exit (typed code)
    Finished --> Idle: blocks released, history recorded
```

## Website filtering flow

```mermaid
flowchart LR
    App -->|DNS query| Resolver[Android resolver]
    Resolver -->|"to 10.111.222.2 / fd66:6f63:7573::2"| Tun[VPN interface]
    Tun --> Filter{DnsPacketFilter}
    Filter -->|blocked| NX[NXDOMAIN reply]
    Filter -->|allowed| Up["Network's own DNS server<br/>(socket outside the VPN)"]
    Filter -->|"not DNS (DoH/DoT to known resolvers)"| Drop[dropped]
    NX --> Tun
    Up --> Tun
```

See [WEBSITE_FILTERING.md](WEBSITE_FILTERING.md).

## Provisioning flow

```mermaid
flowchart TD
    A[Install APK] --> B{Accounts or extra users on phone?}
    B -- yes --> C[Remove accounts, guest, users, private space]
    C --> B
    B -- "can't remove" --> R[Factory reset, skip account during setup, install APK]
    R --> D
    B -- no --> D["adb shell dpm set-device-owner ...FocusAdminReceiver"]
    D --> E[FocusAdminReceiver.onEnabled → reconcile]
    E --> F[Add accounts back]
```

## Recovery flow

```mermaid
flowchart TD
    S[Any trigger] --> L{State file readable?}
    L -- no --> X["Move it aside, reset state,<br/>unsuspend every suspended launcher app,<br/>clear all session restrictions,<br/>clear always-on VPN"]
    L -- yes --> R[reconcile]
    X --> R
    R --> O{Device Owner?}
    O -- no, session active --> W[Report failure in diagnostics]
    O -- yes --> A[Apply desired state, report failures]
```

## Storage schema

All files live in app-private storage (`noBackupFilesDir` for enforcement data). Writes use `AtomicFile`.

`focus_state.json` (owned by the engine, versioned):

| Field | Type | Meaning |
| --- | --- | --- |
| `version` | int | Schema version (1) |
| `session` | object? | `id`, `startedAtWallMs`, `plannedDurationMs`, `packages[]`, `domains[]`, timing anchor: `bootCount`, `anchorElapsedMs`, `anchorWallMs`, `remainingAtAnchorMs` |
| `applied` | object | `packages[]`, `restrictions[]`, `filtering` that this app has actually applied |
| `history` | array | Up to 100 finished sessions with outcome `COMPLETED` or `EMERGENCY_EXIT` |
| `lastReport` | object? | Last reconcile: time, reason, ok, failures |

`filter_domains.txt`: the domains the VPN enforces, so Android can start the always-on VPN at boot before the rest of the app runs.
`events.log`: tab-separated rolling log (300 entries) of security-relevant events.
`config.json`: UI configuration (app groups, website groups, last duration), written by Dart.

A relational database (Room) was deliberately not used: the data is one small document that must be replaced atomically, which `AtomicFile` does with no dependency.

## Security boundaries

- **Trust boundary 1: UI ↔ engine.** The UI can only request start, emergency exit, reconcile and Device Owner removal (refused during a session). It cannot unblock individual items.
- **Trust boundary 2: app ↔ Android.** Enforcement is Android's: suspended packages, user restrictions and always-on VPN are enforced by the system even when Focus Lock is not running.
- **Exported components:** `FocusAdminReceiver` (requires `BIND_DEVICE_ADMIN`), `SystemEventReceiver` (only reacts to protected system broadcasts; the worst a spoofed intent can do is trigger a reconcile). The VPN service requires `BIND_VPN_SERVICE`.
- **No secrets, no network services.** Nothing is sent anywhere except normal DNS queries to the current network's resolver.

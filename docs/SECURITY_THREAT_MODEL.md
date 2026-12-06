# Security threat model

**Asset:** the commitment made when a session starts: the selected apps and sites stay blocked until the timer ends.
**Adversary:** the phone's own owner, in a moment of impulse, with full physical access, the unlock PIN and normal user knowledge. Not a forensic expert, and not malware.
**Goal:** make bypassing **deliberate and slow** rather than impulsive. Android does not let any app make itself impossible to remove by the person holding the phone, and Focus Lock does not pretend to.

Classifications:

- **Prevented:** blocked by a Device Owner policy that Android enforces.
- **Detected and recovered:** possible, but Focus Lock notices and restores enforcement.
- **Partially mitigated:** harder, but some path remains.
- **Not preventable:** no supported Android API can stop it.

| # | Bypass attempt | Classification | How |
| --- | --- | --- | --- |
| T1 | Clear Focus Lock's cache or data | Prevented | Android refuses to clear data of the Device Owner; `DISALLOW_APPS_CONTROL` also disables the buttons. |
| T2 | Clear a blocked app's data | Prevented | `DISALLOW_APPS_CONTROL`. Clearing data would not unsuspend it anyway. |
| T3 | Force stop Focus Lock | Prevented / recovered | `DISALLOW_APPS_CONTROL` during sessions. Even if the process dies, suspension and restrictions are system state; the always-on VPN is restarted by Android. |
| T4 | Uninstall Focus Lock | Prevented | A Device Owner cannot be uninstalled. Removal is only via the in-app button, which is refused during a session. |
| T5 | Disable device administration | Prevented | Settings cannot deactivate a Device Owner; only the app itself can (`clearDeviceOwnerApp`). |
| T6 | Restart the phone | Recovered | Suspension and restrictions persist across reboot. `BOOT_COMPLETED` reconciles and reschedules the alarm; the always-on VPN starts at boot. Time off counts towards the session. |
| T7 | Enter Android Settings | Partially mitigated | Settings stays available (needed for safety). The settings that matter are locked by restrictions T1–T5, T8–T10, T13–T15. |
| T8 | Turn off or change the VPN | Prevented | `DISALLOW_CONFIG_VPN` and always-on VPN. If revoked anyway, `onRevoke` triggers a reconcile. |
| T9 | Set a Private DNS hostname | Prevented | Switched to Automatic at session start; `DISALLOW_CONFIG_PRIVATE_DNS`. |
| T10 | Use another browser | Prevented for DNS-based browsing | The filter covers every app. Installing a new one is blocked (`DISALLOW_INSTALL_APPS`). |
| T11 | Use an alternative DNS provider (in an app) | Partially mitigated | Plain DNS to any server on port 53 to known resolvers is filtered; DoH/DoT/DoQ to well-known resolvers is dropped so apps fall back. Unknown encrypted-DNS endpoints are not covered. |
| T12 | Install another app (browser, VPN, alternative client) | Prevented during a session | `DISALLOW_INSTALL_APPS`, `DISALLOW_INSTALL_UNKNOWN_SOURCES`. An app installed **before** the session that tunnels traffic itself is a residual risk; see T21. |
| T13 | Change the device time | Prevented | `DISALLOW_CONFIG_DATE_TIME` and automatic network time. The timer uses `elapsedRealtime` within a boot, so time changes cannot shorten it; across reboots a clock moved backwards grants no extra time. |
| T14 | Safe mode | Prevented | `DISALLOW_SAFE_BOOT`. |
| T15 | Factory reset from Settings | Prevented | `DISALLOW_FACTORY_RESET` during a session. |
| T16 | Factory reset from recovery mode | Not preventable | Recovery-mode wipe is outside Android's policy APIs. It erases the phone, which is a deliberate, costly act. Factory Reset Protection then asks for the Google account. |
| T17 | Flash or unlock the bootloader | Not preventable | Outside the OS. Wipes data. |
| T18 | Disable background execution / battery optimisation | Recovered | Enforcement does not depend on Focus Lock running: suspension and restrictions are held by Android; the VPN is system-bound; the expiry alarm and boot receiver re-run reconcile. |
| T19 | Guest user, new user, private space, work profile | Prevented | `DISALLOW_ADD_USER`, `DISALLOW_USER_SWITCH`, `DISALLOW_ADD_PRIVATE_PROFILE` (Android 15+), `DISALLOW_ADD_MANAGED_PROFILE`. |
| T20 | Change network (Wi-Fi ↔ mobile data) | Prevented | The filter follows the default network and keeps filtering. |
| T21 | Use a website by IP address, a proxy, or a pre-installed VPN/Tor app | Not preventable by DNS filtering | Documented in [Known limitations](KNOWN_LIMITATIONS.md). Blocking the VPN app itself in the session removes most of this risk. |
| T22 | ADB from a computer | Partially mitigated | Requires a computer and USB debugging. ADB cannot uninstall or clear the Device Owner, and `pm unsuspend` cannot undo a Device Owner's suspension. USB debugging is left available on purpose as a recovery path. |
| T23 | Emergency exit | By design | Requires typing a random 32-character code with paste disabled. It is logged and recorded in history. |
| T24 | Tamper with the state file | Prevented | App-private storage, no root. If it becomes unreadable, Focus Lock fails **open** (releases everything) rather than leaving the phone partly restricted. |

## Fake security this project avoids

- Hiding the Settings app or overlaying it: Settings is never blocked, the dangerous options inside it are disabled by policy.
- Accessibility services: not used at all.
- Claims of blocking all traffic to a site: the website filter is DNS-based and documented as such.

## The administrator trade-off

The owner of the phone is also the administrator. Full control and self-binding pull in opposite directions; Focus Lock resolves this with time:

- **Outside a session** you have full control: edit groups, remove Device Owner, uninstall.
- **During a session** you cannot weaken it: you can only add blocks or extend it. Removal of Device Owner is refused.
- The only early exit is slow and deliberate (T23).

No second person, password holder or online service is involved.

## Reporting a security problem

See [SECURITY.md](../SECURITY.md).

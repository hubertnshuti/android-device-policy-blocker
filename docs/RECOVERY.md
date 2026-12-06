# Device recovery guide

Focus Lock is built so the phone can always be recovered. In order of preference:

## 1. Wait
A session ends on its own at the time shown on the Home screen, even if the app is closed or the phone was restarted.

## 2. Emergency exit
Home › **Emergency exit** › type the 32-character code shown. Everything is released immediately.

## 3. Something looks stuck after a session
- Open Focus Lock. Opening it runs a policy check that removes leftovers.
- Settings › **Check policies now**, then read the result and the **Event log**.
- An app still paused after the session: it will be unpaused by the next check. If it persists, Settings › Remove Device Owner releases every app this owner suspended.

## 4. The app will not open
Restart the phone. The boot receiver reconciles state without the UI. If the session time has passed, blocks are lifted at boot.

## 5. Corrupted state
If Focus Lock cannot read its saved state, it moves the file aside (`focus_state.corrupt-<time>.json`), releases every suspended app and all restrictions, and logs a warning. The phone is never left partly restricted.

## 6. Remove Focus Lock completely
Outside a session: Settings › **Remove Device Owner**, then uninstall from the launcher or `adb uninstall io.github.hubertnshuti.focuslock`.

## 7. Last resort
Factory reset from recovery mode (power off, hold Power + Volume down, choose *Recovery mode* › *Wipe data/factory reset*). This erases the phone; your Google account is needed afterwards (Factory Reset Protection).

## Updating the app
Install the newer APK over the old one (same signing key). The update receiver re-applies any running session; sessions survive updates. An APK signed with a different key cannot update a Device Owner; remove Device Owner first.

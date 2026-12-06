# Device Owner provisioning (Google Pixel 6a, Android 17)

Focus Lock can only block apps after it becomes the phone's **Device Owner**. Android allows this only from a computer over ADB (or during setup of a freshly reset phone), never from the app itself.

> **Factory reset notice.** `dpm set-device-owner` only works when the phone has **no accounts** and **only one user**. Removing accounts and re-adding them afterwards is usually enough. If an account or user cannot be removed, a factory reset is the only option. Back up first.

## Prerequisites

- A computer (Windows, macOS or Linux) with [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) (`adb`).
- A USB cable.
- The Focus Lock APK (`focus-lock-v1.0.0-arm64.apk` for the Pixel 6a).

## Steps

1. **Install Focus Lock.** Copy the APK to the phone and open it (allow installing from your browser or Files when asked), or `adb install focus-lock-v1.0.0-arm64.apk` after step 3.
2. **Remove accounts and extra users.**
   - Settings › Passwords, passkeys & accounts › remove every account (Google, WhatsApp, work, etc.).
   - Settings › System › Users › remove guest and any other user.
   - If you created a **private space**, delete it (Settings › Security & privacy › Private space).
3. **Enable USB debugging.** Settings › About phone › tap **Build number** seven times. Then Settings › System › Developer options › **USB debugging** on. Connect the cable and accept the "Allow USB debugging?" prompt.
4. **Check the connection:**
   ```sh
   adb devices
   ```
   The phone must be listed as `device`.
5. **Make Focus Lock the Device Owner:**
   ```sh
   adb shell dpm set-device-owner io.github.hubertnshuti.focuslock/.admin.FocusAdminReceiver
   ```
   Expected output starts with `Success: Device owner set to package ...`.

   Or run the helper, which also checks accounts and users first:
   ```sh
   scripts/provision.sh focus-lock-v1.0.0-arm64.apk
   ```
6. **Verify:**
   ```sh
   adb shell dumpsys device_policy | grep -A3 "Device Owner"
   ```
   It should name `io.github.hubertnshuti.focuslock`. The app's Home screen will show **Device Owner: Active**.
7. **Add your accounts back** and turn USB debugging off.

## Troubleshooting

| Message | Fix |
| --- | --- |
| `Not allowed to set the device owner because there are already some accounts on the device` | An account remains. Check every app that adds accounts (Settings › Passwords & accounts). If one cannot be removed, factory reset (below). |
| `Not allowed to set the device owner because there are already several users on the device` | Remove guest/other users and the private space. |
| `Trying to set the device owner, but device owner is already set` | Another app is Device Owner. Remove it from that app, or factory reset. |
| `Unknown admin: ComponentInfo{...}` | Focus Lock is not installed, or the package name was mistyped. |
| `java.lang.SecurityException ... not allowed to set device owner` after the phone was set up long ago | Some builds refuse once setup is "complete" and accounts were ever present; use the factory reset path. |
| `adb: no devices/emulators found` | Re-plug, accept the USB debugging prompt, try another cable or port. |

### Factory reset path

1. Settings › System › Reset options › Erase all data.
2. During setup, **skip** adding a Google account (choose "Skip" / "Set up offline"). Connect to Wi-Fi if needed.
3. Install Focus Lock, enable USB debugging, run step 5.
4. Add your Google account and restore your data.

## Removing Device Owner

In Focus Lock: **Settings › Remove Device Owner** (only when no session is running). This releases every block, clears all restrictions and gives up Device Owner. The app can then be uninstalled normally.

## Alternative provisioning methods considered

- **QR-code / NFC provisioning during setup** creates a fully managed device and needs the APK hosted at a download URL with a checksum. It works but adds hosting and a forced reset; ADB is simpler for one personal phone.
- **Profile Owner (work profile)** can only restrict apps inside the work profile, not the personal apps you want to block.
- **Root** is not used and not needed.

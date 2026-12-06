#!/usr/bin/env bash
# Installs Focus Lock on a USB-connected phone and makes it the Device Owner.
#   scripts/provision.sh path/to/focus-lock.apk
# Requirements: USB debugging on, no accounts and no other users on the phone (see docs/PROVISIONING.md).
set -euo pipefail

APK="${1:-}"
ADMIN="io.github.hubertnshuti.focuslock/.admin.FocusAdminReceiver"
PKG="io.github.hubertnshuti.focuslock"

command -v adb >/dev/null || { echo "adb not found. Install Android platform-tools first."; exit 1; }

devices=$(adb devices | awk 'NR>1 && $2=="device"' | wc -l)
[ "$devices" -eq 1 ] || { echo "Connect exactly one phone with USB debugging allowed (found $devices)."; exit 1; }

echo "Phone: $(adb shell getprop ro.product.model | tr -d '\r'), Android $(adb shell getprop ro.build.version.release | tr -d '\r')"

if [ -n "$APK" ]; then
  echo "Installing $APK"
  adb install -r "$APK"
fi
adb shell pm path "$PKG" >/dev/null || { echo "Focus Lock is not installed. Pass the APK path."; exit 1; }

accounts=$(adb shell dumpsys account 2>/dev/null | grep -c "Account {" || true)
users=$(adb shell pm list users 2>/dev/null | grep -c "UserInfo{" || true)
if [ "$accounts" -gt 0 ] || [ "$users" -gt 1 ]; then
  echo "The phone still has $accounts account(s) and $users user(s)."
  echo "Remove all accounts (Settings > Passwords & accounts) and any other user, guest or private space, then run this again."
  exit 1
fi

echo "Setting Device Owner"
adb shell dpm set-device-owner "$ADMIN"

if adb shell dumpsys device_policy | grep -q "$PKG"; then
  echo "Done. Focus Lock is the Device Owner. Add your accounts back and turn off USB debugging."
else
  echo "Device Owner was not confirmed. See docs/PROVISIONING.md > Troubleshooting."
  exit 1
fi

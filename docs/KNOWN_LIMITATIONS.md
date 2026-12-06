# Known limitations

These are limits of Android's supported APIs or of DNS filtering, not bugs.

## Device Owner
- **Provisioning needs a phone with no accounts and a single user.** Accounts can usually be removed and re-added; if not, a factory reset is needed. There is no supported way for an installed app to make itself Device Owner.
- **Removing Device Owner** is done from inside the app (Settings › Remove Device Owner, outside a session). After that the app is a normal app and can be uninstalled.
- **Recovery-mode factory reset and bootloader flashing** cannot be prevented by any app.
- **Some packages cannot be suspended.** Android refuses to suspend the Device Owner itself, active device admins, the default launcher, dialer, input method and some system components. Focus Lock never tries for its own essential list and reports any refusal.
- **Restrictions apply to the whole phone during a session**: you cannot install or update apps, change the date/time, VPN or Private DNS settings, or add users until it ends.
- **Private DNS:** if you used a Private DNS hostname, it is switched to Automatic at the first session and is not switched back automatically. Set it again in Settings after the session.

## Website filtering (DNS based)
- Blocks **name lookups**. A site reached by raw IP address, through a proxy, through a VPN or Tor app already installed, or through an app's own encrypted DNS to an unknown provider is not blocked.
- Encrypted-DNS (DoH/DoT/DoQ) to well-known public resolvers (Google, Cloudflare, Quad9, OpenDNS, AdGuard, NextDNS, Control D, CleanBrowsing, Mullvad) is dropped so apps fall back to system DNS. Other providers are not covered.
- Already-open connections and app caches may keep working for a short time after a session starts (until the app looks the name up again). Blocking the app as well as its domains avoids this.
- Only one VPN can run at a time on Android. During a session Focus Lock is that VPN.
- Blocking shared infrastructure blocks more than one site: for example `googlevideo.com` stops all YouTube video, including embeds on other sites.

## Timing
- Within one boot the timer cannot be affected by the clock. Across a reboot, the time the phone was off is measured with the wall clock, which is locked to network time during sessions. If the phone boots without network and its hardware clock is wrong, the session may end early or late by that error; a clock moved backwards never shortens a session.
- If Android withholds exact alarms, expiry can be delayed by a few minutes; the session is still ended at the next reconcile (heartbeat, app open or boot). Diagnostics show whether exact alarms are available.

## Testing
- Device Owner enforcement, reboot behaviour and the VPN have not been run on a physical Pixel 6a or on Android 17 by the author's tooling; they are covered by unit tests with fakes and by the [physical checklist](TESTING.md#physical-device-checklist).

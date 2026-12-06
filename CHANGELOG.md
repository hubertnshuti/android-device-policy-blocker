# Changelog

## v1.0.0 (2026-12-06)

First release.

- Device Owner based app blocking with package suspension.
- Local DNS website filter (always-on VPN, IPv4 and IPv6, encrypted-DNS fallback blocking).
- Timed sessions from 1 minute to 24 hours that survive reboots, process death and clock changes.
- Session restrictions: app controls, VPN, Private DNS, date and time, safe mode, Settings factory reset, app installs, extra users and profiles.
- Essential app protection, overlapping sessions, emergency exit with typed code.
- Flutter UI: Home, Focus, Apps, Websites, Settings with diagnostics, history and event log.
- CI, signed release, provisioning and build scripts. 69 automated tests.

**Install:** download `focus-lock-v1.0.0-arm64.apk` (Pixel 6a and other 64-bit ARM phones) or `focus-lock-v1.0.0.apk` (all devices), then follow [docs/PROVISIONING.md](docs/PROVISIONING.md).

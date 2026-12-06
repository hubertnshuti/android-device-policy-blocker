# Website filtering design

## Approach

A local VPN (`VpnService`) that carries **only DNS**:

- Interface addresses `10.111.222.1/32` and `fd66:6f63:7573::1/128`.
- DNS servers `10.111.222.2` and `fd66:6f63:7573::2`, both routed into the tunnel.
- Routes for well-known public resolvers that offer encrypted DNS (Google, Cloudflare, Quad9, OpenDNS, AdGuard, NextDNS, Control D, CleanBrowsing, Mullvad), IPv4 and IPv6.
- Focus Lock's own app is excluded from the VPN, so its forwarding socket uses the real network.

All other traffic does not enter the tunnel, so the filter cannot slow down or break normal browsing, and nothing is proxied.

## Per packet (`DnsPacketFilter`)

| Packet | Action |
| --- | --- |
| UDP to port 53, name matches a rule | Reply `NXDOMAIN` (QR, RD, RA set; question echoed; OPT dropped) with correct IP/UDP checksums |
| UDP to port 53, allowed | Forward to the current network's DNS servers (from `LinkProperties`), falling back to Quad9; reply relayed back |
| Anything else (TCP 443/853 to resolvers, QUIC, fragments) | Dropped, so apps fall back to the system resolver |

Plain DNS that apps send to hardcoded public resolvers (for example `8.8.8.8:53`) is therefore filtered too.

## Rules

- `example.com` blocks the domain and all subdomains.
- `*.example.com` blocks subdomains only.
- Matching walks label suffixes against hash sets: O(number of labels) per query.
- The same normalisation runs in Dart (input validation) and Kotlin (enforcement), with tests on both sides.

## Hardening against bypass

| Bypass | Mitigation |
| --- | --- |
| Turn VPN off | Always-on VPN set by Device Owner; `DISALLOW_CONFIG_VPN` during sessions |
| Private DNS hostname | Switched to Automatic; `DISALLOW_CONFIG_PRIVATE_DNS`. In Automatic mode the system's DoT probe to the virtual resolver fails and it uses plain DNS |
| Browser "secure DNS" | Not upgraded automatically because the VPN resolver is not a known DoH provider; DoH to known providers is dropped |
| Another browser | Filtering is system-wide; installs are blocked during sessions |
| Network change | Forwarding always uses the current default network |
| VPN process killed | Android restarts an always-on VPN; heartbeat and boot reconcile also restart it |

## Not covered (by design of DNS filtering)

Raw IP connections, proxies, other VPN/Tor apps already installed, apps with built-in encrypted DNS to unknown providers. Blocking a stronger set would need a full packet-forwarding VPN (user-space TCP/IP stack such as tun2socks) with SNI inspection. That would carry all traffic through the app, cost battery, and risk breaking connectivity, so it was not chosen. See [Known limitations](KNOWN_LIMITATIONS.md).

## Status reporting

The app shows filter state (`RUNNING`, `STOPPED`, `NEEDS_PERMISSION`, `FAILED`), the last error, and counters of lookups and blocked lookups.

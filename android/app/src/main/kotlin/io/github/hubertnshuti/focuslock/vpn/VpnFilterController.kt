package io.github.hubertnshuti.focuslock.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.util.Log
import io.github.hubertnshuti.focuslock.core.FilterGateway

/** Starts, updates and stops [DnsFilterVpnService] for the engine. */
class VpnFilterController(private val context: Context) : FilterGateway {

    override fun start(domains: Set<String>): Boolean {
        FilterConfig.save(context, domains)
        DnsFilterVpnService.current()?.let { service ->
            service.updateDomains(domains)
            if (DnsFilterVpnService.isRunning) return true
        }
        if (VpnService.prepare(context) != null) {
            Log.w("FocusLockVpn", "VPN permission missing; open the app to grant it")
            return false
        }
        return try {
            context.startService(Intent(context, DnsFilterVpnService::class.java).setAction(DnsFilterVpnService.ACTION_START))
            true
        } catch (e: IllegalStateException) {
            // Background start refused. As an always-on VPN, Android starts the service itself.
            Log.w("FocusLockVpn", "Service start deferred to always-on VPN: ${e.message}")
            true
        }
    }

    override fun stop() {
        FilterConfig.save(context, emptySet())
        // The service lives in this process, so stop it directly; no background-start limits apply.
        DnsFilterVpnService.current()?.stopFiltering()
    }
}

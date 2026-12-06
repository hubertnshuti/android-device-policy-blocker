package io.github.hubertnshuti.focuslock.platform

import android.app.Activity
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.github.hubertnshuti.focuslock.core.ReconcileReport
import io.github.hubertnshuti.focuslock.core.SessionRequest
import io.github.hubertnshuti.focuslock.core.StartResult
import io.github.hubertnshuti.focuslock.vpn.DnsFilterVpnService
import io.flutter.plugin.common.BinaryMessenger
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel

/**
 * The only bridge between the Flutter UI and the enforcement engine. The UI never calls
 * DevicePolicyManager itself; every request goes through the engine on the policy thread.
 */
class FocusChannel(private val activity: Activity, messenger: BinaryMessenger) : MethodChannel.MethodCallHandler {

    companion object {
        const val NAME = "io.github.hubertnshuti.focuslock/engine"
        const val VPN_CONSENT_REQUEST = 4201
        const val PROVISION_COMMAND =
            "adb shell dpm set-device-owner io.github.hubertnshuti.focuslock/.admin.FocusAdminReceiver"
    }

    private val channel = MethodChannel(messenger, NAME).also { it.setMethodCallHandler(this) }
    private val main = Handler(Looper.getMainLooper())
    private var pendingConsent: MethodChannel.Result? = null

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "status" -> work(result) { status(it) }
            "apps" -> work(result) { AppCatalog(activity, it.guard, it.policy).list() }
            "reconcile" -> work(result) { reportMap(it.engine.reconcile("app opened")) }
            "startSession" -> {
                val minutes = (call.argument<Number>("minutes") ?: 0).toLong()
                val packages = call.argument<List<String>>("packages").orEmpty().toSet()
                val domains = call.argument<List<String>>("domains").orEmpty().toSet()
                work(result) { startSession(it, minutes, packages, domains) }
            }
            "emergencyEnd" -> work(result) { reportMap(it.engine.emergencyEnd()) }
            "events" -> work(result) { c ->
                c.log.entries().reversed().map { mapOf("atMs" to it.atMs, "level" to it.level, "message" to it.message) }
            }
            "history" -> work(result) { c ->
                c.engine.state().history.map {
                    mapOf(
                        "id" to it.id, "startedAtMs" to it.startedAtWallMs, "endedAtMs" to it.endedAtWallMs,
                        "plannedDurationMs" to it.plannedDurationMs, "packageCount" to it.packageCount,
                        "domainCount" to it.domainCount, "outcome" to it.outcome.name,
                    )
                }
            }
            "loadConfig" -> work(result) { it.config.load() }
            "saveConfig" -> {
                val json = call.argument<String>("json") ?: return result.error("ARG", "json missing", null)
                work(result) { it.config.save(json); true }
            }
            "requestVpnConsent" -> requestVpnConsent(result)
            "removeDeviceOwner" -> work(result) { removeDeviceOwner(it) }
            else -> result.notImplemented()
        }
    }

    private fun <T> work(result: MethodChannel.Result, block: (FocusGraph.Components) -> T) {
        FocusGraph.submit(activity, block) { outcome ->
            main.post {
                outcome.fold(
                    onSuccess = { result.success(it) },
                    onFailure = { result.error("ENGINE", it.message ?: it.javaClass.simpleName, null) },
                )
            }
        }
    }

    private fun status(c: FocusGraph.Components): Map<String, Any?> {
        val state = c.engine.state()
        val session = state.session
        return mapOf(
            "deviceOwner" to c.policy.isDeviceOwner,
            "sdkInt" to Build.VERSION.SDK_INT,
            "provisionCommand" to PROVISION_COMMAND,
            "session" to session?.let {
                mapOf(
                    "id" to it.id,
                    "startedAtMs" to it.startedAtWallMs,
                    "plannedDurationMs" to it.plannedDurationMs,
                    "remainingMs" to c.engine.remainingMs(),
                    "packages" to it.packages.toList(),
                    "domains" to it.domains.toList(),
                )
            },
            "filter" to mapOf(
                "state" to DnsFilterVpnService.state.name,
                "error" to DnsFilterVpnService.lastError,
                "queries" to DnsFilterVpnService.queries.get(),
                "blocked" to DnsFilterVpnService.blocked.get(),
                "permission" to (VpnService.prepare(activity) == null),
            ),
            "restrictions" to c.policy.activeRestrictions().map { SessionRestrictions.label(it) },
            "exactAlarms" to c.alarms.canScheduleExact(),
            "lastReport" to state.lastReport?.let { reportMap(it) },
        )
    }

    private fun startSession(c: FocusGraph.Components, minutes: Long, packages: Set<String>, domains: Set<String>): Map<String, Any?> =
        when (val r = c.engine.startSession(SessionRequest(minutes * 60_000L, packages, domains))) {
            is StartResult.Rejected -> mapOf("ok" to false, "message" to r.reason)
            is StartResult.Started -> mapOf(
                "ok" to true,
                "message" to if (r.report.ok) "Session started" else "Session started with problems",
                "skipped" to r.skippedPackages,
                "failures" to r.report.failures,
            )
        }

    private fun removeDeviceOwner(c: FocusGraph.Components): Map<String, Any?> {
        if (c.engine.state().session != null && c.engine.remainingMs() > 0) {
            return mapOf("ok" to false, "message" to "Wait until the session ends.")
        }
        if (!c.policy.isDeviceOwner) return mapOf("ok" to false, "message" to "Focus Lock is not the Device Owner.")
        c.engine.reconcile("before removing device owner")
        c.policy.releaseEverything()
        c.policy.clearDeviceOwner()
        c.log.warn("Device Owner removed by the user")
        return mapOf("ok" to true, "message" to "Device Owner removed. You can now uninstall Focus Lock normally.")
    }

    private fun reportMap(r: ReconcileReport) = mapOf(
        "atMs" to r.atWallMs, "reason" to r.reason, "ok" to r.ok, "failures" to r.failures,
    )

    private fun requestVpnConsent(result: MethodChannel.Result) {
        val intent = VpnService.prepare(activity) ?: return result.success(true)
        pendingConsent = result
        activity.startActivityForResult(intent, VPN_CONSENT_REQUEST)
    }

    fun onActivityResult(requestCode: Int, resultCode: Int): Boolean {
        if (requestCode != VPN_CONSENT_REQUEST) return false
        val granted = resultCode == Activity.RESULT_OK
        pendingConsent?.success(granted)
        pendingConsent = null
        if (granted) FocusGraph.reconcileAsync(activity, "VPN permission granted")
        return true
    }

    fun dispose() = channel.setMethodCallHandler(null)
}

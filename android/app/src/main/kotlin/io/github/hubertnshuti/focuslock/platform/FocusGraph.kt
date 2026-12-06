package io.github.hubertnshuti.focuslock.platform

import android.content.Context
import io.github.hubertnshuti.focuslock.core.FocusEngine
import io.github.hubertnshuti.focuslock.vpn.DnsFilterVpnService
import io.github.hubertnshuti.focuslock.vpn.VpnFilterController
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** Builds the object graph once per process. All policy work runs on one background thread. */
object FocusGraph {

    class Components(
        val engine: FocusEngine,
        val policy: AndroidPolicyGateway,
        val store: FileStateStore,
        val guard: ProtectedPackages,
        val alarms: ExpiryAlarms,
        val log: FileEventLog,
        val config: ConfigStore,
    )

    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "focuslock-policy") }
    @Volatile private var components: Components? = null

    fun get(context: Context): Components = components ?: synchronized(this) {
        components ?: create(context.applicationContext).also { components = it }
    }

    fun log(context: Context): FileEventLog = get(context).log

    private fun create(app: Context): Components {
        val log = FileEventLog(app)
        val store = FileStateStore(app, log)
        val policy = AndroidPolicyGateway(app, log)
        val guard = ProtectedPackages(app)
        val alarms = ExpiryAlarms(app)
        val engine = FocusEngine(
            store = store,
            clock = SystemClockSource(app),
            policy = policy,
            filter = VpnFilterController(app),
            alarms = alarms,
            log = log,
            guard = guard,
            sessionRestrictions = SessionRestrictions.keys,
        )
        DnsFilterVpnService.heartbeat = {
            val c = components
            if (c != null && (c.engine.remainingMs() == 0L || DnsFilterVpnService.state != DnsFilterVpnService.State.RUNNING)) {
                reconcileAsync(app, "filter heartbeat")
            }
        }
        return Components(engine, policy, store, guard, alarms, log, ConfigStore(app))
    }

    /** Runs [block] on the policy thread. */
    fun <T> submit(context: Context, block: (Components) -> T, done: (Result<T>) -> Unit) {
        val c = get(context)
        worker.execute { done(runCatching { block(c) }) }
    }

    fun reconcileAsync(context: Context, reason: String, done: (() -> Unit)? = null) {
        submit(context, { c ->
            c.engine.state() // loading detects corruption before reconciling
            if (c.store.takeCorruptionFlag()) {
                val released = c.policy.releaseEverything()
                c.log.warn("Recovered from unreadable state: released $released apps and all restrictions")
            }
            c.engine.reconcile(reason)
        }) { result ->
            result.exceptionOrNull()?.let { get(context).log.warn("Reconcile failed ($reason): ${it.message}") }
            done?.invoke()
        }
    }
}

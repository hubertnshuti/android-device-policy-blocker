package io.github.hubertnshuti.focuslock.vpn

import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import io.github.hubertnshuti.focuslock.core.DomainMatcher
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Local DNS filter. Nothing leaves the phone except ordinary DNS queries to the resolver of the
 * network the phone is already on.
 *
 * Only DNS is routed into the tunnel: the virtual resolver addresses, plus well-known public
 * DNS-over-HTTPS / DNS-over-TLS resolvers so apps cannot quietly bypass the filter with them.
 * All other traffic keeps using the normal network, so the filter cannot slow down or break it.
 *
 * Device Owner makes this an always-on VPN, so Android starts it at boot and restarts it if it
 * dies; `DISALLOW_CONFIG_VPN` stops it from being switched off during a session.
 */
class DnsFilterVpnService : VpnService() {

    enum class State { STOPPED, RUNNING, NEEDS_PERMISSION, FAILED }

    companion object {
        private const val TAG = "FocusLockVpn"
        const val ACTION_START = "io.github.hubertnshuti.focuslock.vpn.START"
        const val ACTION_STOP = "io.github.hubertnshuti.focuslock.vpn.STOP"

        const val TUN_V4 = "10.111.222.1"
        const val DNS_V4 = "10.111.222.2"
        const val TUN_V6 = "fd66:6f63:7573::1"
        const val DNS_V6 = "fd66:6f63:7573::2"
        private const val MTU = 1500
        private const val UPSTREAM_TIMEOUT_MS = 4_000
        private val FALLBACK_RESOLVERS = listOf("9.9.9.9", "149.112.112.112")

        /** Public resolvers that offer encrypted DNS. Routed into the tunnel: plain DNS to them is
         *  filtered, anything else (DoH/DoT/DoQ) is dropped so apps fall back to the system resolver. */
        val ENCRYPTED_DNS_RESOLVERS = listOf(
            "8.8.8.8", "8.8.4.4", "2001:4860:4860::8888", "2001:4860:4860::8844",
            "1.1.1.1", "1.0.0.1", "1.1.1.2", "1.0.0.2", "1.1.1.3", "1.0.0.3",
            "2606:4700:4700::1111", "2606:4700:4700::1001",
            "9.9.9.9", "149.112.112.112", "9.9.9.11", "149.112.112.11", "2620:fe::fe", "2620:fe::9",
            "208.67.222.222", "208.67.220.220", "2620:119:35::35", "2620:119:53::53",
            "94.140.14.14", "94.140.15.15", "2a10:50c0::ad1:ff", "2a10:50c0::ad2:ff",
            "45.90.28.0/24", "45.90.30.0/24", "76.76.2.0/24", "76.76.10.0/24",
            "185.228.168.9", "185.228.169.9", "194.242.2.2", "194.242.2.3",
        )

        @Volatile var state: State = State.STOPPED
            private set
        @Volatile var lastError: String? = null
            private set
        val queries = AtomicLong()
        val blocked = AtomicLong()

        @Volatile private var instance: DnsFilterVpnService? = null
        val isRunning: Boolean get() = instance?.tunnel != null

        /** Called about once a minute while filtering runs, so the app can check for expiry. */
        @Volatile var heartbeat: (() -> Unit)? = null

        internal fun current(): DnsFilterVpnService? = instance
    }

    @Volatile private var tunnel: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var resolverPool: ExecutorService? = null
    private var ticker: ScheduledExecutorService? = null
    private val filter = DnsPacketFilter(DomainMatcher(emptyList()))
    private val writeLock = Any()

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        // Started by us (ACTION_START), by Android for always-on (SERVICE_INTERFACE), or restarted.
        val domains = FilterConfig.load(this)
        if (domains.isEmpty()) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        updateDomains(domains)
        if (tunnel == null) establish()
        return START_STICKY
    }

    fun stopFiltering() {
        shutdown()
        stopSelf()
    }

    fun updateDomains(domains: Set<String>) {
        filter.matcher = DomainMatcher(domains)
    }

    private fun establish() {
        if (prepare(this) != null) {
            state = State.NEEDS_PERMISSION
            lastError = "Android has not granted VPN permission to Focus Lock"
            Log.w(TAG, lastError!!)
            return
        }
        try {
            val builder = Builder()
                .setSession("Focus Lock website filter")
                .setMtu(MTU)
                .setBlocking(true)
                .addAddress(TUN_V4, 32)
                .addAddress(TUN_V6, 128)
                .addDnsServer(DNS_V4)
                .addDnsServer(DNS_V6)
                .addRoute(DNS_V4, 32)
                .addRoute(DNS_V6, 128)
                .addDisallowedApplication(packageName) // our own resolver traffic uses the real network
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
            for (entry in ENCRYPTED_DNS_RESOLVERS) {
                val address = entry.substringBefore('/')
                val prefix = entry.substringAfter('/', if (address.contains(':')) "128" else "32").toInt()
                builder.addRoute(address, prefix)
            }
            val fd = builder.establish() ?: run {
                state = State.NEEDS_PERMISSION
                lastError = "VPN could not be established (permission revoked?)"
                return
            }
            tunnel = fd
            resolverPool = Executors.newFixedThreadPool(8)
            ticker = Executors.newSingleThreadScheduledExecutor().also {
                it.scheduleWithFixedDelay({ runCatching { heartbeat?.invoke() } }, 60, 60, TimeUnit.SECONDS)
            }
            reader = Thread({ readLoop(fd) }, "focuslock-dns").also { it.start() }
            state = State.RUNNING
            lastError = null
            Log.i(TAG, "Filter running")
        } catch (e: Exception) {
            state = State.FAILED
            lastError = "Filter failed to start: ${e.message}"
            Log.e(TAG, "establish failed", e)
            shutdown(keepState = true)
        }
    }

    private fun readLoop(fd: ParcelFileDescriptor) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buffer = ByteArray(32_767)
        try {
            while (!Thread.currentThread().isInterrupted) {
                val length = input.read(buffer)
                if (length < 0) break
                if (length == 0) continue
                when (val decision = filter.decide(buffer, length)) {
                    is FilterDecision.Drop -> Unit
                    is FilterDecision.Block -> {
                        queries.incrementAndGet()
                        blocked.incrementAndGet()
                        write(output, decision.packet)
                    }
                    is FilterDecision.Forward -> {
                        queries.incrementAndGet()
                        resolverPool?.execute { forward(output, decision) }
                    }
                }
            }
        } catch (e: IOException) {
            if (tunnel != null) Log.w(TAG, "Tunnel read stopped: ${e.message}")
        }
    }

    private fun forward(output: FileOutputStream, decision: FilterDecision.Forward) {
        val network = underlyingNetwork()
        for (resolver in upstreamResolvers(network)) {
            try {
                DatagramSocket().use { socket ->
                    protect(socket)
                    network?.bindSocket(socket)
                    socket.soTimeout = UPSTREAM_TIMEOUT_MS
                    val query = decision.request.payload
                    socket.send(DatagramPacket(query, query.size, resolver, DnsPacketFilter.DNS_PORT))
                    val buffer = ByteArray(4096)
                    val response = DatagramPacket(buffer, buffer.size)
                    socket.receive(response)
                    write(output, filter.replyPacket(decision.request, buffer.copyOf(response.length)))
                }
                return
            } catch (e: Exception) {
                Log.d(TAG, "Resolver $resolver failed: ${e.message}")
            }
        }
    }

    private fun write(output: FileOutputStream, packet: ByteArray) {
        synchronized(writeLock) {
            try {
                output.write(packet)
            } catch (e: IOException) {
                Log.w(TAG, "Tunnel write failed: ${e.message}")
            }
        }
    }

    /** The real network. This app is excluded from its own VPN, so its default network is it. */
    private fun underlyingNetwork(): Network? =
        getSystemService(ConnectivityManager::class.java)?.activeNetwork

    private fun upstreamResolvers(network: Network?): List<InetAddress> {
        val ours = setOf(DNS_V4, DNS_V6, TUN_V4, TUN_V6).map { InetAddress.getByName(it) }.toSet()
        val fromNetwork = network
            ?.let { getSystemService(ConnectivityManager::class.java)?.getLinkProperties(it) }
            ?.dnsServers
            .orEmpty()
            .filterNot { it in ours }
        return fromNetwork.ifEmpty { FALLBACK_RESOLVERS.map { InetAddress.getByName(it) } }
    }

    private fun shutdown(keepState: Boolean = false) {
        ticker?.shutdownNow(); ticker = null
        resolverPool?.shutdownNow(); resolverPool = null
        val fd = tunnel
        tunnel = null
        reader?.interrupt(); reader = null
        try {
            fd?.close()
        } catch (_: IOException) {
        }
        if (!keepState) state = State.STOPPED
    }

    override fun onRevoke() {
        Log.w(TAG, "VPN revoked by the system or user")
        lastError = "The VPN was turned off from outside the app"
        shutdown(keepState = true)
        state = State.FAILED
        super.onRevoke()
        runCatching { heartbeat?.invoke() }
    }

    override fun onDestroy() {
        shutdown()
        if (instance === this) instance = null
        super.onDestroy()
    }
}

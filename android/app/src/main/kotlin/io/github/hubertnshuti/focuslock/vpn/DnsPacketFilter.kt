package io.github.hubertnshuti.focuslock.vpn

import io.github.hubertnshuti.focuslock.core.DomainMatcher

sealed interface FilterDecision {
    /** Not DNS (for example TCP to a blackholed DNS-over-HTTPS resolver): silently dropped. */
    data object Drop : FilterDecision

    /** A blocked name: [packet] is the NXDOMAIN reply to write back to the interface. */
    class Block(val name: String, val packet: ByteArray) : FilterDecision

    /** An allowed query that must be sent to the real resolver. */
    class Forward(val name: String, val request: UdpPacket) : FilterDecision
}

/** Decides what to do with each packet read from the VPN interface. Pure and thread-safe. */
class DnsPacketFilter(matcher: DomainMatcher) {

    @Volatile
    var matcher: DomainMatcher = matcher

    fun decide(buffer: ByteArray, length: Int): FilterDecision {
        val udp = Packets.parseUdp(buffer, length) ?: return FilterDecision.Drop
        if (udp.destinationPort != DNS_PORT) return FilterDecision.Drop
        val name = DnsMessage.questionName(udp.payload) ?: return FilterDecision.Drop
        if (matcher.isBlocked(name)) {
            val response = DnsMessage.blockedResponse(udp.payload) ?: return FilterDecision.Drop
            return FilterDecision.Block(name, replyPacket(udp, response))
        }
        return FilterDecision.Forward(name, udp)
    }

    /** Wraps a resolver's [response] into a packet addressed back to the app that asked. */
    fun replyPacket(request: UdpPacket, response: ByteArray): ByteArray = Packets.buildUdp(
        version = request.ipVersion,
        source = request.destination,
        destination = request.source,
        sourcePort = request.destinationPort,
        destinationPort = request.sourcePort,
        payload = response,
    )

    companion object {
        const val DNS_PORT = 53
    }
}

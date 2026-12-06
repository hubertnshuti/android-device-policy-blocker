package io.github.hubertnshuti.focuslock.vpn

import io.github.hubertnshuti.focuslock.core.DomainMatcher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsPacketFilterTest {

    private val appV4 = byteArrayOf(10, 111, 222.toByte(), 1)
    private val dnsV4 = byteArrayOf(10, 111, 222.toByte(), 2)
    private val appV6 = ByteArray(16).also { it[0] = 0xfd.toByte(); it[15] = 1 }
    private val dnsV6 = ByteArray(16).also { it[0] = 0xfd.toByte(); it[15] = 2 }

    private val filter = DnsPacketFilter(DomainMatcher(listOf("youtube.com", "*.reddit.com")))

    private fun query(name: String, id: Int = 0x1234, type: Int = 1): ByteArray {
        val out = mutableListOf<Byte>()
        out += listOf((id ushr 8).toByte(), id.toByte(), 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 1)
        for (label in name.split('.')) {
            out += label.length.toByte()
            out += label.toByteArray().toList()
        }
        out += 0
        out += listOf(0, type.toByte(), 0, 1)
        // EDNS0 OPT record in the additional section, as Android's resolver sends.
        out += listOf(0, 0, 41, 0x10, 0, 0, 0, 0, 0, 0, 0)
        return out.toByteArray()
    }

    private fun v4(payload: ByteArray, port: Int = 53) = Packets.buildUdp(4, appV4, dnsV4, 40000, port, payload)
    private fun v6(payload: ByteArray, port: Int = 53) = Packets.buildUdp(6, appV6, dnsV6, 40000, port, payload)

    private fun verifyIpv4HeaderChecksum(packet: ByteArray) {
        assertEquals(0, Packets.finish(Packets.sum(packet, 0, 20, 0)))
    }

    private fun verifyUdpChecksum(packet: ByteArray, headerLength: Int, src: ByteArray, dst: ByteArray) {
        val udpLength = packet.size - headerLength
        val sum = Packets.sum(packet, headerLength, udpLength, Packets.pseudoHeaderSum(src, dst, udpLength))
        assertEquals(0, Packets.finish(sum))
    }

    @Test
    fun `built packets have valid checksums and parse back`() {
        val payload = query("example.org")
        val packet4 = v4(payload)
        verifyIpv4HeaderChecksum(packet4)
        verifyUdpChecksum(packet4, 20, appV4, dnsV4)
        val parsed = Packets.parseUdp(packet4, packet4.size)!!
        assertEquals(4, parsed.ipVersion)
        assertEquals(40000, parsed.sourcePort)
        assertEquals(53, parsed.destinationPort)
        assertArrayEquals(payload, parsed.payload)

        val packet6 = v6(payload)
        verifyUdpChecksum(packet6, 40, appV6, dnsV6)
        val parsed6 = Packets.parseUdp(packet6, packet6.size)!!
        assertEquals(6, parsed6.ipVersion)
        assertArrayEquals(dnsV6, parsed6.destination)
    }

    @Test
    fun `question name is read in lowercase`() {
        assertEquals("www.youtube.com", DnsMessage.questionName(query("WWW.YouTube.com")))
    }

    @Test
    fun `blocked name gets an nxdomain reply addressed back to the app`() {
        val packet = v4(query("m.youtube.com", id = 0xBEEF))
        val decision = filter.decide(packet, packet.size)
        assertTrue(decision is FilterDecision.Block)
        val reply = (decision as FilterDecision.Block).packet
        verifyIpv4HeaderChecksum(reply)
        verifyUdpChecksum(reply, 20, dnsV4, appV4)
        val udp = Packets.parseUdp(reply, reply.size)!!
        assertArrayEquals(appV4, udp.destination)
        assertEquals(40000, udp.destinationPort)
        assertEquals(53, udp.sourcePort)
        val dns = udp.payload
        assertEquals(0xBE, dns[0].toInt() and 0xFF)
        assertEquals(0xEF, dns[1].toInt() and 0xFF)
        assertEquals(0x81, dns[2].toInt() and 0xFF) // QR + RD
        assertEquals(0x83, dns[3].toInt() and 0xFF) // RA + NXDOMAIN
        assertEquals(1, dns[5].toInt())
        assertEquals(0, dns[11].toInt()) // OPT record dropped
        assertEquals("m.youtube.com", DnsMessage.questionName(dns.copyOf().also { it[2] = 1 }))
    }

    @Test
    fun `blocked ipv6 queries are answered over ipv6`() {
        val packet = v6(query("youtube.com", type = 28))
        val decision = filter.decide(packet, packet.size) as FilterDecision.Block
        verifyUdpChecksum(decision.packet, 40, dnsV6, appV6)
    }

    @Test
    fun `allowed names are forwarded`() {
        val packet = v4(query("wikipedia.org"))
        val decision = filter.decide(packet, packet.size)
        assertTrue(decision is FilterDecision.Forward)
        assertEquals("wikipedia.org", (decision as FilterDecision.Forward).name)
    }

    @Test
    fun `wildcard rule leaves the parent domain alone`() {
        val parent = v4(query("reddit.com"))
        val child = v4(query("old.reddit.com"))
        assertTrue(filter.decide(parent, parent.size) is FilterDecision.Forward)
        assertTrue(filter.decide(child, child.size) is FilterDecision.Block)
    }

    @Test
    fun `non dns traffic and garbage are dropped`() {
        val notDns = v4(query("youtube.com"), port = 443)
        assertSame(FilterDecision.Drop, filter.decide(notDns, notDns.size))
        assertSame(FilterDecision.Drop, filter.decide(ByteArray(3), 3))
        val tcp = v4(query("youtube.com")).also { it[9] = 6 }
        assertSame(FilterDecision.Drop, filter.decide(tcp, tcp.size))
        val truncated = v4(query("youtube.com"))
        assertSame(FilterDecision.Drop, filter.decide(truncated, 30))
    }

    @Test
    fun `dns responses and malformed queries are not treated as queries`() {
        val response = query("youtube.com").also { it[2] = 0x81.toByte() }
        assertNull(DnsMessage.questionName(response))
        val compressed = query("youtube.com").also { it[12] = 0xC0.toByte() }
        assertNull(DnsMessage.questionName(compressed))
        assertNull(DnsMessage.blockedResponse(ByteArray(12)))
    }

    @Test
    fun `matcher can be swapped while running`() {
        val packet = v4(query("wikipedia.org"))
        filter.matcher = DomainMatcher(listOf("wikipedia.org"))
        assertTrue(filter.decide(packet, packet.size) is FilterDecision.Block)
    }
}

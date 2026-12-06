package io.github.hubertnshuti.focuslock.vpn

/** A UDP datagram carried in an IPv4 or IPv6 packet read from the VPN interface. */
class UdpPacket(
    val ipVersion: Int,
    val source: ByteArray,
    val destination: ByteArray,
    val sourcePort: Int,
    val destinationPort: Int,
    val payload: ByteArray,
)

/** Minimal IPv4/IPv6 + UDP parsing and building. Only what the DNS filter needs. */
object Packets {

    private const val PROTOCOL_UDP = 17
    private const val IPV4_HEADER = 20
    private const val IPV6_HEADER = 40
    private const val UDP_HEADER = 8

    /** Returns the UDP datagram in [buffer], or null for anything else (TCP, fragments, options we skip). */
    fun parseUdp(buffer: ByteArray, length: Int): UdpPacket? {
        if (length < 1) return null
        return when (buffer[0].toInt() ushr 4) {
            4 -> parseIpv4(buffer, length)
            6 -> parseIpv6(buffer, length)
            else -> null
        }
    }

    private fun parseIpv4(b: ByteArray, length: Int): UdpPacket? {
        if (length < IPV4_HEADER + UDP_HEADER) return null
        val headerLength = (b[0].toInt() and 0x0F) * 4
        val totalLength = u16(b, 2)
        if (headerLength < IPV4_HEADER || totalLength > length || totalLength < headerLength + UDP_HEADER) return null
        if (b[9].toInt() and 0xFF != PROTOCOL_UDP) return null
        if (u16(b, 6) and 0x3FFF != 0) return null // fragmented
        return parseUdpAt(b, headerLength, totalLength, 4, b.copyOfRange(12, 16), b.copyOfRange(16, 20))
    }

    private fun parseIpv6(b: ByteArray, length: Int): UdpPacket? {
        if (length < IPV6_HEADER + UDP_HEADER) return null
        if (b[6].toInt() and 0xFF != PROTOCOL_UDP) return null // extension headers are not followed
        val end = IPV6_HEADER + u16(b, 4)
        if (end > length) return null
        return parseUdpAt(b, IPV6_HEADER, end, 6, b.copyOfRange(8, 24), b.copyOfRange(24, 40))
    }

    private fun parseUdpAt(b: ByteArray, offset: Int, end: Int, version: Int, src: ByteArray, dst: ByteArray): UdpPacket? {
        val udpLength = u16(b, offset + 4)
        if (udpLength < UDP_HEADER || offset + udpLength > end) return null
        return UdpPacket(
            ipVersion = version,
            source = src,
            destination = dst,
            sourcePort = u16(b, offset),
            destinationPort = u16(b, offset + 2),
            payload = b.copyOfRange(offset + UDP_HEADER, offset + udpLength),
        )
    }

    /** Builds a complete IP packet carrying [payload] with valid IP and UDP checksums. */
    fun buildUdp(version: Int, source: ByteArray, destination: ByteArray, sourcePort: Int, destinationPort: Int, payload: ByteArray): ByteArray {
        val udpLength = UDP_HEADER + payload.size
        val headerLength = if (version == 4) IPV4_HEADER else IPV6_HEADER
        val packet = ByteArray(headerLength + udpLength)
        if (version == 4) {
            packet[0] = 0x45
            put16(packet, 2, packet.size)
            put16(packet, 6, 0x4000) // don't fragment
            packet[8] = 64
            packet[9] = PROTOCOL_UDP.toByte()
            source.copyInto(packet, 12)
            destination.copyInto(packet, 16)
            put16(packet, 10, finish(sum(packet, 0, IPV4_HEADER, 0)))
        } else {
            packet[0] = 0x60
            put16(packet, 4, udpLength)
            packet[6] = PROTOCOL_UDP.toByte()
            packet[7] = 64
            source.copyInto(packet, 8)
            destination.copyInto(packet, 24)
        }
        put16(packet, headerLength, sourcePort)
        put16(packet, headerLength + 2, destinationPort)
        put16(packet, headerLength + 4, udpLength)
        payload.copyInto(packet, headerLength + UDP_HEADER)
        var checksum = finish(sum(packet, headerLength, udpLength, pseudoHeaderSum(source, destination, udpLength)))
        if (checksum == 0) checksum = 0xFFFF
        put16(packet, headerLength + 6, checksum)
        return packet
    }

    internal fun pseudoHeaderSum(source: ByteArray, destination: ByteArray, udpLength: Int): Long {
        var s = sum(source, 0, source.size, 0)
        s = sum(destination, 0, destination.size, s)
        return s + PROTOCOL_UDP + (udpLength.toLong() and 0xFFFF) + (udpLength.toLong() ushr 16)
    }

    internal fun sum(data: ByteArray, offset: Int, length: Int, initial: Long): Long {
        var s = initial
        var i = offset
        val end = offset + length
        while (i + 1 < end) {
            s += ((data[i].toInt() and 0xFF) shl 8) or (data[i + 1].toInt() and 0xFF)
            i += 2
        }
        if (i < end) s += (data[i].toInt() and 0xFF) shl 8
        return s
    }

    internal fun finish(sum: Long): Int {
        var s = sum
        while (s ushr 16 != 0L) s = (s and 0xFFFF) + (s ushr 16)
        return s.inv().toInt() and 0xFFFF
    }

    private fun u16(b: ByteArray, offset: Int) = ((b[offset].toInt() and 0xFF) shl 8) or (b[offset + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, offset: Int, value: Int) {
        b[offset] = (value ushr 8).toByte()
        b[offset + 1] = value.toByte()
    }
}

/** DNS message helpers: read the question name and build a refusal. */
object DnsMessage {

    private const val HEADER = 12

    /** The first question's name (lowercase, no trailing dot), or null if [message] is not a plain query. */
    fun questionName(message: ByteArray): String? {
        questionEnd(message) ?: return null
        val labels = mutableListOf<String>()
        var i = HEADER
        while (true) {
            val len = message[i].toInt() and 0xFF
            if (len == 0) break
            labels += String(message, i + 1, len, Charsets.US_ASCII).lowercase()
            i += len + 1
        }
        return labels.joinToString(".")
    }

    /** An NXDOMAIN answer to [query] echoing its id and first question, or null if it cannot be parsed. */
    fun blockedResponse(query: ByteArray): ByteArray? {
        val end = questionEnd(query) ?: return null
        val response = query.copyOf(end)
        response[2] = (0x80 or (query[2].toInt() and 0x79)).toByte() // QR=1, keep opcode and RD
        response[3] = 0x83.toByte() // RA=1, RCODE=3 (NXDOMAIN)
        response[4] = 0; response[5] = 1 // one question
        for (i in 6 until HEADER) response[i] = 0 // no answers, authority or additional records
        return response
    }

    /** Index just past the first question, or null if [message] is not a standard query. */
    private fun questionEnd(message: ByteArray): Int? {
        if (message.size < HEADER + 5) return null
        val flags = message[2].toInt() and 0xFF
        if (flags and 0x80 != 0) return null // a response, not a query
        if (flags and 0x78 != 0) return null // opcode other than QUERY
        val questions = ((message[4].toInt() and 0xFF) shl 8) or (message[5].toInt() and 0xFF)
        if (questions < 1) return null
        var i = HEADER
        var nameLength = 0
        while (true) {
            if (i >= message.size) return null
            val len = message[i].toInt() and 0xFF
            if (len == 0) break
            if (len and 0xC0 != 0) return null // compression pointers are not expected in a question
            nameLength += len + 1
            if (nameLength > 255) return null
            i += len + 1
        }
        val end = i + 1 + 4 // zero byte, QTYPE, QCLASS
        return if (end <= message.size) end else null
    }
}

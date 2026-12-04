// VPN으로 들어온 IPv4/UDP DNS 질의를 해석하고, 응답을 다시 IPv4/UDP 패킷으로 감싸는 유틸
package dev.deitrihi.latch

object DnsPacket {
    /** packet: IP 패킷 전체. dns: UDP 페이로드. questionEnd: dns 안에서 첫 질문이 끝나는 위치. */
    class Query(val packet: ByteArray, val ipHeaderLength: Int, val dns: ByteArray, val domain: String, val questionEnd: Int)

    /** IPv4 + UDP 목적지 53 + 질문 1개 이상이면 Query. 아니면 null. */
    fun parse(packet: ByteArray, length: Int): Query? {
        if (length < 20 || (packet[0].toInt() shr 4) != 4) return null
        val ihl = (packet[0].toInt() and 0x0f) * 4
        if (packet[9].toInt() != 17) return null // UDP
        val dnsStart = ihl + 8
        if (length < dnsStart + 12 || u16(packet, ihl + 2) != 53) return null
        val dns = packet.copyOfRange(dnsStart, length)
        if (u16(dns, 4) < 1) return null // QDCOUNT

        val name = StringBuilder()
        var i = 12
        while (true) {
            if (i >= dns.size) return null
            val len = dns[i].toInt() and 0xff
            if (len == 0) break
            if (len and 0xc0 != 0 || i + 1 + len > dns.size) return null // 질문에는 압축 포인터가 없다
            if (name.isNotEmpty()) name.append('.')
            for (k in 1..len) name.append((dns[i + k].toInt() and 0xff).toChar())
            i += 1 + len
        }
        val questionEnd = i + 1 + 4 // 0 바이트 + QTYPE + QCLASS
        if (questionEnd > dns.size) return null
        return Query(packet.copyOf(length), ihl, dns, name.toString().lowercase(), questionEnd)
    }

    /** 차단 응답: 질문만 남기고 QR=1, RA=1, RCODE=3(NXDOMAIN). */
    fun nxdomain(q: Query): ByteArray {
        val r = q.dns.copyOf(q.questionEnd)
        // 바이트 2 = QR(0x80) Opcode(0x78) AA(0x04) TC(0x02) RD(0x01): Opcode·RD 유지, AA·TC 해제, QR 설정
        r[2] = ((r[2].toInt() and 0x79) or 0x80).toByte()
        r[3] = (0x80 or 3).toByte() // RA=1, RCODE=3
        r[4] = 0; r[5] = 1 // QDCOUNT=1
        for (k in 6..11) r[k] = 0 // AN/NS/AR = 0
        return r
    }

    /** 질의 패킷의 출발지·목적지를 뒤집어 dns 응답을 담은 IPv4/UDP 패킷을 만든다. */
    fun wrapResponse(q: Query, dns: ByteArray): ByteArray {
        val p = q.packet
        val ihl = q.ipHeaderLength
        val total = 20 + 8 + dns.size
        val out = ByteArray(total)
        out[0] = 0x45
        put16(out, 2, total)
        out[6] = 0x40 // DF
        out[8] = 64 // TTL
        out[9] = 17 // UDP
        System.arraycopy(p, 16, out, 12, 4) // src = 원래 dst
        System.arraycopy(p, 12, out, 16, 4) // dst = 원래 src
        put16(out, 10, checksum(out, 0, 20))

        put16(out, 20, u16(p, ihl + 2)) // src port = 53
        put16(out, 22, u16(p, ihl)) // dst port = 원래 src port
        put16(out, 24, 8 + dns.size)
        // UDP 체크섬 0 = 사용 안 함 (IPv4에서 허용)
        System.arraycopy(dns, 0, out, 28, dns.size)
        return out
    }

    internal fun u16(b: ByteArray, at: Int) = ((b[at].toInt() and 0xff) shl 8) or (b[at + 1].toInt() and 0xff)

    private fun put16(b: ByteArray, at: Int, v: Int) {
        b[at] = (v shr 8).toByte()
        b[at + 1] = v.toByte()
    }

    private fun checksum(b: ByteArray, from: Int, len: Int): Int {
        var sum = 0
        var i = from
        while (i < from + len) {
            sum += u16(b, i)
            i += 2
        }
        while (sum shr 16 != 0) sum = (sum and 0xffff) + (sum shr 16)
        return sum.inv() and 0xffff
    }
}

// DNS 패킷 해석·차단 응답·도메인 매칭·조회 기록 단위 테스트
package com.deitrihi.latch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DnsTest {
    /** 10.111.222.2:40000 → 10.111.222.1:53, A 질의 + EDNS OPT 추가 레코드. */
    private fun query(name: String, port: Int = 53): ByteArray {
        val dns = mutableListOf<Int>()
        dns += listOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 1) // ID, RD, QD=1, AR=1
        for (label in name.split('.')) {
            dns += label.length
            dns += label.map { it.code }
        }
        dns += listOf(0, 0, 1, 0, 1) // 끝, QTYPE=A, QCLASS=IN
        dns += listOf(0, 0, 41, 0x10, 0, 0, 0, 0, 0, 0, 0) // OPT
        val udpLen = 8 + dns.size
        val ip = listOf(
            0x45, 0, 0, 20 + udpLen, 0, 0, 0x40, 0, 64, 17, 0, 0,
            10, 111, 222, 2, 10, 111, 222, 1,
            40000 shr 8, 40000 and 0xff, port shr 8, port and 0xff, 0, udpLen, 0, 0,
        )
        return (ip + dns).map { it.toByte() }.toByteArray()
    }

    @Test
    fun parse_readsDomainLowercase() {
        val p = query("WWW.YouTube.com")
        val q = DnsPacket.parse(p, p.size)!!
        assertEquals("www.youtube.com", q.domain)
    }

    @Test
    fun parse_ignoresNonDnsPort() {
        val p = query("youtube.com", port = 443)
        assertNull(DnsPacket.parse(p, p.size))
    }

    @Test
    fun parse_ignoresTruncatedPacket() {
        val p = query("youtube.com")
        assertNull(DnsPacket.parse(p, 30))
    }

    @Test
    fun nxdomain_wrapsSwappedAddressesAndValidChecksum() {
        val p = query("roblox.com")
        val q = DnsPacket.parse(p, p.size)!!
        val r = DnsPacket.wrapResponse(q, DnsPacket.nxdomain(q))

        // IP: 출발지·목적지 뒤바뀜, 길이 일치, 헤더 체크섬 0 검증
        assertEquals(listOf(10, 111, 222, 1), (12..15).map { r[it].toInt() and 0xff })
        assertEquals(listOf(10, 111, 222, 2), (16..19).map { r[it].toInt() and 0xff })
        assertEquals(r.size, DnsPacket.u16(r, 2))
        var sum = 0
        for (i in 0 until 20 step 2) sum += DnsPacket.u16(r, i)
        while (sum shr 16 != 0) sum = (sum and 0xffff) + (sum shr 16)
        assertEquals(0xffff, sum)

        // UDP: 53 → 40000
        assertEquals(53, DnsPacket.u16(r, 20))
        assertEquals(40000, DnsPacket.u16(r, 22))
        assertEquals(r.size - 20, DnsPacket.u16(r, 24))

        // DNS: 같은 ID, QR=1 RD 유지, RCODE=3, 질문 1개, 추가 레코드 제거
        val dns = r.copyOfRange(28, r.size)
        assertEquals(0x1234, DnsPacket.u16(dns, 0))
        assertEquals(0x81, dns[2].toInt() and 0xff)
        assertEquals(3, dns[3].toInt() and 0x0f)
        assertEquals(1, DnsPacket.u16(dns, 4))
        assertEquals(0, DnsPacket.u16(dns, 10))
        assertEquals(q.questionEnd, dns.size)
    }

    @Test
    fun domainMatcher_blocksDomainAndSubdomains() {
        val list = listOf("youtube.com")
        assertTrue(DomainMatcher.isBlocked("youtube.com", list))
        assertTrue(DomainMatcher.isBlocked("m.youtube.com", list))
        assertTrue(DomainMatcher.isBlocked("WWW.YOUTUBE.COM.", list))
        assertFalse(DomainMatcher.isBlocked("notyoutube.com", list))
        assertFalse(DomainMatcher.isBlocked("youtube.com.evil.net", list))
    }

    @Test
    fun dnsLog_keepsLatestResultWithinWindow() {
        var now = 0L
        val log = DnsLog { now }
        log.record("a.com", blocked = false)
        log.record("b.com", blocked = true)
        log.record("1.0.168.192.in-addr.arpa", blocked = false)
        now = 1_000
        log.record("a.com", blocked = true)

        val snap = log.snapshot().connections.associate { it.remoteAddress to it.state }
        assertEquals(mapOf("b.com" to "차단", "a.com" to "차단"), snap)

        now = DnsLog.WINDOW_MS + 500
        assertEquals(listOf("a.com"), log.snapshot().connections.map { it.remoteAddress })
    }
}

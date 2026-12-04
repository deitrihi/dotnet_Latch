// 도메인 차단 판정과 최근 DNS 조회 기록(서버 보고용)
package dev.deitrihi.latch

import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

object DomainMatcher {
    /** 차단 목록 도메인 자신과 모든 하위 도메인을 차단한다. 목록은 서버에서 정규화(소문자, www. 제거)되어 온다. */
    fun isBlocked(name: String, blocked: List<String>): Boolean {
        val n = name.trimEnd('.').lowercase()
        return blocked.any { n == it || n.endsWith(".$it") }
    }
}

/** 최근 WINDOW_MS 동안 조회된 도메인. 같은 도메인은 마지막 결과 하나만 유지한다. */
class DnsLog(private val clock: () -> Long = System::currentTimeMillis) {
    private class Entry(val blocked: Boolean, val at: Long)

    private val entries = LinkedHashMap<String, Entry>()

    @Synchronized
    fun record(domain: String, blocked: Boolean) {
        if (domain.isEmpty() || domain.endsWith(".arpa")) return // 역방향 조회는 의미 없음
        entries.remove(domain)
        entries[domain] = Entry(blocked, clock())
        while (entries.size > MAX) entries.remove(entries.keys.first())
    }

    @Synchronized
    fun snapshot(): ConnectionSnapshot {
        val cutoff = clock() - WINDOW_MS
        entries.entries.removeAll { it.value.at < cutoff }
        val list = entries.map { (domain, e) ->
            ConnectionInfo(0, "DNS", "", domain, 53, if (e.blocked) "차단" else "허용")
        }
        return ConnectionSnapshot(OffsetDateTime.now().truncatedTo(ChronoUnit.MILLIS).toString(), list)
    }

    companion object {
        const val WINDOW_MS = 5 * 60 * 1000L
        const val MAX = 500

        /** 앱 전체에서 공유하는 기록 (VPN 서비스가 쓰고 에이전트 서비스가 보고). */
        val shared = DnsLog()
    }
}

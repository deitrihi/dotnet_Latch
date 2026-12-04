// DNS 서버 주소 하나만 VPN으로 끌어와 차단 도메인은 NXDOMAIN, 나머지는 실제 DNS로 전달하는 로컬 VPN
package dev.deitrihi.latch

import android.content.Intent
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

class DnsVpnService : VpnService() {
    private var tun: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var forwarders: ExecutorService? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (tun == null) start()
        return START_STICKY
    }

    override fun onRevoke() {
        stop()
        super.onRevoke()
    }

    override fun onDestroy() {
        stop()
        super.onDestroy()
    }

    private fun start() {
        // 일반 트래픽은 VPN을 타지 않는다: 가짜 DNS 주소 하나만 라우팅 → 배터리·속도 영향 최소
        val fd = Builder()
            .setSession("Latch 사이트 차단")
            .addAddress(TUN_ADDRESS, 32)
            .addDnsServer(DNS_ADDRESS)
            .addRoute(DNS_ADDRESS, 32)
            .addDisallowedApplication(packageName) // 서버 연결·상위 DNS 질의가 VPN으로 되돌아오지 않게
            .setBlocking(true)
            .establish() ?: return // 사용자 동의 전이면 null
        tun = fd
        running = true
        val pool = Executors.newFixedThreadPool(4)
        forwarders = pool
        reader = Thread({ readLoop(fd, pool) }, "latch-dns").apply { start() }
    }

    private fun stop() {
        running = false
        reader?.interrupt()
        forwarders?.shutdownNow()
        runCatching { tun?.close() } // 블로킹 read를 깨운다
        tun = null
        reader = null
        forwarders = null
    }

    private fun readLoop(fd: ParcelFileDescriptor, pool: ExecutorService) {
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        try {
            while (!Thread.currentThread().isInterrupted) {
                val n = input.read(buf)
                if (n < 0) break
                val q = DnsPacket.parse(buf, n) ?: continue
                val blocked = DomainMatcher.isBlocked(q.domain, AgentState.policy.blockedDomains)
                DnsLog.shared.record(q.domain, blocked)
                if (blocked) write(output, DnsPacket.wrapResponse(q, DnsPacket.nxdomain(q)))
                else pool.execute { forward(q, output) }
            }
        } catch (e: Exception) {
            if (running) Log.w(TAG, "DNS 읽기 중단", e)
        }
    }

    private fun forward(q: DnsPacket.Query, output: FileOutputStream) {
        try {
            DatagramSocket().use { s ->
                protect(s)
                s.soTimeout = 5_000
                s.send(DatagramPacket(q.dns, q.dns.size, upstreamDns(), 53))
                val buf = ByteArray(4096)
                val res = DatagramPacket(buf, buf.size)
                s.receive(res)
                write(output, DnsPacket.wrapResponse(q, buf.copyOf(res.length)))
            }
        } catch (e: Exception) {
            Log.d(TAG, "DNS 전달 실패: ${q.domain} ${e.message}") // 응답이 없으면 앱이 재시도한다
        }
    }

    private fun write(output: FileOutputStream, packet: ByteArray) {
        synchronized(output) { output.write(packet) }
    }

    /** 이 앱은 VPN 제외 대상이라 activeNetwork가 실제 Wi-Fi/모바일 네트워크를 가리킨다. */
    private fun upstreamDns(): InetAddress {
        val cm = getSystemService(ConnectivityManager::class.java)
        val servers = cm.getLinkProperties(cm.activeNetwork)?.dnsServers.orEmpty()
        return servers.firstOrNull { it is Inet4Address && it.hostAddress != DNS_ADDRESS }
            ?: InetAddress.getByName(FALLBACK_DNS)
    }

    companion object {
        private const val TAG = "LatchVpn"
        private const val TUN_ADDRESS = "10.111.222.2"
        private const val DNS_ADDRESS = "10.111.222.1"
        private const val FALLBACK_DNS = "8.8.8.8"

        @Volatile var running = false
            private set
    }
}

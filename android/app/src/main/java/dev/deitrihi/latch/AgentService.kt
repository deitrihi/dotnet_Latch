// 서버와 SignalR 연결을 유지하며 정책 수신·DNS 기록 보고를 하는 포그라운드 서비스
package dev.deitrihi.latch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import com.microsoft.signalr.HubConnection
import com.microsoft.signalr.HubConnectionBuilder
import com.microsoft.signalr.HubConnectionState
import io.reactivex.rxjava3.core.Single
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class AgentService : Service() {
    private val executor = Executors.newSingleThreadScheduledExecutor()
    private var hub: HubConnection? = null
    private var hubToken: String? = null
    private var backoffMs = TICK_MS
    private var nextConnect = 0L
    private var nextReport = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // specialUse 타입은 Android 14부터. 그 이전 버전에 넘기면 매니페스트 타입과 맞지 않아 예외가 난다
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
        executor.scheduleWithFixedDelay({
            try {
                tick()
            } catch (e: Exception) {
                Log.w(TAG, "tick 실패", e)
            }
        }, 0, TICK_MS, TimeUnit.MILLISECONDS)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startVpnIfAllowed(this)
        return START_STICKY
    }

    override fun onDestroy() {
        executor.shutdownNow()
        hub?.stop()
        super.onDestroy()
    }

    // 재연결은 SignalR 자동 재연결 대신 직접 루프 + 지수 백오프 (PC 에이전트와 동일)
    private fun tick() {
        val config = AgentState.config ?: run {
            AgentState.status = "페어링 필요"
            return
        }
        val h = hub?.takeIf { hubToken == config.token } ?: buildHub(config)
        val now = SystemClock.elapsedRealtime()

        if (h.connectionState == HubConnectionState.DISCONNECTED && now >= nextConnect) {
            try {
                if (!h.start().blockingAwait(15, TimeUnit.SECONDS)) throw IllegalStateException("연결 시간 초과")
                AgentState.applyPolicy(h.invoke(DevicePolicy::class.java, AgentHub.GET_POLICY).blockingGet())
                AgentState.status = "연결됨"
                backoffMs = TICK_MS
            } catch (e: Exception) {
                h.stop()
                AgentState.status = "연결 실패 (${backoffMs / 1000}초 후 재시도): ${e.message ?: e.javaClass.simpleName}"
                nextConnect = now + backoffMs
                backoffMs = minOf(backoffMs * 2, MAX_BACKOFF_MS)
            }
        }

        if (h.connectionState == HubConnectionState.CONNECTED && now >= nextReport) {
            nextReport = now + REPORT_MS
            try {
                if (!h.invoke(AgentHub.REPORT_CONNECTIONS, DnsLog.shared.snapshot()).blockingAwait(15, TimeUnit.SECONDS)) {
                    Log.w(TAG, "DNS 기록 보고 시간 초과")
                }
            } catch (e: Exception) {
                Log.w(TAG, "DNS 기록 보고 실패", e)
            }
        }
    }

    private fun buildHub(config: AgentConfig): HubConnection {
        hub?.stop()
        val h = HubConnectionBuilder.create(config.serverUrl + AgentHub.PATH)
            .withAccessTokenProvider(Single.defer { Single.just(config.token) })
            .build()
        h.on(AgentHub.APPLY_POLICY, { p: DevicePolicy -> AgentState.applyPolicy(p) }, DevicePolicy::class.java)
        h.onClosed { e -> AgentState.status = "연결 끊김: ${e?.message ?: "서버 종료"}" }
        hub = h
        hubToken = config.token
        return h
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Latch 관리 상태", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        // 투명성: 자녀가 관리 중임을 알 수 있게 항상 표시
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_lock)
            .setContentTitle("Latch")
            .setContentText("부모님이 이 기기를 관리하고 있습니다")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val TAG = "LatchAgent"
        private const val CHANNEL = "agent"
        private const val NOTIFICATION_ID = 1
        private const val TICK_MS = 3_000L
        private const val REPORT_MS = 15_000L
        private const val MAX_BACKOFF_MS = 60_000L

        /** 백그라운드 시작 제한에 걸리면 조용히 넘어간다 — 부팅·앱 실행 때 다시 시도된다. */
        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, AgentService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "에이전트 서비스 시작 실패", e)
            }
        }

        /** VPN 동의를 이미 받았으면 사이트 차단 VPN을 켠다. 동의는 MainActivity에서만 받을 수 있다. */
        fun startVpnIfAllowed(context: Context) {
            if (VpnService.prepare(context) == null) {
                try {
                    context.startService(Intent(context, DnsVpnService::class.java))
                } catch (e: Exception) {
                    Log.w(TAG, "VPN 서비스 시작 실패", e)
                }
            }
        }
    }
}

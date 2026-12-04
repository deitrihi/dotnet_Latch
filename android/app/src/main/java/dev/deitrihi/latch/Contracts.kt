// 서버(Latch.Shared/Contracts.cs)와 주고받는 메시지 계약. 필드 이름은 서버 JSON(camelCase)과 일치해야 한다.
package dev.deitrihi.latch

/** 서버가 내려보내는 정책. Version이 클수록 최신. */
data class DevicePolicy(
    val version: Long = 0,
    val locked: Boolean = false,
    val lockMessage: String = "",
    val blockedApps: List<String> = emptyList(),
    val blockedDomains: List<String> = emptyList(),
)

/** PC의 TCP 연결 한 건. 안드로이드는 DNS 조회 한 건을 담는다 (ProcessName="DNS", RemoteAddress=도메인). */
data class ConnectionInfo(
    val pid: Int,
    val processName: String,
    val localEndpoint: String,
    val remoteAddress: String,
    val remotePort: Int,
    val state: String,
)

/** capturedAt은 ISO-8601 (서버 DateTimeOffset). */
data class ConnectionSnapshot(val capturedAt: String, val connections: List<ConnectionInfo>)

object AgentHub {
    const val PATH = "/hubs/agent"
    const val PAIR_PATH = "/api/pair"
    const val APPLY_POLICY = "ApplyPolicy"
    const val REPORT_CONNECTIONS = "ReportConnections"
    const val GET_POLICY = "GetPolicy"
    const val PLATFORM = "android"
}

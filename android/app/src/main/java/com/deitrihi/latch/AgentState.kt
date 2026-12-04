// 페어링 정보·마지막 정책을 저장하고, 정책 변경을 서비스들에 알리는 앱 전역 상태
package com.deitrihi.latch

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import java.util.concurrent.CopyOnWriteArrayList

data class AgentConfig(val serverUrl: String, val deviceId: String, val token: String)

object AgentState {
    private const val PREFS = "latch"
    private val gson = Gson()
    private lateinit var prefs: SharedPreferences
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    /** 인터넷이 끊겨도 마지막 정책을 유지하도록 저장소에서 복원한다. */
    @Volatile var policy = DevicePolicy()
        private set

    @Volatile var config: AgentConfig? = null
        private set

    /** 화면 표시용 서버 연결 상태. */
    @Volatile var status = "연결 준비 중"
        set(value) {
            field = value
            notifyListeners()
        }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        policy = prefs.getString("policy", null)?.let { runCatching { gson.fromJson(it, DevicePolicy::class.java) }.getOrNull() }
            ?: DevicePolicy()
        val url = prefs.getString("serverUrl", null)
        val id = prefs.getString("deviceId", null)
        val token = prefs.getString("token", null)
        config = if (url != null && id != null && token != null) AgentConfig(url, id, token) else null
    }

    fun savePairing(c: AgentConfig) {
        prefs.edit().putString("serverUrl", c.serverUrl).putString("deviceId", c.deviceId).putString("token", c.token).apply()
        config = c
    }

    fun applyPolicy(p: DevicePolicy) {
        prefs.edit().putString("policy", gson.toJson(p)).apply()
        policy = p
        notifyListeners()
    }

    fun addListener(l: () -> Unit) = listeners.add(l)
    fun removeListener(l: () -> Unit) = listeners.remove(l)
    private fun notifyListeners() = listeners.forEach { it() }
}

// 웹에서 발급한 일회용 페어링 코드로 서버에 기기를 등록하고 토큰을 받는다
package com.deitrihi.latch

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Pairing {
    /** 성공 시 AgentConfig, 실패 시 사용자에게 보여줄 메시지를 담은 예외. 네트워크 작업이라 UI 스레드에서 호출 금지. */
    fun pair(serverUrl: String, code: String, deviceName: String): AgentConfig {
        val base = normalizeUrl(serverUrl)
        val conn = URL(base + AgentHub.PAIR_PATH).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val body = JSONObject()
                .put("code", code.trim())
                .put("machineName", deviceName)
                .put("platform", AgentHub.PLATFORM)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }

            when (val status = conn.responseCode) {
                200 -> {
                    val json = JSONObject(conn.inputStream.bufferedReader().readText())
                    return AgentConfig(base, json.getString("deviceId"), json.getString("token"))
                }
                400 -> throw PairingException("유효하지 않거나 만료된 코드입니다. 웹에서 새 코드를 발급하세요.")
                429 -> throw PairingException("시도가 너무 많습니다. 1분 뒤 다시 해 주세요.")
                else -> throw PairingException("서버 오류 ($status)")
            }
        } finally {
            conn.disconnect()
        }
    }

    /** "latch.example.com/" → "https://latch.example.com" */
    fun normalizeUrl(input: String): String {
        val s = input.trim().trimEnd('/')
        return if (s.startsWith("http://") || s.startsWith("https://")) s else "https://$s"
    }
}

class PairingException(message: String) : Exception(message)

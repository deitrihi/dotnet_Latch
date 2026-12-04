// 페어링 입력 화면과, 페어링 후 서버 연결·권한 상태를 보여주고 설정으로 안내하는 화면
package com.deitrihi.latch

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var content: LinearLayout
    private val onStateChanged: () -> Unit = { runOnUiThread { render() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }
        setContentView(ScrollView(this).apply { addView(content) })
    }

    override fun onResume() {
        super.onResume()
        AgentState.addListener(onStateChanged)
        render()
    }

    override fun onPause() {
        AgentState.removeListener(onStateChanged)
        super.onPause()
    }

    private fun render() {
        content.removeAllViews()
        text("Latch", 28f)
        if (AgentState.config == null) renderPairing() else renderStatus()
    }

    private fun renderPairing() {
        text("부모님 웹 화면에서 발급한 페어링 코드를 입력하세요.")
        val url = input("서버 주소", DEFAULT_SERVER, InputType.TYPE_TEXT_VARIATION_URI)
        val code = input("페어링 코드 (8자리)", "", InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        val error = text("").apply { setTextColor(Color.RED) }
        button("연결") { btn ->
            btn.isEnabled = false
            error.text = "연결 중…"
            val name = Settings.Global.getString(contentResolver, "device_name") ?: Build.MODEL
            Thread {
                val result = runCatching { Pairing.pair(url.text.toString(), code.text.toString(), name) }
                runOnUiThread {
                    result.onSuccess {
                        AgentState.savePairing(it)
                        AgentService.start(this)
                        render()
                    }.onFailure {
                        btn.isEnabled = true
                        error.text = if (it is PairingException) it.message else "서버에 연결할 수 없습니다: ${it.message}"
                    }
                }
            }.start()
        }
    }

    private fun renderStatus() {
        val config = AgentState.config!!
        text("서버: ${config.serverUrl}")
        text("상태: ${AgentState.status}")
        val policy = AgentState.policy
        text(buildString {
            append(if (policy.locked) "잠김" else "잠금 해제")
            append(" · 차단 앱 ${policy.blockedApps.size}개 · 차단 사이트 ${policy.blockedDomains.size}개")
        })

        text("아래 항목을 모두 켜야 관리가 동작합니다.", 18f).setPadding(0, 48, 0, 16)

        permission("접근성 서비스", "앱 차단·화면 잠금", isAccessibilityEnabled()) {
            disclose("접근성 서비스 사용 안내", getString(R.string.accessibility_disclosure), "앱 차단과 화면 잠금") {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isAccessibilityEnabled()) {
            text("목록에서 Latch가 회색이면: 설정 → 앱 → Latch → 오른쪽 위 ⋮ → '제한된 설정 허용' 후 다시 시도", 13f)
        }
        permission("VPN", "사이트 차단·접속 기록", DnsVpnService.running) {
            disclose("VPN 사용 안내", getString(R.string.vpn_disclosure, config.serverUrl), "사이트 차단과 접속 기록") {
                val consent = VpnService.prepare(this)
                if (consent != null) startActivityForResult(consent, REQUEST_VPN) else AgentService.startVpnIfAllowed(this)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            permission("알림", "관리 중 표시", granted) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
            }
        }
        val pm = getSystemService(PowerManager::class.java)
        // Play 정책상 직접 요청 권한은 쓰지 않고, 사용자가 목록에서 Latch를 골라 제외하게 함
        val batteryOk = pm.isIgnoringBatteryOptimizations(packageName)
        permission("배터리 최적화 제외", "서버 연결 유지", batteryOk) {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        if (!batteryOk) text("목록에서 Latch를 찾아 '최적화 안 함' 또는 '제한 없음'으로 바꾸세요.", 13f)
        text("권장: 설정 → 네트워크 → VPN → Latch → '상시 VPN'과 'VPN 없는 연결 차단'을 켜면 VPN을 끌 수 없습니다.", 13f)
            .setPadding(0, 32, 0, 0)
    }

    @Deprecated("Activity 결과 API 대신 단순 콜백 사용")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_VPN && resultCode == RESULT_OK) AgentService.startVpnIfAllowed(this)
        render()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        render()
    }

    private fun isAccessibilityEnabled(): Boolean {
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val me = ComponentName(this, LatchAccessibilityService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    // Play 정책: 접근성·VPN을 켜기 전에 수집 데이터와 용도를 알리고 명시적 동의를 받음
    private fun disclose(title: String, message: String, feature: String, onAgree: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("동의") { _, _ -> onAgree() }
            .setNegativeButton("동의 안 함") { _, _ ->
                Toast.makeText(this, "동의하지 않으면 $feature 기능을 쓸 수 없습니다.", Toast.LENGTH_LONG).show()
            }
            .setCancelable(false)
            .show()
    }

    private fun text(s: String, size: Float = 16f) = TextView(this).apply {
        text = s
        textSize = size
        setPadding(0, 8, 0, 8)
        content.addView(this)
    }

    private fun input(hint: String, value: String, type: Int) = EditText(this).apply {
        this.hint = hint
        setText(value)
        inputType = InputType.TYPE_CLASS_TEXT or type
        content.addView(this)
    }

    private fun button(label: String, onClick: (Button) -> Unit) = Button(this).apply {
        text = label
        setOnClickListener { onClick(this) }
        content.addView(this)
    }

    private fun permission(name: String, purpose: String, granted: Boolean, request: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 8)
        }
        row.addView(TextView(this).apply {
            text = "${if (granted) "✅" else "⚠️"} $name — $purpose"
            textSize = 16f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        row.addView(Button(this).apply {
            text = "켜기"
            visibility = if (granted) View.GONE else View.VISIBLE
            setOnClickListener { request() }
        })
        content.addView(row)
    }

    companion object {
        private const val DEFAULT_SERVER = "https://latch.deitrihi.dev"
        private const val REQUEST_VPN = 1
        private const val REQUEST_NOTIFICATIONS = 2
    }
}

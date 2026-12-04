// 전면 앱 전환을 감지해 차단 앱은 홈으로 보내고, 잠금 시 전체화면 오버레이로 화면을 가리는 접근성 서비스
package com.deitrihi.latch

import android.accessibilityservice.AccessibilityService
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class LatchAccessibilityService : AccessibilityService() {
    private val main = Handler(Looper.getMainLooper())
    private val onPolicyChanged: () -> Unit = { main.post { refresh() } }
    private var overlay: View? = null
    private var overlayMessage: TextView? = null
    private var foreground: String? = null
    private var lastToastAt = 0L

    override fun onServiceConnected() {
        AgentState.addListener(onPolicyChanged)
        refresh()
    }

    override fun onDestroy() {
        AgentState.removeListener(onPolicyChanged)
        hideOverlay()
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return // 우리 오버레이·화면은 전면 앱으로 보지 않는다
        foreground = pkg
        refresh()
    }

    private fun refresh() {
        val policy = AgentState.policy
        val pkg = foreground

        // 잠금 중에도 전화는 받을 수 있게 통화 화면에서는 오버레이를 내린다
        if (policy.locked && (pkg == null || !isPhoneApp(pkg))) {
            showOverlay(policy.lockMessage)
            if (pkg == SYSTEM_UI) closeNotificationShade()
        } else {
            hideOverlay()
        }

        if (!policy.locked && pkg != null && pkg in policy.blockedApps) {
            performGlobalAction(GLOBAL_ACTION_HOME)
            val now = SystemClock.elapsedRealtime()
            if (now - lastToastAt > 3_000) {
                lastToastAt = now
                Toast.makeText(this, "부모님이 차단한 앱입니다", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun closeNotificationShade() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        else performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun isPhoneApp(pkg: String): Boolean =
        pkg == getSystemService(TelecomManager::class.java)?.defaultDialerPackage ||
            pkg == "com.android.server.telecom" || pkg.contains("incallui")

    private fun showOverlay(message: String) {
        overlayMessage?.let {
            it.text = message
            it.visibility = if (message.isBlank()) View.GONE else View.VISIBLE
            return
        }

        val title = TextView(this).apply {
            text = "잠겨 있습니다"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val msg = TextView(this).apply {
            text = message
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 0)
            visibility = if (message.isBlank()) View.GONE else View.VISIBLE
        }
        val note = TextView(this).apply {
            text = "부모님이 Latch로 이 기기를 잠갔습니다.\n전화는 계속 받을 수 있습니다."
            textSize = 14f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 96, 0, 0)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(20, 24, 36))
            setPadding(64, 64, 64, 64)
            isClickable = true // 아래 앱으로 터치가 전달되지 않게
            addView(title)
            addView(msg)
            addView(note)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        getSystemService(WindowManager::class.java).addView(root, params)
        overlay = root
        overlayMessage = msg
    }

    private fun hideOverlay() {
        overlay?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        overlay = null
        overlayMessage = null
    }

    companion object {
        private const val SYSTEM_UI = "com.android.systemui"
    }
}

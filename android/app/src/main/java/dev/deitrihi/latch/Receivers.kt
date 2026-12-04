// 부팅·업데이트 후 자동 시작 리시버와, 삭제 방지용 기기 관리자 리시버
package dev.deitrihi.latch

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    // 부팅 브로드캐스트 처리 중에는 백그라운드 포그라운드 서비스 시작이 허용된다
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (AgentState.config != null) AgentService.start(context)
    }
}

class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "해제하면 Latch를 삭제할 수 있게 됩니다. 부모님과 먼저 상의하세요."
}

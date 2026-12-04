// 부팅·업데이트 후 에이전트 서비스를 자동 시작하는 리시버
package com.deitrihi.latch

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

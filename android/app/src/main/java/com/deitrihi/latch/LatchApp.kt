// 앱 시작 시 저장된 페어링·정책을 불러오고, 페어링되어 있으면 에이전트 서비스를 시작
package com.deitrihi.latch

import android.app.Application

class LatchApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AgentState.init(this)
        if (AgentState.config != null) AgentService.start(this)
    }
}

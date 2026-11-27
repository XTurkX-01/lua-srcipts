package com.xpulse.app

import android.app.Application
import com.xpulse.app.core.AlertCenter
import com.xpulse.app.core.MonitorHub

class XPulseApp : Application() {
    lateinit var hub: MonitorHub
        private set

    override fun onCreate() {
        super.onCreate()
        AlertCenter.ensureChannel(this)
        hub = MonitorHub(this)
    }
}

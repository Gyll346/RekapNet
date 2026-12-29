package com.rekapnet.app

import android.app.Application
import com.rekapnet.app.data.EngineBridge
import com.rekapnet.app.reminder.ReminderScheduler

class RekapApp : Application() {
    lateinit var bridge: EngineBridge
        private set

    override fun onCreate() {
        super.onCreate()
        bridge = EngineBridge(this)
        ReminderScheduler.ensureChannel(this)
    }
}

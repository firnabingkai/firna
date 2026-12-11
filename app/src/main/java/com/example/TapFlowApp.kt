package com.example

import android.app.Application
import com.example.data.local.AppDatabase
import com.example.data.repository.AutomationRepository
import com.example.scheduler.AlarmScheduler
import com.example.service.ExecutionManager
import com.example.telegram.TelegramReporter

class TapFlowApp : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val alarmScheduler: AlarmScheduler by lazy { AlarmScheduler(this) }
    val executionManager: ExecutionManager by lazy { ExecutionManager.getInstance(this) }
    val telegramReporter: TelegramReporter by lazy { TelegramReporter.getInstance(this) }
    val repository: AutomationRepository by lazy {
        AutomationRepository(
            context = this,
            database = database,
            scheduler = alarmScheduler
        )
    }

    override fun onCreate() {
        super.onCreate()
        // Auto-load telegram_settings.json and start /status listener if enabled
        telegramReporter
    }

    override fun onTerminate() {
        telegramReporter.shutdown()
        super.onTerminate()
    }
}

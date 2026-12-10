package com.timeroverlay.app

import android.app.Application
import com.timeroverlay.app.billing.BillingManager
import com.timeroverlay.app.data.TimerRepository
import com.timeroverlay.app.data.timerDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class TimerOverlayApp : Application() {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var timerRepository: TimerRepository
        private set

    lateinit var billingManager: BillingManager
        private set

    override fun onCreate() {
        super.onCreate()
        timerRepository = TimerRepository(applicationContext.timerDataStore)
        billingManager = BillingManager(
            context = applicationContext,
            repository = timerRepository,
            scope = applicationScope
        )
        billingManager.startConnection()
    }
}

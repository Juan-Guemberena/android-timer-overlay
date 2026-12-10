package com.timeroverlay.app.ui

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.timeroverlay.app.TimerOverlayApp
import com.timeroverlay.app.billing.BillingUiState
import com.timeroverlay.app.data.AppTimerState
import com.timeroverlay.app.data.OverlayCorner
import com.timeroverlay.app.data.OvertimeBehavior
import com.timeroverlay.app.data.PillSize
import com.timeroverlay.app.service.TimerForegroundService
import com.timeroverlay.app.usage.UsageTracker
import com.timeroverlay.app.util.InstalledAppInfo
import com.timeroverlay.app.util.InstalledAppsProvider
import com.timeroverlay.app.util.PermissionHelper
import com.timeroverlay.app.util.PermissionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardUiState(
    val isStateLoaded: Boolean = false,
    val timerState: AppTimerState = AppTimerState(),
    val permissions: PermissionStatus = PermissionStatus(false, false, true),
    val isServiceRunning: Boolean = false,
    val usedTodayMillisByPackage: Map<String, Long> = emptyMap(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val isLoadingApps: Boolean = true,
    val billing: BillingUiState = BillingUiState()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as TimerOverlayApp
    private val repository = app.timerRepository
    private val billingManager = app.billingManager
    private val usageTracker = UsageTracker(application)

    private val _permissions = MutableStateFlow(PermissionHelper.checkAll(application))
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val _isLoadingApps = MutableStateFlow(true)
    private val _manualUsageSnapshot = MutableStateFlow<Map<String, Long>>(emptyMap())

    private val _showPaywall = MutableStateFlow(false)
    val showPaywall: StateFlow<Boolean> = _showPaywall.asStateFlow()

    val uiState: StateFlow<DashboardUiState> = combine(
        combine(
            repository.state,
            _permissions,
            TimerForegroundService.isRunning
        ) { timerState, permissions, isRunning ->
            Triple(timerState, permissions, isRunning)
        },
        combine(
            TimerForegroundService.latestUsageMillis,
            _manualUsageSnapshot,
            _installedApps,
            _isLoadingApps,
            billingManager.uiState
        ) { serviceUsage, manualUsage, apps, loadingApps, billing ->
            val usage = if (serviceUsage.isNotEmpty()) serviceUsage else manualUsage
            AuxUiData(usage, apps, loadingApps, billing)
        }
    ) { (timerState, permissions, isRunning), aux ->
        DashboardUiState(
            isStateLoaded = true,
            timerState = timerState,
            permissions = permissions,
            isServiceRunning = isRunning,
            usedTodayMillisByPackage = aux.usage,
            installedApps = aux.apps,
            isLoadingApps = aux.loadingApps,
            billing = aux.billing
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DashboardUiState(
            permissions = PermissionHelper.checkAll(application)
        )
    )

    init {
        loadInstalledApps()
        refreshPermissionsAndUsage()
    }

    fun loadInstalledApps(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            _isLoadingApps.value = true
            _installedApps.value = InstalledAppsProvider.getLaunchableApps(
                context = getApplication(),
                forceRefresh = forceRefresh
            )
            _isLoadingApps.value = false
        }
    }

    fun refreshPermissionsAndUsage() {
        val status = PermissionHelper.checkAll(getApplication())
        _permissions.value = status
        if (status.hasUsageStats) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    val snapshot = usageTracker.fullSync()
                    _manualUsageSnapshot.value = snapshot.usedTodayMillisByPackage
                }
            }
        }
    }

    fun toggleService(enabled: Boolean) {
        val status = PermissionHelper.checkAll(getApplication())
        _permissions.value = status
        if (enabled && !status.canRunOverlayService) {
            return
        }
        viewModelScope.launch {
            repository.setServiceEnabled(enabled)
            if (enabled) {
                TimerForegroundService.start(getApplication())
            } else {
                TimerForegroundService.stop(getApplication())
            }
        }
    }

    fun saveAppTimer(packageName: String, dailyLimitSeconds: Long) {
        viewModelScope.launch {
            val saved = repository.setAppTimer(packageName, dailyLimitSeconds)
            if (!saved) {
                _showPaywall.value = true
            } else {
                refreshPermissionsAndUsage()
            }
        }
    }

    fun removeAppTimer(packageName: String) {
        viewModelScope.launch {
            repository.removeAppTimer(packageName)
        }
    }

    fun setOverlayCorner(corner: OverlayCorner) {
        viewModelScope.launch { repository.setOverlayCorner(corner) }
    }

    fun setPillSize(size: PillSize) {
        viewModelScope.launch { repository.setPillSize(size) }
    }

    fun setOverlayOpacity(opacity: Float) {
        viewModelScope.launch { repository.setOverlayOpacity(opacity) }
    }

    fun setOvertimeBehavior(behavior: OvertimeBehavior) {
        viewModelScope.launch { repository.setOvertimeBehavior(behavior) }
    }

    fun completeOnboarding() {
        viewModelScope.launch { repository.setOnboardingCompleted(true) }
    }

    fun openPaywall() {
        _showPaywall.value = true
    }

    fun dismissPaywall() {
        _showPaywall.value = false
    }

    fun launchProPurchase(activity: Activity) {
        billingManager.launchPurchaseFlow(activity)
    }

    fun restorePurchases() {
        billingManager.restorePurchases()
    }

    fun clearBillingMessage() {
        billingManager.clearStatusMessage()
    }

    private data class AuxUiData(
        val usage: Map<String, Long>,
        val apps: List<InstalledAppInfo>,
        val loadingApps: Boolean,
        val billing: BillingUiState
    )
}

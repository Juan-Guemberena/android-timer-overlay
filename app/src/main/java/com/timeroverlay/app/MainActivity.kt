package com.timeroverlay.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.timeroverlay.app.service.TimerForegroundService
import com.timeroverlay.app.ui.AddTimerSheet
import com.timeroverlay.app.ui.MainScreen
import com.timeroverlay.app.ui.MainViewModel
import com.timeroverlay.app.ui.PaywallSheet
import com.timeroverlay.app.ui.SettingsScreen
import com.timeroverlay.app.ui.SetupScreen
import com.timeroverlay.app.ui.theme.TimerOverlayTheme
import com.timeroverlay.app.util.PermissionHelper

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            TimerOverlayTheme {
                TimerOverlayRoot(
                    activity = this,
                    viewModel = viewModel
                )
            }
        }
    }
}

@Composable
private fun TimerOverlayRoot(
    activity: ComponentActivity,
    viewModel: MainViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showPaywall by viewModel.showPaywall.collectAsStateWithLifecycle()

    var showSettings by remember { mutableStateOf(false) }
    var showGuideManually by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var editingPackage by remember { mutableStateOf<String?>(null) }
    var editingLimitSeconds by remember { mutableStateOf<Long?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissionsAndUsage()
    }

    // Refresh permissions & today's usage whenever user returns from Settings
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionsAndUsage()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Surface Play Billing status messages via Snackbar
    val billingMessage = uiState.billing.statusMessage
    LaunchedEffect(billingMessage) {
        if (!billingMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(billingMessage)
            viewModel.clearBillingMessage()
        }
    }

    // Auto-dismiss paywall if Pro unlocks
    LaunchedEffect(uiState.timerState.isPro) {
        if (uiState.timerState.isPro && showPaywall) {
            viewModel.dismissPaywall()
        }
    }

    val openUsageAccess = {
        activity.startActivity(PermissionHelper.usageAccessSettingsIntent(activity))
    }
    val openOverlaySettings = {
        activity.startActivity(PermissionHelper.overlaySettingsIntent(activity))
    }
    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val openDigitalWellbeing = {
        activity.startActivity(PermissionHelper.digitalWellbeingIntent(activity))
    }

    val shouldShowSetup = uiState.isStateLoaded &&
        (!uiState.timerState.hasCompletedOnboarding || showGuideManually)

    when {
        shouldShowSetup -> {
            SetupScreen(
                permissions = uiState.permissions,
                isRevisit = showGuideManually,
                onRequestOverlay = openOverlaySettings,
                onRequestUsageAccess = openUsageAccess,
                onRequestNotifications = requestNotifications,
                onOpenDigitalWellbeing = openDigitalWellbeing,
                onContinue = {
                    viewModel.completeOnboarding()
                    showGuideManually = false
                }
            )
        }
        showSettings -> {
            SettingsScreen(
                settings = uiState.timerState.overlaySettings,
                isPro = uiState.timerState.isPro,
                formattedPrice = uiState.billing.formattedPrice,
                isPurchaseInProgress = uiState.billing.isPurchaseInProgress,
                onBack = { showSettings = false },
                onCornerChange = viewModel::setOverlayCorner,
                onPillSizeChange = viewModel::setPillSize,
                onOpacityChange = viewModel::setOverlayOpacity,
                onOvertimeBehaviorChange = viewModel::setOvertimeBehavior,
                onHideNotificationClick = {
                    activity.startActivity(
                        PermissionHelper.notificationChannelSettingsIntent(
                            activity,
                            TimerForegroundService.NOTIFICATION_CHANNEL_ID
                        )
                    )
                },
                onUpgradeClick = { viewModel.launchProPurchase(activity) },
                onRestoreClick = viewModel::restorePurchases
            )
        }
        else -> {
            MainScreen(
                uiState = uiState,
                snackbarHostState = snackbarHostState,
                onToggleService = viewModel::toggleService,
                onOpenSettings = { showSettings = true },
                onOpenGuide = { showGuideManually = true },
                onOpenDigitalWellbeing = openDigitalWellbeing,
                onAddAppClick = {
                    if (uiState.timerState.isFreeTierLimitReached()) {
                        viewModel.openPaywall()
                    } else {
                        editingPackage = null
                        editingLimitSeconds = null
                        showAddSheet = true
                    }
                },
                onEditAppClick = { pkg, limitSeconds ->
                    editingPackage = pkg
                    editingLimitSeconds = limitSeconds
                    showAddSheet = true
                },
                onDeleteAppClick = viewModel::removeAppTimer,
                onRequestUsageAccess = openUsageAccess,
                onRequestOverlay = openOverlaySettings,
                onRequestNotifications = requestNotifications
            )
        }
    }

    if (showAddSheet) {
        AddTimerSheet(
            installedApps = uiState.installedApps,
            isLoadingApps = uiState.isLoadingApps,
            alreadyTrackedPackages = uiState.timerState.trackedApps.keys,
            editingPackageName = editingPackage,
            initialLimitSeconds = editingLimitSeconds,
            onSave = { pkg, seconds ->
                viewModel.saveAppTimer(pkg, seconds)
                showAddSheet = false
            },
            onDismiss = { showAddSheet = false }
        )
    }

    if (showPaywall) {
        PaywallSheet(
            formattedPrice = uiState.billing.formattedPrice,
            isPurchaseInProgress = uiState.billing.isPurchaseInProgress,
            onUpgradeClick = { viewModel.launchProPurchase(activity) },
            onRestoreClick = viewModel::restorePurchases,
            onDismiss = viewModel::dismissPaywall
        )
    }
}

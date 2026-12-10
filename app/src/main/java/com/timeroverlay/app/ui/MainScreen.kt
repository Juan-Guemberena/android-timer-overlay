package com.timeroverlay.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.timeroverlay.app.usage.TimerFormatter
import com.timeroverlay.app.util.InstalledAppInfo
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    uiState: DashboardUiState,
    snackbarHostState: SnackbarHostState,
    onToggleService: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenDigitalWellbeing: () -> Unit,
    onAddAppClick: () -> Unit,
    onEditAppClick: (packageName: String, currentLimitSeconds: Long) -> Unit,
    onDeleteAppClick: (packageName: String) -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestNotifications: () -> Unit
) {
    val appInfoByPackage = remember(uiState.installedApps) {
        uiState.installedApps.associateBy { it.packageName }
    }
    val trackedEntries = remember(uiState.timerState.trackedApps) {
        uiState.timerState.trackedApps.entries.toList()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Timer Pill",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (uiState.isServiceRunning) {
                                "Overlay active"
                            } else {
                                "Overlay paused"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.isServiceRunning) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                },
                actions = {
                    Switch(
                        checked = uiState.timerState.isServiceEnabled && uiState.isServiceRunning,
                        onCheckedChange = onToggleService,
                        enabled = uiState.permissions.canRunOverlayService
                    )
                    IconButton(onClick = onOpenGuide) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = "Setup guide"
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddAppClick,
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null
                    )
                },
                text = { Text("Add App") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 96.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!uiState.permissions.allGranted) {
                item(key = "permissions_banner") {
                    PermissionBanner(
                        permissions = uiState.permissions,
                        onRequestUsageAccess = onRequestUsageAccess,
                        onRequestOverlay = onRequestOverlay,
                        onRequestNotifications = onRequestNotifications
                    )
                }
            }

            if (trackedEntries.isEmpty()) {
                item(key = "empty_state") {
                    EmptyTimersCard()
                }
            } else {
                items(trackedEntries, key = { it.key }) { (pkg, limitSeconds) ->
                    val appInfo = appInfoByPackage[pkg]
                    val usedMillis = uiState.usedTodayMillisByPackage[pkg] ?: 0L
                    TrackedAppCard(
                        packageName = pkg,
                        appInfo = appInfo,
                        usedSeconds = usedMillis / 1000L,
                        limitSeconds = limitSeconds,
                        onEdit = { onEditAppClick(pkg, limitSeconds) },
                        onDelete = { onDeleteAppClick(pkg) }
                    )
                }
            }

            item(key = "wellbeing_tip") {
                DigitalWellbeingTipCard(onOpenDigitalWellbeing = onOpenDigitalWellbeing)
            }
        }
    }
}

@Composable
private fun DigitalWellbeingTipCard(
    onOpenDigitalWellbeing: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Pair with Digital Wellbeing to Auto-Lock",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Set a daily App Timer in Android's Digital Wellbeing first, then add the same limit here. Timer Pill shows your live countdown while Digital Wellbeing pauses the app at 00:00.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onOpenDigitalWellbeing
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Open Digital Wellbeing")
            }
        }
    }
}

@Composable
private fun EmptyTimersCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Timer,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = "No App Timers Yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Tap \"Add App\" to set a daily limit. A minimal countdown pill will appear in the corner whenever that app is open.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrackedAppCard(
    packageName: String,
    appInfo: InstalledAppInfo?,
    usedSeconds: Long,
    limitSeconds: Long,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val remainingSeconds = limitSeconds - usedSeconds
    val progress = if (limitSeconds > 0L) {
        (usedSeconds.toFloat() / limitSeconds.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }
    val isOverLimit = remainingSeconds <= 0L
    val isWarning = !isOverLimit && remainingSeconds <= TimerFormatter.WARNING_THRESHOLD_SECONDS

    val statusText = when {
        isOverLimit -> {
            val overSeconds = abs(remainingSeconds)
            if (overSeconds == 0L) {
                "Limit reached of ${TimerFormatter.formatDurationHuman(limitSeconds)}"
            } else {
                "Over by ${TimerFormatter.formatDurationHuman(overSeconds)} (limit ${TimerFormatter.formatDurationHuman(limitSeconds)})"
            }
        }
        else -> {
            "${TimerFormatter.formatDurationHuman(remainingSeconds)} left of ${TimerFormatter.formatDurationHuman(limitSeconds)}"
        }
    }

    val progressColor = when {
        isOverLimit -> MaterialTheme.colorScheme.error
        isWarning -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconImage(
                    packageName = packageName,
                    drawable = appInfo?.icon,
                    modifier = Modifier.size(40.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appInfo?.label ?: packageName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isOverLimit) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit timer"
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete timer"
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = progressColor
                )
            }
        }
    }
}

package com.timeroverlay.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.timeroverlay.app.data.OverlayCorner
import com.timeroverlay.app.data.OverlaySettings
import com.timeroverlay.app.data.OvertimeBehavior
import com.timeroverlay.app.data.PillSize
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: OverlaySettings,
    isPro: Boolean,
    formattedPrice: String,
    isPurchaseInProgress: Boolean,
    onBack: () -> Unit,
    onCornerChange: (OverlayCorner) -> Unit,
    onPillSizeChange: (PillSize) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onOvertimeBehaviorChange: (OvertimeBehavior) -> Unit,
    onHideNotificationClick: () -> Unit,
    onUpgradeClick: () -> Unit,
    onRestoreClick: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text("Overlay Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Live pill preview
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Live Pill Preview",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PreviewPill(
                            text = "14:32",
                            bgColor = Color(0xCC121212),
                            borderColor = Color(0x4DFFFFFF),
                            textColor = Color.White,
                            settings = settings
                        )
                        PreviewPill(
                            text = "04:12",
                            bgColor = Color(0xD91A1608),
                            borderColor = Color(0xFFFFB300),
                            textColor = Color(0xFFFFCA28),
                            settings = settings
                        )
                        PreviewPill(
                            text = if (settings.overtimeBehavior == OvertimeBehavior.COUNT_NEGATIVE) {
                                "-02:15"
                            } else {
                                "00:00"
                            },
                            bgColor = Color(0xD9B71C1C),
                            borderColor = Color(0xFFEF5350),
                            textColor = Color.White,
                            settings = settings
                        )
                    }
                }
            }

            // Position selector (Camera cutout / status bar + 4 corners)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pill Position",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Place beside your camera cutout in the status bar, dead center, or in any screen corner.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CornerChip(
                        corner = OverlayCorner.TOP_CUTOUT_LEFT,
                        selected = settings.corner == OverlayCorner.TOP_CUTOUT_LEFT,
                        onSelect = onCornerChange,
                        modifier = Modifier.weight(1f)
                    )
                    CornerChip(
                        corner = OverlayCorner.TOP_CUTOUT_RIGHT,
                        selected = settings.corner == OverlayCorner.TOP_CUTOUT_RIGHT,
                        onSelect = onCornerChange,
                        modifier = Modifier.weight(1f)
                    )
                }
                CornerChip(
                    corner = OverlayCorner.TOP_CENTER,
                    selected = settings.corner == OverlayCorner.TOP_CENTER,
                    onSelect = onCornerChange,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CornerChip(
                        corner = OverlayCorner.TOP_LEFT,
                        selected = settings.corner == OverlayCorner.TOP_LEFT,
                        onSelect = onCornerChange,
                        modifier = Modifier.weight(1f)
                    )
                    CornerChip(
                        corner = OverlayCorner.TOP_RIGHT,
                        selected = settings.corner == OverlayCorner.TOP_RIGHT,
                        onSelect = onCornerChange,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CornerChip(
                        corner = OverlayCorner.BOTTOM_LEFT,
                        selected = settings.corner == OverlayCorner.BOTTOM_LEFT,
                        onSelect = onCornerChange,
                        modifier = Modifier.weight(1f)
                    )
                    CornerChip(
                        corner = OverlayCorner.BOTTOM_RIGHT,
                        selected = settings.corner == OverlayCorner.BOTTOM_RIGHT,
                        onSelect = onCornerChange,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Pill size
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pill Size",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PillSize.entries.forEach { size ->
                        FilterChip(
                            selected = settings.pillSize == size,
                            onClick = { onPillSizeChange(size) },
                            label = { Text(size.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Opacity slider
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Opacity",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${(settings.opacity * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = settings.opacity,
                    onValueChange = onOpacityChange,
                    valueRange = 0.3f..1.0f
                )
            }

            // Overtime behavior
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Count Negative Overtime",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (settings.overtimeBehavior == OvertimeBehavior.COUNT_NEGATIVE) {
                            "Shows -02:15 when you exceed your daily limit"
                        } else {
                            "Stops at 00:00 in red when your daily limit is reached"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.overtimeBehavior == OvertimeBehavior.COUNT_NEGATIVE,
                    onCheckedChange = { checked ->
                        onOvertimeBehaviorChange(
                            if (checked) OvertimeBehavior.COUNT_NEGATIVE else OvertimeBehavior.STOP_AT_ZERO
                        )
                    }
                )
            }

            // Notification visibility option
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp)
                ) {
                    Text(
                        text = "Hide Status Notification",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Toggle off in Android Settings to hide the service notification while keeping the pill running.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(onClick = onHideNotificationClick) {
                    Text("Manage")
                }
            }

            // Pro status card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isPro) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isPro) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = if (isPro) "Pro Active" else "Upgrade to Pro ($formattedPrice)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isPro) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    Text(
                        text = if (isPro) {
                            "Thank you for supporting Timer Pill! Unlimited app timers are unlocked."
                        } else {
                            "One-time $formattedPrice unlock for unlimited app timers. No subscriptions, no ads."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isPro) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (!isPro) {
                            Button(
                                onClick = onUpgradeClick,
                                enabled = !isPurchaseInProgress,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Upgrade ($formattedPrice)")
                            }
                        }
                        OutlinedButton(
                            onClick = onRestoreClick,
                            enabled = !isPurchaseInProgress,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Restore Purchase")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CornerChip(
    corner: OverlayCorner,
    selected: Boolean,
    onSelect: (OverlayCorner) -> Unit,
    modifier: Modifier = Modifier
) {
    FilterChip(
        selected = selected,
        onClick = { onSelect(corner) },
        label = { Text(corner.label) },
        modifier = modifier
    )
}

@Composable
private fun PreviewPill(
    text: String,
    bgColor: Color,
    borderColor: Color,
    textColor: Color,
    settings: OverlaySettings
) {
    val shape = RoundedCornerShape(percent = 50)
    Box(
        modifier = Modifier
            .alpha(settings.opacity)
            .background(color = bgColor, shape = shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .padding(
                horizontal = settings.pillSize.horizontalPaddingDp.dp,
                vertical = settings.pillSize.verticalPaddingDp.dp
            )
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = settings.pillSize.textSizeSp.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium
        )
    }
}

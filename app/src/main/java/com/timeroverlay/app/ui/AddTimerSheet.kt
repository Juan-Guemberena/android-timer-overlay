package com.timeroverlay.app.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.timeroverlay.app.util.InstalledAppInfo

private val QUICK_PICK_MINUTES = listOf(
    15 to "15m",
    30 to "30m",
    45 to "45m",
    60 to "1h",
    120 to "2h"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTimerSheet(
    installedApps: List<InstalledAppInfo>,
    isLoadingApps: Boolean,
    alreadyTrackedPackages: Set<String>,
    editingPackageName: String?,
    initialLimitSeconds: Long?,
    onSave: (packageName: String, dailyLimitSeconds: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditing = editingPackageName != null

    var selectedPackage by remember(editingPackageName) { mutableStateOf(editingPackageName) }
    var searchQuery by remember { mutableStateOf("") }

    val initialTotalMinutes = ((initialLimitSeconds ?: 1800L) / 60L).toInt().coerceAtLeast(1)
    var selectedMinutes by remember(initialLimitSeconds) { mutableIntStateOf(initialTotalMinutes) }
    var hoursText by remember(initialLimitSeconds) {
        mutableStateOf((initialTotalMinutes / 60).takeIf { it > 0 }?.toString() ?: "")
    }
    var minutesText by remember(initialLimitSeconds) {
        mutableStateOf((initialTotalMinutes % 60).toString())
    }

    val filteredApps = remember(installedApps, searchQuery, alreadyTrackedPackages, editingPackageName) {
        val query = searchQuery.trim().lowercase()
        installedApps.filter { app ->
            val available = (app.packageName == editingPackageName) ||
                (app.packageName !in alreadyTrackedPackages)
            val matchesQuery = query.isEmpty() ||
                app.label.lowercase().contains(query) ||
                app.packageName.lowercase().contains(query)
            available && matchesQuery
        }
    }

    val editingAppLabel = remember(installedApps, editingPackageName) {
        installedApps.firstOrNull { it.packageName == editingPackageName }?.label ?: editingPackageName
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isEditing) "Edit Timer — $editingAppLabel" else "Add App Timer",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!isEditing) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search installed apps...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null
                        )
                    }
                )

                if (isLoadingApps) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                    ) {
                        items(filteredApps, key = { it.packageName }) { app ->
                            val isSelected = selectedPackage == app.packageName
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPackage = app.packageName }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AppIconImage(
                                    packageName = app.packageName,
                                    drawable = app.icon,
                                    modifier = Modifier.size(36.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = app.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            )
                        }
                    }
                }
            }

            Text(
                text = "Daily Limit",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QUICK_PICK_MINUTES.forEach { (mins, label) ->
                    FilterChip(
                        selected = selectedMinutes == mins,
                        onClick = {
                            selectedMinutes = mins
                            hoursText = (mins / 60).takeIf { it > 0 }?.toString() ?: ""
                            minutesText = (mins % 60).toString()
                        },
                        label = { Text(label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(2)
                        hoursText = digits
                        val h = digits.toIntOrNull() ?: 0
                        val m = minutesText.toIntOrNull() ?: 0
                        selectedMinutes = (h * 60 + m).coerceAtMost(24 * 60)
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("Hours") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                OutlinedTextField(
                    value = minutesText,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(3)
                        minutesText = digits
                        val h = hoursText.toIntOrNull() ?: 0
                        val m = digits.toIntOrNull() ?: 0
                        selectedMinutes = (h * 60 + m).coerceAtMost(24 * 60)
                    },
                    modifier = Modifier.weight(1f),
                    label = { Text("Minutes") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            }

            val canSave = selectedPackage != null && selectedMinutes >= 1

            Button(
                onClick = {
                    val pkg = selectedPackage ?: return@Button
                    onSave(pkg, selectedMinutes * 60L)
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isEditing) "Update Timer" else "Save Timer")
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun AppIconImage(
    packageName: String,
    drawable: Drawable?,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(packageName, drawable) {
        drawable?.let {
            runCatching { it.toBitmap(width = 96, height = 96).asImageBitmap() }.getOrNull()
        }
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = modifier
        )
    } else {
        Icon(
            imageVector = Icons.Rounded.Apps,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier
        )
    }
}

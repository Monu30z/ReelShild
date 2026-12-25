package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircleFilled
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberCautionTertiary
import com.example.ui.theme.FacebookBlue
import com.example.ui.theme.InstagramMagenta
import com.example.ui.theme.RedditOrange
import com.example.ui.theme.SnapchatGold
import com.example.ui.theme.TikTokCyan
import com.example.ui.theme.YouTubeCrimson
import kotlinx.coroutines.delay

data class PlatformVisualStyle(
    val accentColor: Color,
    val icon: ImageVector,
    val shortBadge: String
)

fun getPlatformVisualStyle(platformId: String): PlatformVisualStyle {
    return when (platformId) {
        "instagram_reels" -> PlatformVisualStyle(
            accentColor = InstagramMagenta,
            icon = Icons.Filled.VideoLibrary,
            shortBadge = "IG"
        )
        "youtube_shorts" -> PlatformVisualStyle(
            accentColor = YouTubeCrimson,
            icon = Icons.Filled.PlayCircleFilled,
            shortBadge = "YT"
        )
        "tiktok" -> PlatformVisualStyle(
            accentColor = TikTokCyan,
            icon = Icons.Filled.MusicNote,
            shortBadge = "TT"
        )
        "facebook_reels" -> PlatformVisualStyle(
            accentColor = FacebookBlue,
            icon = Icons.Filled.Public,
            shortBadge = "FB"
        )
        "snapchat_spotlight" -> PlatformVisualStyle(
            accentColor = SnapchatGold,
            icon = Icons.Filled.CameraAlt,
            shortBadge = "SC"
        )
        "task_lock_guard" -> PlatformVisualStyle(
            accentColor = AmberCautionTertiary,
            icon = Icons.Filled.AdminPanelSettings,
            shortBadge = "LOCK"
        )
        else -> PlatformVisualStyle(
            accentColor = RedditOrange,
            icon = Icons.Filled.Forum,
            shortBadge = "RD"
        )
    }
}

@Composable
fun PlatformAvatarBadge(
    platformId: String,
    modifier: Modifier = Modifier
) {
    val style = getPlatformVisualStyle(platformId)
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(style.accentColor.copy(alpha = 0.16f))
            .border(1.dp, style.accentColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = style.icon,
            contentDescription = style.shortBadge,
            tint = style.accentColor,
            modifier = Modifier.size(22.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StartFocusTaskDialog(
    initialPreventUninstall: Boolean,
    initialPreventClose: Boolean,
    initialBlockSocialHome: Boolean = true,
    isDeviceAdminActive: Boolean,
    onRequestEnableDeviceAdmin: () -> Unit,
    onDismiss: () -> Unit,
    onStartTask: (
        title: String,
        durationMinutes: Int,
        preventUninstall: Boolean,
        preventClose: Boolean,
        blockSocialHome: Boolean
    ) -> Unit
) {
    var taskTitle by remember { mutableStateOf("Deep Study") }
    var selectedMinutes by remember { mutableIntStateOf(30) }
    var useCustomTime by remember { mutableStateOf(false) }
    var customHoursText by remember { mutableStateOf("0") }
    var customMinutesText by remember { mutableStateOf("25") }
    var preventUninstall by remember { mutableStateOf(initialPreventUninstall) }
    var preventClose by remember { mutableStateOf(initialPreventClose) }
    var blockSocialHome by remember { mutableStateOf(initialBlockSocialHome) }

    val quickTitles = listOf("Deep Study", "Work Sprint", "Exam Prep", "Reading", "Sleep")
    val durationOptions = listOf(15, 30, 45, 60, 120)
    val customTotalMinutes = ((customHoursText.toIntOrNull() ?: 0) * 60) +
        (customMinutesText.toIntOrNull() ?: 0)
    val effectiveMinutes = if (useCustomTime) {
        customTotalMinutes.coerceIn(0, 1440)
    } else {
        selectedMinutes
    }
    val isDurationValid = effectiveMinutes >= 1

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Start Locked Task",
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Start Locked Focus Task",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Lock distracting social apps and protect ReelShield until your timer finishes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = taskTitle,
                    onValueChange = { taskTitle = it },
                    label = { Text("Task Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_lock_title_input")
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickTitles.forEach { preset ->
                        FilterChip(
                            selected = taskTitle == preset,
                            onClick = { taskTitle = preset },
                            label = { Text(preset) },
                            modifier = Modifier.testTag("task_preset_$preset")
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Lock Duration",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Text(
                            text = if (isDurationValid) {
                                formatTaskDuration(effectiveMinutes)
                            } else {
                                "Min 1 min"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isDurationValid) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.testTag("task_duration_summary")
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        durationOptions.forEach { mins ->
                            val label = if (mins >= 60) "${mins / 60} hr" else "$mins min"
                            FilterChip(
                                selected = !useCustomTime && selectedMinutes == mins,
                                onClick = {
                                    useCustomTime = false
                                    selectedMinutes = mins
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("task_duration_${mins}m")
                            )
                        }
                        FilterChip(
                            selected = useCustomTime,
                            onClick = {
                                if (!useCustomTime) {
                                    customHoursText = (selectedMinutes / 60).toString()
                                    customMinutesText = (selectedMinutes % 60).toString()
                                }
                                useCustomTime = true
                            },
                            label = { Text("Custom") },
                            modifier = Modifier.testTag("task_duration_custom")
                        )
                    }

                    AnimatedVisibility(visible = useCustomTime) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customHoursText,
                                onValueChange = { input ->
                                    val digits = input.filter { it.isDigit() }.take(2)
                                    val parsed = digits.toIntOrNull()
                                    if (digits.isEmpty() || (parsed != null && parsed <= 24)) {
                                        customHoursText = digits
                                    }
                                },
                                label = { Text("Hours (0–24)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("task_custom_hours_input")
                            )
                            OutlinedTextField(
                                value = customMinutesText,
                                onValueChange = { input ->
                                    val digits = input.filter { it.isDigit() }.take(2)
                                    val parsed = digits.toIntOrNull()
                                    if (digits.isEmpty() || (parsed != null && parsed <= 59)) {
                                        customMinutesText = digits
                                    }
                                },
                                label = { Text("Minutes (0–59)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("task_custom_minutes_input")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Block Uninstall & Force Stop",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (isDeviceAdminActive) {
                                "Device Admin protection is ready"
                            } else {
                                "Uses Accessibility + Device Admin"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDeviceAdminActive) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preventUninstall,
                        onCheckedChange = { preventUninstall = it },
                        modifier = Modifier.testTag("task_prevent_uninstall_switch")
                    )
                }

                if (preventUninstall && !isDeviceAdminActive) {
                    TextButton(
                        onClick = onRequestEnableDeviceAdmin,
                        modifier = Modifier.testTag("dialog_enable_admin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Activate OS Uninstall Lock (Device Admin)")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Prevent Closing App",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Locks Back button until your task finishes",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preventClose,
                        onCheckedChange = { preventClose = it },
                        modifier = Modifier.testTag("task_prevent_close_switch")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Block Social Media Home Screens",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Blocks Instagram, YouTube, TikTok & more until timer ends",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = blockSocialHome,
                        onCheckedChange = { blockSocialHome = it },
                        modifier = Modifier.testTag("task_block_social_home_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onStartTask(
                        taskTitle,
                        effectiveMinutes.coerceIn(1, 1440),
                        preventUninstall,
                        preventClose,
                        blockSocialHome
                    )
                },
                enabled = isDurationValid,
                modifier = Modifier.testTag("confirm_start_task_lock_button")
            ) {
                Text("Start & Lock")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_start_task_lock_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

private fun formatTaskDuration(totalMinutes: Int): String {
    val hrs = totalMinutes / 60
    val mins = totalMinutes % 60
    return when {
        hrs > 0 && mins > 0 -> "$hrs hr $mins min"
        hrs > 0 -> "$hrs hr"
        else -> "$mins min"
    }
}

@Composable
fun EmergencyUnlockDialog(
    taskTitle: String,
    remainingSeconds: Int,
    onDismiss: () -> Unit,
    onConfirmUnlock: () -> Unit
) {
    val totalWait = 15
    var waitRemaining by remember { mutableIntStateOf(totalWait) }
    var confirmationText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        while (waitRemaining > 0) {
            delay(1000L)
            waitRemaining--
        }
    }

    val waitComplete = waitRemaining <= 0
    val phraseValid = confirmationText.trim().equals("END TASK", ignoreCase = true)
    val progress by animateFloatAsState(
        targetValue = 1f - (waitRemaining.toFloat() / totalWait.toFloat()),
        animationSpec = tween(durationMillis = 350),
        label = "unlock_wait_progress"
    )
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = "Emergency Unlock",
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Emergency Unlock",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "\"$taskTitle\" still has %02d:%02d left. Wait ${totalWait}s and type END TASK to release Uninstall & Close locks early."
                        .format(mins, secs),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(78.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(74.dp),
                        color = if (waitComplete) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.tertiary,
                        strokeWidth = 6.dp
                    )
                    Text(
                        text = if (waitComplete) "Ready" else "${waitRemaining}s",
                        style = MaterialTheme.typography.titleMedium,
                        color = if (waitComplete) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedTextField(
                    value = confirmationText,
                    onValueChange = { confirmationText = it },
                    label = { Text("Type END TASK") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("emergency_unlock_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmUnlock,
                enabled = waitComplete && phraseValid,
                modifier = Modifier.testTag("confirm_emergency_unlock_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = Color.White
                )
            ) {
                Text("Unlock Task")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_emergency_unlock_button")
            ) {
                Text("Stay Focused")
            }
        }
    )
}

@Composable
fun MindfulFrictionPauseDialog(
    onDismiss: () -> Unit,
    onConfirmPause: (minutes: Int) -> Unit
) {
    val totalCountdown = 3
    var remainingSeconds by remember { mutableIntStateOf(totalCountdown) }
    var selectedMinutes by remember { mutableIntStateOf(5) }

    LaunchedEffect(Unit) {
        while (remainingSeconds > 0) {
            delay(1000L)
            remainingSeconds--
        }
    }

    val breathComplete = remainingSeconds <= 0
    val progress by animateFloatAsState(
        targetValue = 1f - (remainingSeconds.toFloat() / totalCountdown.toFloat()),
        animationSpec = tween(durationMillis = 350),
        label = "breath_progress"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.SelfImprovement,
                    contentDescription = "Quick Pause",
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Take a Quick Break?",
                    style = MaterialTheme.typography.titleLarge
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Take one slow breath before pausing your Reel blocker. Protection will turn back on automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(84.dp)
                ) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(80.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 6.dp
                    )
                    Text(
                        text = if (breathComplete) "Ready" else "${remainingSeconds}s",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    listOf(5, 15, 30).forEach { mins ->
                        FilterChip(
                            selected = selectedMinutes == mins,
                            onClick = { selectedMinutes = mins },
                            label = { Text("$mins min") },
                            modifier = Modifier.testTag("pause_duration_${mins}m")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmPause(selectedMinutes) },
                enabled = breathComplete,
                modifier = Modifier.testTag("confirm_mindful_pause_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.tertiary,
                    contentColor = MaterialTheme.colorScheme.onTertiary
                )
            ) {
                Text("Pause for $selectedMinutes min")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_mindful_pause_button")
            ) {
                Text("Keep Blocking On")
            }
        }
    )
}

private data class QuickSchedulePreset(
    val title: String,
    val subtitle: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val daysCsv: String
)

@Composable
fun AddFocusScheduleDialog(
    onDismiss: () -> Unit,
    onSaveSchedule: (
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysCsv: String,
        isStrictLocked: Boolean
    ) -> Unit
) {
    val presets = remember {
        listOf(
            QuickSchedulePreset(
                title = "Morning Focus",
                subtitle = "08:00 – 12:00 • Weekdays",
                startHour = 8,
                startMinute = 0,
                endHour = 12,
                endMinute = 0,
                daysCsv = "Mon,Tue,Wed,Thu,Fri"
            ),
            QuickSchedulePreset(
                title = "Afternoon Work",
                subtitle = "13:00 – 17:30 • Weekdays",
                startHour = 13,
                startMinute = 0,
                endHour = 17,
                endMinute = 30,
                daysCsv = "Mon,Tue,Wed,Thu,Fri"
            ),
            QuickSchedulePreset(
                title = "Evening Study",
                subtitle = "19:00 – 21:30 • Every Day",
                startHour = 19,
                startMinute = 0,
                endHour = 21,
                endMinute = 30,
                daysCsv = "Mon,Tue,Wed,Thu,Fri,Sat,Sun"
            ),
            QuickSchedulePreset(
                title = "Late Night Sleep",
                subtitle = "22:30 – 07:00 • Every Day",
                startHour = 22,
                startMinute = 30,
                endHour = 7,
                endMinute = 0,
                daysCsv = "Mon,Tue,Wed,Thu,Fri,Sat,Sun"
            )
        )
    }
    var selectedPresetIndex by remember { mutableIntStateOf(0) }
    var lockUninstallAndClose by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Add Quiet Hours",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Pick a ready-made focus window in one tap:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                presets.forEachIndexed { index, preset ->
                    val isSelected = selectedPresetIndex == index
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else Color.Transparent,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .clickable { selectedPresetIndex = index }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("preset_schedule_$index"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lock Uninstall & Close",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Block uninstalling while schedule is active",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = lockUninstallAndClose,
                        onCheckedChange = { lockUninstallAndClose = it },
                        modifier = Modifier.testTag("schedule_strict_lock_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = presets[selectedPresetIndex]
                    onSaveSchedule(
                        chosen.title,
                        chosen.startHour,
                        chosen.startMinute,
                        chosen.endHour,
                        chosen.endMinute,
                        chosen.daysCsv,
                        lockUninstallAndClose
                    )
                },
                modifier = Modifier.testTag("save_schedule_confirm_button")
            ) {
                Text("Add Quiet Hours")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_schedule_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

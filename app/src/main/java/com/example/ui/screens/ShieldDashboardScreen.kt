package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PauseCircleFilled
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BlockMode
import com.example.data.PlatformRuleEntity
import com.example.service.ReelShieldDeviceAdminReceiver
import com.example.ui.ReelShieldUiState
import com.example.ui.components.PlatformAvatarBadge

@Composable
fun ShieldDashboardScreen(
    uiState: ReelShieldUiState,
    onToggleMasterShield: (Boolean) -> Unit,
    onRequestMindfulPause: () -> Unit,
    onResumeImmediately: () -> Unit,
    onOpenStartTask: () -> Unit,
    onOpenEmergencyUnlock: () -> Unit,
    onTogglePlatform: (PlatformRuleEntity, Boolean) -> Unit,
    onUpdateBlockMode: (PlatformRuleEntity, BlockMode, Int) -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isPaused = uiState.remainingPauseSeconds > 0

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                SimpleTopBar(
                    isDarkTheme = uiState.config.isDarkTheme,
                    onToggleDarkTheme = onToggleDarkTheme
                )
            }

            item {
                SimpleMasterShieldCard(
                    isMasterEnabled = uiState.config.isMasterShieldEnabled,
                    isPaused = isPaused,
                    isTaskLocked = uiState.isTaskLockActiveNow,
                    remainingPauseSeconds = uiState.remainingPauseSeconds,
                    totalReelsBlocked = uiState.totalReelsBlocked,
                    totalMinutesReclaimed = uiState.totalMinutesReclaimed,
                    onToggleMasterShield = onToggleMasterShield,
                    onRequestMindfulPause = onRequestMindfulPause,
                    onResumeImmediately = onResumeImmediately
                )
            }

            item {
                TaskLockProtectionCard(
                    uiState = uiState,
                    onEnableDeviceAdmin = { launchDeviceAdminSettings(context) },
                    onStartTaskClick = onOpenStartTask,
                    onEmergencyUnlockClick = onOpenEmergencyUnlock
                )
            }

            item {
                SimpleAccessibilityStatusBanner(
                    isConnected = uiState.isAccessibilityServiceEnabled,
                    onOpenSettings = { openAccessibilitySettings(context) }
                )
            }

            item {
                Column(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Blocked Apps",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Only Reels & Shorts are blocked normally. During a Focus Task, full app home screens are locked.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(uiState.platformRules, key = { it.platformId }) { rule ->
                SimpleAppControlCard(
                    rule = rule,
                    isTaskLocked = uiState.isTaskLockActiveNow,
                    onToggle = { enabled -> onTogglePlatform(rule, enabled) },
                    onUpdateMode = { mode, swipes -> onUpdateBlockMode(rule, mode, swipes) }
                )
            }

            item {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun SimpleTopBar(
    isDarkTheme: Boolean,
    onToggleDarkTheme: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "ReelShield",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "ReelShield",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Focus without endless Reels",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        IconButton(
            onClick = { onToggleDarkTheme(!isDarkTheme) },
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .testTag("theme_toggle_button")
        ) {
            Icon(
                imageVector = if (isDarkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                contentDescription = "Switch Theme",
                tint = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SimpleMasterShieldCard(
    isMasterEnabled: Boolean,
    isPaused: Boolean,
    isTaskLocked: Boolean,
    remainingPauseSeconds: Int,
    totalReelsBlocked: Int,
    totalMinutesReclaimed: Int,
    onToggleMasterShield: (Boolean) -> Unit,
    onRequestMindfulPause: () -> Unit,
    onResumeImmediately: () -> Unit
) {
    val statusColor = when {
        !isMasterEnabled -> MaterialTheme.colorScheme.error
        isPaused -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = statusColor.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.large
            )
            .testTag("hero_shield_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_shield_hero_1795805567978),
                contentDescription = "ReelShield Hero",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC070C17),
                                Color(0xF00B1325),
                                MaterialTheme.colorScheme.surface
                            )
                        )
                    )
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !isMasterEnabled -> stringResource(R.string.shield_inactive_title)
                                isPaused -> {
                                    val mins = remainingPauseSeconds / 60
                                    val secs = remainingPauseSeconds % 60
                                    "Paused • %02d:%02d".format(mins, secs)
                                }
                                else -> stringResource(R.string.shield_active_title)
                            },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = when {
                                !isMasterEnabled -> "Turn on to block distracting Reels & Shorts."
                                isTaskLocked -> "Locked ON until your focus task ends."
                                isPaused -> "Resumes blocking automatically soon."
                                else -> "Short-form feeds are blocked automatically."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFCBD5E1)
                        )
                    }

                    Switch(
                        checked = isMasterEnabled,
                        onCheckedChange = onToggleMasterShield,
                        modifier = Modifier.testTag("master_shield_switch")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HeroStatChip(
                        label = "Blocked",
                        value = "$totalReelsBlocked",
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    HeroStatChip(
                        label = "Time Saved",
                        value = "${totalMinutesReclaimed}m",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }

                when {
                    isPaused -> {
                        Button(
                            onClick = onResumeImmediately,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("resume_shield_button")
                        ) {
                            Icon(imageVector = Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Resume Blocking")
                        }
                    }
                    isMasterEnabled -> {
                        FilledTonalButton(
                            onClick = onRequestMindfulPause,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("mindful_pause_button")
                        ) {
                            Icon(
                                imageVector = if (isTaskLocked) Icons.Filled.Lock else Icons.Filled.PauseCircleFilled,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (isTaskLocked) "Pause Locked" else "Pause for 5 Minutes")
                        }
                    }
                    else -> {
                        Button(
                            onClick = { onToggleMasterShield(true) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("activate_shield_cta")
                        ) {
                            Icon(imageVector = Icons.Filled.Bolt, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Turn On Protection")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroStatChip(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFCBD5E1)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = accentColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun TaskLockProtectionCard(
    uiState: ReelShieldUiState,
    onEnableDeviceAdmin: () -> Unit,
    onStartTaskClick: () -> Unit,
    onEmergencyUnlockClick: () -> Unit
) {
    val isLocked = uiState.isTaskLockActiveNow
    val accentColor = if (isLocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (isLocked) 1.5.dp else 1.dp,
                color = accentColor.copy(alpha = if (isLocked) 0.65f else 0.25f),
                shape = MaterialTheme.shapes.large
            )
            .testTag("task_lock_card"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isLocked) {
                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.38f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = "Focus Task Lock",
                            tint = accentColor,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = when {
                                uiState.isTaskTimerActive ->
                                    uiState.config.activeTaskTitle.ifBlank { "Focus Task" }
                                uiState.activeLockedSchedule != null ->
                                    uiState.activeLockedSchedule.title
                                else -> "Focus Task Lock"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                uiState.isTaskTimerActive -> {
                                    val parts = buildList {
                                        if (uiState.config.blockSocialHomeOnTask) add("social apps")
                                        if (uiState.config.preventUninstallOnTask) add("uninstall")
                                        if (uiState.config.preventCloseOnTask) add("closing")
                                    }
                                    if (parts.isEmpty()) "Task timer active"
                                    else "Locked: ${parts.joinToString(", ")}"
                                }
                                uiState.activeLockedSchedule != null ->
                                    "Quiet Hours ${uiState.activeLockedSchedule.formattedTimeRange()} active"
                                else -> "Block social app home screens & prevent uninstall until finished."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (uiState.isTaskTimerActive) {
                    val mins = uiState.remainingTaskSeconds / 60
                    val secs = uiState.remainingTaskSeconds % 60
                    Text(
                        text = "%02d:%02d".format(mins, secs),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
            }

            if (uiState.isTaskTimerActive && uiState.config.activeTaskTotalMinutes > 0) {
                val totalSecs = (uiState.config.activeTaskTotalMinutes * 60).coerceAtLeast(1)
                val progress = (1f - uiState.remainingTaskSeconds.toFloat() / totalSecs.toFloat())
                    .coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            if (isLocked) {
                if (uiState.isTaskTimerActive) {
                    OutlinedButton(
                        onClick = onEmergencyUnlockClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("emergency_unlock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Emergency Unlock")
                    }
                }
            } else {
                Button(
                    onClick = onStartTaskClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("start_locked_task_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start Focus Task")
                }

                if (!uiState.isDeviceAdminActive) {
                    TextButton(
                        onClick = onEnableDeviceAdmin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("enable_device_admin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AdminPanelSettings,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Enable Uninstall Lock (Device Admin)")
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleAccessibilityStatusBanner(
    isConnected: Boolean,
    onOpenSettings: () -> Unit
) {
    if (isConnected) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.accessibility_connected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            TextButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("enable_accessibility_button")
            ) {
                Text("Settings")
            }
        }
    } else {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                    MaterialTheme.shapes.medium
                ),
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccessibilityNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = stringResource(R.string.accessibility_needed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("enable_accessibility_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Text(stringResource(R.string.open_accessibility_settings))
                }
            }
        }
    }
}

@Composable
private fun SimpleAppControlCard(
    rule: PlatformRuleEntity,
    isTaskLocked: Boolean,
    onToggle: (Boolean) -> Unit,
    onUpdateMode: (BlockMode, Int) -> Unit
) {
    val currentMode = BlockMode.fromName(rule.blockMode)
    val isQuotaMode = currentMode == BlockMode.SCROLL_QUOTA

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("platform_card_${rule.platformId}"),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    PlatformAvatarBadge(platformId = rule.platformId)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = rule.platformName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = rule.keepsSafeDescription,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Switch(
                    checked = rule.isEnabled,
                    onCheckedChange = onToggle,
                    enabled = !(isTaskLocked && rule.isEnabled),
                    modifier = Modifier.testTag("dashboard_toggle_${rule.platformId}")
                )
            }

            if (rule.isEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeOptionChip(
                        label = "Instant",
                        selected = !isQuotaMode,
                        onClick = { onUpdateMode(BlockMode.INSTANT_BLOCK, rule.maxSwipesPerSession) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_${rule.platformId}_INSTANT_BLOCK")
                    )

                    ModeOptionChip(
                        label = "${rule.maxSwipesPerSession} Swipes",
                        selected = isQuotaMode,
                        onClick = { onUpdateMode(BlockMode.SCROLL_QUOTA, rule.maxSwipesPerSession) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_${rule.platformId}_SCROLL_QUOTA")
                    )

                    if (isQuotaMode) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            IconButton(
                                onClick = {
                                    onUpdateMode(
                                        BlockMode.SCROLL_QUOTA,
                                        (rule.maxSwipesPerSession - 1).coerceAtLeast(1)
                                    )
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("decrement_quota_${rule.platformId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Remove,
                                    contentDescription = "Fewer Swipes",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    onUpdateMode(
                                        BlockMode.SCROLL_QUOTA,
                                        (rule.maxSwipesPerSession + 1).coerceAtMost(20)
                                    )
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("increment_quota_${rule.platformId}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "More Swipes",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            )
            .border(
                width = 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun launchDeviceAdminSettings(context: Context) {
    try {
        val intent = ReelShieldDeviceAdminReceiver.createActivationIntent(context).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            // Ignore in headless environments
        }
    }
}

private fun openAccessibilitySettings(context: Context) {
    try {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        // Ignore in headless environments
    }
}

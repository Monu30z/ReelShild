package com.example

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppDatabase
import com.example.data.FocusScheduleEntity
import com.example.data.ShieldPreferencesManager
import com.example.ui.components.EmergencyUnlockDialog
import com.example.ui.components.PlatformAvatarBadge
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Calendar

/**
 * Full-screen blocker shown immediately when the user opens a monitored social media app
 * while a Focus Task timer or strict-locked Quiet Hours schedule is active.
 */
class SocialAppBlockedActivity : ComponentActivity() {

    private var blockedPlatformIdState by mutableStateOf("instagram_reels")
    private var blockedAppNameState by mutableStateOf("Social Media App")
    private var blockReasonState by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        readExtras(intent)

        val prefs = ShieldPreferencesManager(applicationContext)
        val dao = AppDatabase.getInstance(applicationContext).reelShieldDao()

        setContent {
            val config by prefs.configFlow.collectAsStateWithLifecycle()
            val schedules by dao.observeFocusSchedules().collectAsStateWithLifecycle(initialValue = emptyList())

            MyApplicationTheme(darkTheme = config.isDarkTheme) {
                SocialAppBlockedScreen(
                    platformId = blockedPlatformIdState,
                    appName = blockedAppNameState,
                    fallbackReason = blockReasonState,
                    activeTaskTitle = config.activeTaskTitle.ifBlank { "Focus Task" },
                    activeTaskEndMillis = config.activeTaskEndEpochMillis,
                    activeTaskTotalMinutes = config.activeTaskTotalMinutes,
                    schedules = schedules,
                    onReturnToReelShield = {
                        val mainIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                        }
                        startActivity(mainIntent)
                        finish()
                    },
                    onEmergencyUnlockConfirmed = {
                        prefs.clearFocusTaskLock()
                        finish()
                    },
                    onCloseAfterUnlock = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readExtras(intent)
    }

    private fun readExtras(intent: Intent?) {
        blockedPlatformIdState = intent?.getStringExtra(EXTRA_PLATFORM_ID) ?: "instagram_reels"
        blockedAppNameState = intent?.getStringExtra(EXTRA_APP_NAME) ?: "Social Media App"
        blockReasonState = intent?.getStringExtra(EXTRA_REASON) ?: ""
    }

    companion object {
        const val EXTRA_PLATFORM_ID = "extra_platform_id"
        const val EXTRA_APP_NAME = "extra_app_name"
        const val EXTRA_REASON = "extra_reason"

        fun createIntent(
            context: Context,
            platformId: String,
            appName: String,
            reason: String
        ): Intent {
            return Intent(context, SocialAppBlockedActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                )
                putExtra(EXTRA_PLATFORM_ID, platformId)
                putExtra(EXTRA_APP_NAME, appName)
                putExtra(EXTRA_REASON, reason)
            }
        }
    }
}

@Composable
private fun SocialAppBlockedScreen(
    platformId: String,
    appName: String,
    fallbackReason: String,
    activeTaskTitle: String,
    activeTaskEndMillis: Long,
    activeTaskTotalMinutes: Int,
    schedules: List<FocusScheduleEntity>,
    onReturnToReelShield: () -> Unit,
    onEmergencyUnlockConfirmed: () -> Unit,
    onCloseAfterUnlock: () -> Unit
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showEmergencyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            nowMillis = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val isTaskTimerActive = activeTaskEndMillis > nowMillis
    val remainingSeconds = if (isTaskTimerActive) {
        ((activeTaskEndMillis - nowMillis) / 1000L).toInt().coerceAtLeast(0)
    } else {
        0
    }
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val activeLockedSchedule = schedules.firstOrNull {
        it.isEnabled &&
            it.isStrictLocked &&
            it.isCurrentlyActive(
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE)
            )
    }
    val isStillBlocked = isTaskTimerActive || activeLockedSchedule != null

    // Prevent Back button from dropping the user back into the blocked social media home screen
    BackHandler(enabled = isStillBlocked) {
        onReturnToReelShield()
    }

    if (showEmergencyDialog) {
        EmergencyUnlockDialog(
            taskTitle = activeTaskTitle,
            remainingSeconds = remainingSeconds,
            onDismiss = { showEmergencyDialog = false },
            onConfirmUnlock = {
                showEmergencyDialog = false
                onEmergencyUnlockConfirmed()
            }
        )
    }

    val accentColor = if (isStillBlocked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val totalSeconds = (activeTaskTotalMinutes * 60).coerceAtLeast(1)
    val taskProgress = if (isTaskTimerActive) {
        (1f - remainingSeconds.toFloat() / totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.22f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background
                        )
                    )
                )
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .border(2.dp, accentColor.copy(alpha = 0.65f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isStillBlocked) Icons.Filled.Lock else Icons.Filled.CheckCircle,
                        contentDescription = if (isStillBlocked) "App Home Screen Blocked" else "Unlocked",
                        tint = accentColor,
                        modifier = Modifier.size(42.dp)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (isStillBlocked) {
                            stringResource(R.string.blocked_home_title)
                        } else {
                            stringResource(R.string.blocked_home_unlocked_title)
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = when {
                            isTaskTimerActive ->
                                "$appName is locked until \"$activeTaskTitle\" is completed."
                            activeLockedSchedule != null ->
                                "$appName is locked during \"${activeLockedSchedule.title}\" (${activeLockedSchedule.formattedTimeRange()})."
                            fallbackReason.isNotBlank() && isStillBlocked -> fallbackReason
                            else ->
                                "Your focus session is complete. You can now return to $appName or head back to ReelShield."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PlatformAvatarBadge(platformId = platformId)
                            Column {
                                Text(
                                    text = appName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isStillBlocked) "Home Screen Access Locked" else "Access Restored",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = accentColor
                                )
                            }
                        }

                        if (isTaskTimerActive) {
                            Text(
                                text = "%02d:%02d".format(mins, secs),
                                style = MaterialTheme.typography.displayMedium,
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                modifier = Modifier.testTag("blocked_home_countdown_text")
                            )
                            LinearProgressIndicator(
                                progress = { taskProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape),
                                color = accentColor,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Text(
                                text = "Remaining time for \"$activeTaskTitle\"",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (activeLockedSchedule != null) {
                            Text(
                                text = activeLockedSchedule.formattedTimeRange(),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                            Text(
                                text = "Locked until your Quiet Hours window ends",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isStillBlocked) {
                        Button(
                            onClick = onReturnToReelShield,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("blocked_home_return_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(imageVector = Icons.Filled.Shield, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.blocked_home_return_button))
                        }

                        if (isTaskTimerActive) {
                            OutlinedButton(
                                onClick = { showEmergencyDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("blocked_home_emergency_unlock_button")
                            ) {
                                Icon(imageVector = Icons.Filled.LockOpen, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.blocked_home_emergency_button))
                            }
                        }
                    } else {
                        Button(
                            onClick = onCloseAfterUnlock,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("blocked_home_done_button")
                        ) {
                            Icon(imageVector = Icons.Filled.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.blocked_home_close_button))
                        }
                    }
                }
            }
        }
    }
}

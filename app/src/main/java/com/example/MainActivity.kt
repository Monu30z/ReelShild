package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.service.ReelShieldDeviceAdminReceiver
import com.example.ui.AppDestination
import com.example.ui.ReelShieldViewModel
import com.example.ui.components.AddFocusScheduleDialog
import com.example.ui.components.EmergencyUnlockDialog
import com.example.ui.components.MindfulFrictionPauseDialog
import com.example.ui.components.StartFocusTaskDialog
import com.example.ui.screens.ActivityAndQuietHoursScreen
import com.example.ui.screens.ShieldDashboardScreen
import com.example.ui.theme.MyApplicationTheme

data class NavBarDestinationItem(
    val destination: AppDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val viewModel: ReelShieldViewModel = viewModel(
                factory = ReelShieldViewModel.provideFactory(context)
            )
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            MyApplicationTheme(darkTheme = uiState.config.isDarkTheme) {
                ReelShieldApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun ReelShieldApp(viewModel: ReelShieldViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentDestination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val showMindfulPauseDialog by viewModel.showMindfulPauseDialog.collectAsStateWithLifecycle()
    val showAddScheduleDialog by viewModel.showAddScheduleDialog.collectAsStateWithLifecycle()
    val showStartTaskDialog by viewModel.showStartTaskDialog.collectAsStateWithLifecycle()
    val showEmergencyUnlockDialog by viewModel.showEmergencyUnlockDialog.collectAsStateWithLifecycle()
    val lockFeedbackMessage by viewModel.lockFeedbackMessage.collectAsStateWithLifecycle()

    LaunchedEffect(lockFeedbackMessage) {
        val msg = lockFeedbackMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearLockFeedbackMessage()
    }

    // Prevent Back-to-close on home screen while a locked Focus Task or schedule is active
    BackHandler(
        enabled = currentDestination == AppDestination.SHIELD_DASHBOARD &&
            uiState.isTaskLockActiveNow &&
            uiState.config.preventCloseOnTask
    ) {
        val msg = if (uiState.isTaskTimerActive) {
            val mins = uiState.remainingTaskSeconds / 60
            val secs = uiState.remainingTaskSeconds % 60
            "Closing locked (%02d:%02d left). Use Emergency Unlock if urgent.".format(mins, secs)
        } else {
            "Closing locked during \"${uiState.activeLockedSchedule?.title ?: "Quiet Hours"}\"."
        }
        viewModel.notifyLockedActionBlocked(msg)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemProtectionStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val navItems = listOf(
        NavBarDestinationItem(
            destination = AppDestination.SHIELD_DASHBOARD,
            labelRes = R.string.nav_dashboard,
            selectedIcon = Icons.Filled.Shield,
            unselectedIcon = Icons.Outlined.Shield,
            testTag = "nav_tab_dashboard"
        ),
        NavBarDestinationItem(
            destination = AppDestination.ANALYTICS_LOG,
            labelRes = R.string.nav_activity,
            selectedIcon = Icons.Filled.BarChart,
            unselectedIcon = Icons.Outlined.BarChart,
            testTag = "nav_tab_analytics"
        )
    )

    if (showMindfulPauseDialog) {
        MindfulFrictionPauseDialog(
            onDismiss = viewModel::dismissMindfulPauseDialog,
            onConfirmPause = viewModel::confirmMindfulPause
        )
    }

    if (showAddScheduleDialog) {
        AddFocusScheduleDialog(
            onDismiss = viewModel::dismissAddScheduleDialog,
            onSaveSchedule = viewModel::addSchedule
        )
    }

    if (showStartTaskDialog) {
        StartFocusTaskDialog(
            initialPreventUninstall = uiState.config.preventUninstallOnTask,
            initialPreventClose = uiState.config.preventCloseOnTask,
            initialBlockSocialHome = uiState.config.blockSocialHomeOnTask,
            isDeviceAdminActive = uiState.isDeviceAdminActive,
            onRequestEnableDeviceAdmin = {
                try {
                    context.startActivity(ReelShieldDeviceAdminReceiver.createActivationIntent(context))
                } catch (_: Exception) {
                    viewModel.notifyLockedActionBlocked("Device Admin settings unavailable on this device.")
                }
            },
            onDismiss = viewModel::dismissStartTaskDialog,
            onStartTask = viewModel::startFocusTask
        )
    }

    if (showEmergencyUnlockDialog) {
        EmergencyUnlockDialog(
            taskTitle = uiState.config.activeTaskTitle.ifBlank { "Focus Task" },
            remainingSeconds = uiState.remainingTaskSeconds,
            onDismiss = viewModel::dismissEmergencyUnlockDialog,
            onConfirmUnlock = viewModel::confirmEmergencyUnlock
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedScreen = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isExpandedScreen) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val isSelected = currentDestination == item.destination
                            val label = stringResource(item.labelRes)
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedScreen) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        navItems.forEach { item ->
                            val isSelected = currentDestination == item.destination
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = isSelected,
                                onClick = { viewModel.navigateTo(item.destination) },
                                icon = {
                                    Icon(
                                        imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentDestination) {
                        AppDestination.ANALYTICS_LOG -> {
                            ActivityAndQuietHoursScreen(
                                totalReelsBlocked = uiState.totalReelsBlocked,
                                totalMinutesReclaimed = uiState.totalMinutesReclaimed,
                                blockedUninstallAttempts = uiState.blockedUninstallAttempts,
                                schedules = uiState.focusSchedules,
                                events = uiState.blockEvents,
                                onOpenAddSchedule = viewModel::openAddScheduleDialog,
                                onToggleSchedule = viewModel::toggleSchedule,
                                onDeleteSchedule = viewModel::deleteSchedule,
                                onClearHistory = viewModel::clearInterceptionHistory,
                                onBackToDashboard = {
                                    viewModel.navigateTo(AppDestination.SHIELD_DASHBOARD)
                                }
                            )
                        }
                        AppDestination.SHIELD_DASHBOARD -> {
                            ShieldDashboardScreen(
                                uiState = uiState,
                                onToggleMasterShield = viewModel::setMasterShieldEnabled,
                                onRequestMindfulPause = viewModel::requestMindfulPause,
                                onResumeImmediately = viewModel::resumeShieldImmediately,
                                onOpenStartTask = viewModel::openStartTaskDialog,
                                onOpenEmergencyUnlock = viewModel::openEmergencyUnlockDialog,
                                onTogglePlatform = viewModel::togglePlatformRule,
                                onUpdateBlockMode = viewModel::updatePlatformBlockMode,
                                onToggleDarkTheme = viewModel::setDarkTheme
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.screens.ChimeHomeScreen
import com.example.ui.screens.ChimeSettingsScreen

private enum class TokineDestination {
    HOME,
    SETTINGS,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TokineChimeApp(
    viewModel: ChimeViewModel = viewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var currentDestination by rememberSaveable { mutableStateOf(TokineDestination.HOME) }

    BackHandler(enabled = currentDestination != TokineDestination.HOME) {
        currentDestination = TokineDestination.HOME
    }

    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED,
        )
    }

    var pendingStartAfterPermission by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
        if (pendingStartAfterPermission) {
            pendingStartAfterPermission = false
            // Foreground Service still runs accurately even if the user declines status notifications
            viewModel.startService()
        }
    }

    val handleToggleService: () -> Unit = {
        if (uiState.isServiceRunning) {
            viewModel.stopService()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            pendingStartAfterPermission = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startService()
        }
    }

    val handleRequestPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingStartAfterPermission = false
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        NavigationBarItem(
                            selected = currentDestination == TokineDestination.HOME,
                            onClick = { currentDestination = TokineDestination.HOME },
                            icon = {
                                Icon(
                                    imageVector = if (currentDestination == TokineDestination.HOME) {
                                        Icons.Rounded.NotificationsActive
                                    } else {
                                        Icons.Outlined.Notifications
                                    },
                                    contentDescription = stringResource(R.string.nav_chime),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_chime)) },
                            modifier = Modifier.testTag("nav_home_tab"),
                        )
                        NavigationBarItem(
                            selected = currentDestination == TokineDestination.SETTINGS,
                            onClick = { currentDestination = TokineDestination.SETTINGS },
                            icon = {
                                Icon(
                                    imageVector = if (currentDestination == TokineDestination.SETTINGS) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.nav_settings),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            modifier = Modifier.testTag("nav_settings_tab"),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        NavigationRailItem(
                            selected = currentDestination == TokineDestination.HOME,
                            onClick = { currentDestination = TokineDestination.HOME },
                            icon = {
                                Icon(
                                    imageVector = if (currentDestination == TokineDestination.HOME) {
                                        Icons.Rounded.NotificationsActive
                                    } else {
                                        Icons.Outlined.Notifications
                                    },
                                    contentDescription = stringResource(R.string.nav_chime),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_chime)) },
                            modifier = Modifier.testTag("nav_home_rail"),
                        )
                        NavigationRailItem(
                            selected = currentDestination == TokineDestination.SETTINGS,
                            onClick = { currentDestination = TokineDestination.SETTINGS },
                            icon = {
                                Icon(
                                    imageVector = if (currentDestination == TokineDestination.SETTINGS) {
                                        Icons.Rounded.Tune
                                    } else {
                                        Icons.Outlined.Tune
                                    },
                                    contentDescription = stringResource(R.string.nav_settings),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_settings)) },
                            modifier = Modifier.testTag("nav_settings_rail"),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                when (currentDestination) {
                    TokineDestination.HOME -> ChimeHomeScreen(
                        uiState = uiState,
                        showNotificationPermissionBanner = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !hasNotificationPermission,
                        onRequestNotificationPermission = handleRequestPermission,
                        onToggleService = handleToggleService,
                        onPreviewChime = { viewModel.previewChime() },
                        onSelectFrequency = { viewModel.selectFrequency(it) },
                        modifier = Modifier.weight(1f),
                    )

                    TokineDestination.SETTINGS -> ChimeSettingsScreen(
                        uiState = uiState,
                        onSelectTone = { viewModel.selectTone(it, playPreview = true) },
                        onPreviewTone = { viewModel.previewChime(toneOverride = it) },
                        onVolumeChange = { viewModel.updateVolume(it) },
                        onHourlyAccentChange = { viewModel.setHourlyAccent(it) },
                        onVibrationChange = { viewModel.setGentleVibration(it) },
                        onQuietHoursToggle = { viewModel.setQuietHoursEnabled(it) },
                        onAdjustQuietStart = { viewModel.adjustQuietStartHour(it) },
                        onAdjustQuietEnd = { viewModel.adjustQuietEndHour(it) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

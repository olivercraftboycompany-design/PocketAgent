package com.pocketagent.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketagent.app.service.AgentAccessibilityService
import com.pocketagent.app.service.FloatingOrbService
import com.pocketagent.app.ui.PocketAgentViewModel
import com.pocketagent.app.ui.screens.HomeScreen
import com.pocketagent.app.ui.screens.ModelManagerScreen
import com.pocketagent.app.ui.screens.PermissionsHubScreen
import com.pocketagent.app.ui.theme.AccentBlue
import com.pocketagent.app.ui.theme.AccentCyan
import com.pocketagent.app.ui.theme.AccentViolet
import com.pocketagent.app.ui.theme.PocketAgentTheme
import com.pocketagent.app.ui.theme.SurfaceCard
import com.pocketagent.app.ui.theme.SurfaceDeep
import com.pocketagent.app.ui.theme.TextPrimary
import com.pocketagent.app.ui.theme.TextSecondary

private enum class AppTab(val label: String) {
    HOME("Agent"),
    MODELS("Models"),
    PERMISSIONS("Permissions")
}

class MainActivity : ComponentActivity() {

    private var resumeRefreshTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            PocketAgentTheme {
                val vm: PocketAgentViewModel = viewModel()
                var currentTab by remember { mutableStateOf(AppTab.HOME) }

                val messages by vm.messages.collectAsState()
                val models by vm.models.collectAsState()
                val engineStatus by vm.engineStatus.collectAsState()
                val transferProgress by vm.transferProgress.collectAsState()
                val transferLabel by vm.transferLabel.collectAsState()
                val modelMessage by vm.modelMessage.collectAsState()

                val isLiveCallActive by FloatingOrbService.isRunning.collectAsState()
                val isMuted by FloatingOrbService.isMutedFlow.collectAsState()
                val orbState by FloatingOrbService.orbState.collectAsState()
                val isAccessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()

                val micPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    resumeRefreshTick.intValue++
                    if (granted) {
                        FloatingOrbService.start(this@MainActivity)
                    }
                }

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) {
                    resumeRefreshTick.intValue++
                }

                val ggufPickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        vm.importModelFromUri(uri)
                    }
                }

                val toggleLiveCall: () -> Unit = {
                    if (isLiveCallActive) {
                        FloatingOrbService.stop(this@MainActivity)
                    } else {
                        val hasMic = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasMic) {
                            FloatingOrbService.start(this@MainActivity)
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }

                Scaffold(
                    containerColor = SurfaceDeep,
                    topBar = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceDeep)
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "PocketAgent",
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    style = androidx.compose.ui.text.TextStyle(
                                        brush = Brush.horizontalGradient(
                                            listOf(AccentCyan, AccentBlue, AccentViolet)
                                        )
                                    )
                                )
                                Text(
                                    text = when (currentTab) {
                                        AppTab.HOME -> "On-device voice & action assistant"
                                        AppTab.MODELS -> "Local .gguf model manager"
                                        AppTab.PERMISSIONS -> "System access & safety hub"
                                    },
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    },
                    bottomBar = {
                        NavigationBar(containerColor = SurfaceCard) {
                            AppTab.entries.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentTab == tab,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = when (tab) {
                                                AppTab.HOME -> Icons.Default.AutoAwesome
                                                AppTab.MODELS -> Icons.Default.Memory
                                                AppTab.PERMISSIONS -> Icons.Default.Shield
                                            },
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = AccentCyan,
                                        selectedTextColor = TextPrimary,
                                        indicatorColor = Color(0xFF1A2540),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    )
                                )
                            }
                        }
                    }
                ) { innerPadding ->
                    when (currentTab) {
                        AppTab.HOME -> HomeScreen(
                            messages = messages,
                            engineStatus = engineStatus,
                            orbState = orbState,
                            isLiveCallActive = isLiveCallActive,
                            isMuted = isMuted,
                            onSendPrompt = vm::sendPrompt,
                            onToggleLiveCall = toggleLiveCall,
                            onToggleMute = {
                                FloatingOrbService.sendAction(
                                    this@MainActivity,
                                    FloatingOrbService.ACTION_TOGGLE_MUTE
                                )
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )

                        AppTab.MODELS -> ModelManagerScreen(
                            models = models,
                            engineStatus = engineStatus,
                            transferProgress = transferProgress,
                            transferLabel = transferLabel,
                            statusMessage = modelMessage,
                            onPickGgufFile = {
                                ggufPickerLauncher.launch(arrayOf("*/*"))
                            },
                            onDownloadUrl = vm::downloadModelFromUrl,
                            onSelectModel = vm::activateModel,
                            onDeleteModel = vm::deleteModel,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )

                        AppTab.PERMISSIONS -> PermissionsHubScreen(
                            isAccessibilityEnabled = isAccessibilityConnected,
                            refreshTrigger = resumeRefreshTick.intValue,
                            onRequestMicPermission = {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onRequestNotificationPermission = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumeRefreshTick.intValue++
        // Hide floating overlay while the user is inside the app.
        if (FloatingOrbService.isRunning.value) {
            FloatingOrbService.sendAction(this, FloatingOrbService.ACTION_HIDE_OVERLAY)
        }
    }

    override fun onStop() {
        super.onStop()
        // Show floating draggable voice orb when leaving the app during an active Live Call.
        if (FloatingOrbService.isRunning.value) {
            FloatingOrbService.sendAction(this, FloatingOrbService.ACTION_SHOW_OVERLAY)
        }
    }
}

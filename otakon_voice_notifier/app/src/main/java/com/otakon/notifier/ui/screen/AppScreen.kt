package com.otakon.notifier.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.otakon.notifier.data.Task
import com.otakon.notifier.ui.components.TaskListItem
import com.otakon.notifier.viewmodel.MainViewModel

/**
 * Main app screen with bottom navigation (Task List + Settings).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OtakonApp(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val btState by viewModel.btState.collectAsStateWithLifecycle()
    val pendingTasks by viewModel.pendingTasks.collectAsStateWithLifecycle(emptyList())
    val context = LocalContext.current

    var selectedTab by remember { mutableStateOf(0) }

    val tabs = listOf(
        TabItem("Tasks", Icons.Default.Home),
        TabItem("Settings", Icons.Default.Settings)
    )

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text("Otakon Voice Notifier")
                },
                navigationIcon = {
                    Icon(
                        imageVector = Icons.Default.BluetoothAudio,
                        contentDescription = "Otakon icon",
                        modifier = Modifier.size(24.dp)
                    )
                },
                actions = {
                    IconButton(onClick = { viewModel.toggleMute() }) {
                        Icon(
                            imageVector = if (uiState.muted) Icons.Default.NotificationsOff
                                         else Icons.Default.Notifications,
                            contentDescription = if (uiState.muted) "Unmute" else "Mute",
                            tint = if (uiState.muted) MaterialTheme.colorScheme.error
                                   else LocalContentColor.current
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { paddingValues ->
        Column(modifier = Modifier.padding(paddingValues)) {
            when (selectedTab) {
                0 -> TaskListTab(pendingTasks)
                1 -> SettingsTab(uiState, btState, viewModel)
            }
        }
    }
}

private data class TabItem(val label: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun TaskListTab(
    tasks: List<Task>
) {
    if (tasks.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "No upcoming tasks\nConnect Bluetooth and enable notifications",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp)
        ) {
            items(tasks) { task ->
                TaskListItem(
                    task = task,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun SettingsTab(
    uiState: MainViewModel.UiState,
    btState: MainViewModel.BluetoothState,
    viewModel: MainViewModel
) {
    val connected = btState == MainViewModel.BluetoothState.CONNECTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Mute toggle
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (uiState.muted) Icons.Default.NotificationsOff
                                 else Icons.Default.Notifications,
                    contentDescription = null,
                    tint = if (uiState.muted) MaterialTheme.colorScheme.error
                           else MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.muted) "Notifications Muted"
                               else "Notifications Active",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (uiState.muted) "All reminders are silenced"
                               else "Voice reminders will play",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = !uiState.muted,
                    onCheckedChange = { viewModel.toggleMute() }
                )
            }
        }

        // Polling status
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = Color(0xFF4CAF50)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Polling Status",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Active (every 15 min)",
                        style = MaterialTheme.typography.bodySmall
                    )
                    uiState.lastCheck?.let {
                        Text(
                            text = "Last check: $it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Bluetooth status
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.BluetoothAudio,
                    contentDescription = null,
                    tint = if (connected) Color(0xFF2196F3)
                           else Color(0xFFEF5350)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bluetooth",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (connected) "Connected"
                               else "Not connected — connect a Bluetooth device",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        // Info card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f)
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "How it works",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    text = "1. Connect your Bluetooth device (car, speaker, headset)\n" +
                           "2. Enable notifications\n" +
                           "3. The app will play voice reminders through your Bluetooth device\n" +
                           "4. Mute reminders anytime with the toggle above",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
}

package com.otakon.notifier.ui.components

import android.os.Build
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.otakon.notifier.data.NotificationHelperUtils

@Composable
fun NotificationChannelInfo(
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier,
            color = Color(0xFF1E3A5F)
        ) {
            Column(
                modifier = Modifier.padding(16.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = null,
                    tint = Color(0xFF64B5F6)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Notification channels are configured for your device.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "The app creates channels for:\n" +
                           "- Reminders: For task reminders\n" +
                           "- Service: For the background polling service",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

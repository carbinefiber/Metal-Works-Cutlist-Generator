package com.otakon.notifier.ui.components

import android.content.Context
import android.media.AudioManager
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
fun BluetoothStatusIndicator(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val connected = checkBluetoothConnected(context)

    Card(modifier = modifier) {
        Surface(
            modifier = Modifier,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = if (connected) "Bluetooth Connected" else "Bluetooth Not Connected",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

private fun checkBluetoothConnected(context: Context): Boolean {
    val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    // Use older API methods that work on API 26+
    return audioManager.isBluetoothA2dpOn || audioManager.isBluetoothScoOn
}

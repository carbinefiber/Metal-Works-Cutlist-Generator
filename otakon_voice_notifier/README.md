# Otakon Voice Notifier

Android app that plays task reminders as voice notifications through Bluetooth A2DP devices (car stereo, Bluetooth speaker, headset).

## Architecture

```
┌────────────────────────┐        ┌──────────────────────┐
│ Task Manager (OMV)     │        │ Android App          │
│ 100.112.214.84:8080    │        │                      │
└────────────────────────┘        ┌──────┬───────────────┐
                                  │  ┌────▼────────────┐  │
                                  │  │ TextToSpeech    │  │
                                  │  │ (local TTS)     │  │
                                  │  └────┬──────────┬─┘  │
                                  │       │          │     │
                                  │  ┌────▼─────┐    │     │
                                  │  │ Audio    │    │     │
                                  │  │ Manager  │◄───┘     │
                                  │  │ (A2DP)   │          │
                                  │  └────┬─────┘          │
                                  └──────┼─────────────────┘
                                         ▼
                                 ┌──────────────────┐
                                 │ Bluetooth Device  │
                                 │ (car / speaker)   │
                                 └──────────────────┘
```

## Features (Phase 1 — MVP)

- **Task polling**: Periodic checks of Task Manager API (every 15 min minimum on Android 8+)
- **Local TTS**: Uses device's built-in TextToSpeech (Google/Samsung) — no network dependency
- **Bluetooth A2DP routing**: Audio plays through connected Bluetooth headset/speaker
- **Background polling**: Foreground service on Android 8+
- **No notification spam**: Audio plays silently; optional brief heads-up notification
- **Mute toggle**: Silences all reminders instantly
- **One notification per task**: Won't spam if already notified

## Requirements

- **Android 10+** (API 29) — required for A2DP routing via AudioManager
- **Bluetooth** — must be paired with device before app can route audio
- **Foreground service** — required for background polling on Android 8+

## Build Instructions

### Prerequisites

1. Android Studio (recommended) or:
   - JDK 17+
   - Android SDK (API 29+)
   - Gradle 8.x

### Build from command line

```bash
# Navigate to project directory
cd ~/otakon_voice_notifier

# Build release APK
./gradlew assembleRelease

# Build debug APK for testing
./gradlew assembleDebug

# Install to connected device
./gradlew installDebug
```

### Build from Android Studio

1. Open the project in Android Studio: `File → Open → ~/otakon_voice_notifier`
2. Wait for Gradle sync to complete
3. Select a device (physical device with Bluetooth, or emulator)
4. Run `Shift+F10` or click the Run button

## Project Structure

```
otakon_voice_notifier/
├── app/
│   ├── src/main/java/com/otakon/notifier/
│   │   ├── data/
│   │   │   ├── TaskDto.kt              # Task data models
│   │   │   ├── TaskApiRepository.kt    # API client for Task Manager
│   │   │   ├── TtsService.kt           # Android TextToSpeech wrapper
│   │   │   ├── AudioPlayer.kt          # Audio playback
│   │   │   ├── AppPreferences.kt       # SharedPreferences wrapper
│   │   │   └── NotificationHelper.kt   # Notification channel management
│   │   ├── service/
│   │   │   ├── PollingService.kt       # Foreground service for polling
│   │   │   └── PollingWorker.kt        # WorkManager periodic worker
│   │   ├── ui/
│   │   │   ├── screen/
│   │   │   │   └── AppScreen.kt        # Main app screen with tabs
│   │   │   └── components/
│   │   │       ├── TaskListScreen.kt   # Task list display
│   │   │       ├── TaskListItem.kt     # Individual task card
│   │   │       ├── SettingsScreen.kt   # Settings/mute toggle
│   │   │       ├── BluetoothStatus.kt  # Bluetooth status indicator
│   │   │       └── NotificationChannel.kt  # Notification indicator
│   │   ├── viewmodel/
│   │   │   └── MainViewModel.kt        # Main ViewModel
│   │   └── MainActivity.kt             # Entry point
│   ├── src/main/res/                   # Resources
│   └── build.gradle.kts                # App-level build config
├── gradle/
│   └── wrapper/
│       └── gradle-wrapper.properties
├── build.gradle.kts                    # Project-level build config
├── settings.gradle.kts                 # Module settings
└── gradle.properties                   # Gradle settings
```

## API Integration

The app polls the Task Manager API at:
```
GET http://100.112.214.84:8080/api/tasks?done=false&due_before=<ISO datetime>
```

- `done=false` — only uncompleted tasks
- `due_before` — tasks due within the next 2 hours or already overdue
- Response: Array of task objects or `{"tasks": [...], "count": N}`

## Bluetooth Audio

- Android 10+ required for A2DP routing via `AudioManager`
- Bluetooth must be paired before app can route audio
- `AudioManager.ACTION_AUDIO_BECOMING_NOISY` broadcast detected to handle disconnects
- When Bluetooth disconnects, audio automatically routes back to phone speaker

## Notification Behavior

- **No persistent notification** — audio plays silently in background
- **Brief heads-up notification** — shows task name, auto-dismisses after 3 seconds
- **One notification per task** — tracks notified tasks in SharedPreferences (cleans up daily)
- **Respects Do Not Disturb** — skips reminders when DND is active
- **Respects mute toggle** — instant silencing

## Key Dependencies

| Dependency | Purpose |
|-----------|---------|
| androidx.media3:media3-exoplayer:1.2.0 | Media3/ExoPlayer for audio playback |
| com.squareup.okhttp3:okhttp:4.12.0 | HTTP client for API calls |
| androidx.work:work-runtime-ktx:2.9.0 | WorkManager for background polling |
| androidx.datastore:datastore-preferences:1.0.0 | Modern preferences storage |
| com.squareup.okio:okio:3.6.0 | Okio (okhttp transitive) |

## License

Internal project — all rights reserved.

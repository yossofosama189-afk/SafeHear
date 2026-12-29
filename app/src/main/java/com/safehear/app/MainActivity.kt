package com.safehear.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.safehear.app.audio.AudioMonitorEngine
import com.safehear.app.service.SafeHearService
import com.safehear.app.service.SafeHearStateHolder
import com.safehear.app.ui.SafeHearScreen
import com.safehear.app.ui.SafeHearTheme

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            SafeHearService.startService(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        refreshHeadsetStatus()

        setContent {
            SafeHearTheme {
                val state by SafeHearStateHolder.uiState.collectAsState()

                SafeHearScreen(
                    state = state,
                    onToggleMonitoring = {
                        if (state.isMonitoring) {
                            SafeHearService.stopService(this)
                        } else {
                            requestPermissionsAndStart()
                        }
                    },
                    onModeChange = { mode ->
                        SafeHearStateHolder.updateSettings { it.copy(mode = mode) }
                    },
                    onSensitivityChange = { value ->
                        SafeHearStateHolder.updateSettings { it.copy(sensitivity = value) }
                    },
                    onGainChange = { value ->
                        SafeHearStateHolder.updateSettings { it.copy(passthroughGain = value) }
                    },
                    onToggleVibration = { enabled ->
                        SafeHearStateHolder.updateSettings { it.copy(vibrationEnabled = enabled) }
                    },
                    onToggleAudioAlert = { enabled ->
                        SafeHearStateHolder.updateSettings { it.copy(audioAlertEnabled = enabled) }
                    },
                    onToggleSmartPassthrough = { enabled ->
                        SafeHearStateHolder.updateSettings { it.copy(smartAutoPassthrough = enabled) }
                    },
                    onToggleHorn = { enabled ->
                        SafeHearStateHolder.updateSettings { it.copy(detectHorn = enabled) }
                    },
                    onToggleSiren = { enabled ->
                        SafeHearStateHolder.updateSettings { it.copy(detectSiren = enabled) }
                    },
                    onToggleShout = { enabled ->
                        SafeHearStateHolder.updateSettings { it.copy(detectShout = enabled) }
                    },
                    onToggleLanguage = {
                        SafeHearStateHolder.updateSettings { it.copy(isArabic = !it.isArabic) }
                    },
                    onClearAlerts = {
                        SafeHearStateHolder.clearAlerts()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshHeadsetStatus()
    }

    private fun refreshHeadsetStatus() {
        val helper = AudioMonitorEngine(
            context = applicationContext,
            getSettings = { SafeHearStateHolder.uiState.value.settings },
            onTelemetry = { _, _, _, _, _ -> },
            onAlert = {}
        )
        val (type, name) = helper.detectOutputDevice()
        SafeHearStateHolder.updateHeadsetOnly(type, name)
    }

    private fun requestPermissionsAndStart() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        if (needed.isEmpty()) {
            SafeHearService.startService(this)
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }
}

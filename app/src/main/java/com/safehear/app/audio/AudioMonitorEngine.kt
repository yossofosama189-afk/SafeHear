package com.safehear.app.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.safehear.app.model.AlertEvent
import com.safehear.app.model.HeadsetType
import com.safehear.app.model.MonitorMode
import com.safehear.app.model.PriorityLevel
import com.safehear.app.model.SafeHearSettings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.tanh

/**
 * Core low-latency audio engine for SafeHear v0.2.
 * Supports:
 *  - Continuous Mode: real-time Ambient Audio Passthrough (Mic -> Bluetooth/Wired Headset)
 *    with soft-clipping gain limiter to prevent harsh feedback spikes.
 *  - Smart Mode: continuous local sound classification + Audio Focus ducking + alert tone
 *    + vibration + optional 4-second temporary passthrough burst on important alerts.
 */
class AudioMonitorEngine(
    private val context: Context,
    private val getSettings: () -> SafeHearSettings,
    private val onTelemetry: (db: Int, floorDb: Int, passthroughActive: Boolean, headsetType: HeadsetType, headsetName: String) -> Unit,
    private val onAlert: (AlertEvent) -> Unit
) {
    private val sampleRate = 16000
    private val running = AtomicBoolean(false)
    private var workerThread: Thread? = null
    private val classifier = SoundEventClassifier(sampleRate)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    @Volatile
    private var smartPassthroughUntilMs: Long = 0L

    private var activeFocusRequest: AudioFocusRequest? = null

    fun start() {
        if (running.getAndSet(true)) return
        classifier.reset()
        smartPassthroughUntilMs = 0L

        workerThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            runAudioLoop()
        }, "SafeHear-AudioThread").apply { start() }
    }

    fun stop() {
        running.set(false)
        smartPassthroughUntilMs = 0L
        abandonAudioFocus()
        try {
            workerThread?.join(500)
        } catch (_: InterruptedException) {
        }
        workerThread = null
    }

    @SuppressLint("MissingPermission")
    private fun runAudioLoop() {
        val minRecBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val minPlayBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(2048)

        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minRecBuf * 2
            )
        } catch (_: Exception) {
            running.set(false)
            return
        }

        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(minPlayBuf)
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                    }
                }
                .build()
        } catch (_: Exception) {
            recorder.release()
            running.set(false)
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            track.release()
            running.set(false)
            return
        }

        val frameSize = 1024 // ~64ms frames for responsive passthrough & classification
        val readBuffer = ShortArray(frameSize)
        val outBuffer = ShortArray(frameSize)
        var lastUiEmitMs = 0L
        var trackPlaying = false

        try {
            recorder.startRecording()
            while (running.get()) {
                val readCount = recorder.read(readBuffer, 0, frameSize)
                if (readCount <= 0) continue

                val nowMs = System.currentTimeMillis()
                val settings = getSettings()
                val (headsetType, headsetName) = detectOutputDevice()

                // Run classifier in both modes so alerts/dB meter always stay live
                val result = classifier.analyzeFrame(readBuffer, readCount, settings, nowMs)

                if (result.detectedSound != null) {
                    val timeText = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(nowMs))
                    val event = AlertEvent(
                        id = nowMs,
                        soundType = result.detectedSound,
                        priority = result.priority,
                        decibels = result.decibels,
                        timestampText = timeText
                    )
                    onAlert(event)
                    triggerAlertFeedback(settings, result.priority)
                    if (settings.mode == MonitorMode.SMART && settings.smartAutoPassthrough) {
                        smartPassthroughUntilMs = nowMs + 4000L
                    }
                }

                // Decide whether to stream Ambient Passthrough to headset
                // Safety: avoid passthrough when only phone speaker is active to prevent acoustic feedback loop!
                val wantsPassthrough = when (settings.mode) {
                    MonitorMode.CONTINUOUS -> true
                    MonitorMode.SMART -> nowMs < smartPassthroughUntilMs
                }
                val canSafelyPassthrough = wantsPassthrough && headsetType != HeadsetType.SPEAKER

                if (canSafelyPassthrough) {
                    if (!trackPlaying) {
                        requestDuckingFocus()
                        track.play()
                        trackPlaying = true
                    }
                    applyGainWithSoftLimiter(readBuffer, outBuffer, readCount, settings.passthroughGain)
                    track.write(outBuffer, 0, readCount)
                } else if (trackPlaying) {
                    track.pause()
                    track.flush()
                    trackPlaying = false
                    abandonAudioFocus()
                }

                if (nowMs - lastUiEmitMs >= 150L) {
                    lastUiEmitMs = nowMs
                    onTelemetry(result.decibels, result.ambientFloorDb, canSafelyPassthrough, headsetType, headsetName)
                }
            }
        } finally {
            try {
                recorder.stop()
            } catch (_: Exception) {
            }
            recorder.release()
            try {
                if (trackPlaying) {
                    track.pause()
                    track.flush()
                }
            } catch (_: Exception) {
            }
            track.release()
            abandonAudioFocus()
        }
    }

    private fun applyGainWithSoftLimiter(
        input: ShortArray,
        output: ShortArray,
        length: Int,
        gain: Float
    ) {
        val safeGain = gain.coerceIn(0.3f, 2.5f).toDouble()
        for (i in 0 until length) {
            val normalized = (input[i].toDouble() / 32768.0) * safeGain
            // Soft saturation via tanh prevents sudden painful clipping in earbuds
            val limited = tanh(normalized) * 0.92
            output[i] = (limited * 32767.0).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun triggerAlertFeedback(settings: SafeHearSettings, priority: PriorityLevel) {
        requestDuckingFocus()

        if (settings.audioAlertEnabled) {
            try {
                val toneType = if (priority == PriorityLevel.HIGH) {
                    ToneGenerator.TONE_PROP_BEEP2
                } else {
                    ToneGenerator.TONE_PROP_BEEP
                }
                val duration = if (priority == PriorityLevel.HIGH) 320 else 180
                val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 85)
                tg.startTone(toneType, duration)
                Thread {
                    Thread.sleep((duration + 120).toLong())
                    tg.release()
                }.start()
            } catch (_: Exception) {
            }
        }

        if (settings.vibrationEnabled) {
            vibratePattern(priority == PriorityLevel.HIGH)
        }
    }

    private fun vibratePattern(isHighPriority: Boolean) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (!vibrator.hasVibrator()) return

            val timings = if (isHighPriority) {
                longArrayOf(0, 180, 90, 220)
            } else {
                longArrayOf(0, 140)
            }
            vibrator.vibrate(VibrationEffect.createWaveform(timings, -1))
        } catch (_: Exception) {
        }
    }

    private fun requestDuckingFocus() {
        if (activeFocusRequest != null) return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        activeFocusRequest = req
        audioManager.requestAudioFocus(req)
    }

    private fun abandonAudioFocus() {
        activeFocusRequest?.let {
            audioManager.abandonAudioFocusRequest(it)
            activeFocusRequest = null
        }
    }

    fun detectOutputDevice(): Pair<HeadsetType, String> {
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        for (dev in outputs) {
            when (dev.type) {
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLE_HEADSET,
                AudioDeviceInfo.TYPE_BLE_SPEAKER -> {
                    val name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
                    return HeadsetType.BLUETOOTH to name
                }
            }
        }
        for (dev in outputs) {
            when (dev.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET -> {
                    val name = dev.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Wired"
                    return HeadsetType.WIRED to name
                }
            }
        }
        return HeadsetType.SPEAKER to ""
    }
}

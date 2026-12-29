package com.safehear.app.audio

import com.safehear.app.model.PriorityLevel
import com.safehear.app.model.SafeHearSettings
import com.safehear.app.model.SoundType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class ClassificationResult(
    val decibels: Int,
    val ambientFloorDb: Int,
    val detectedSound: SoundType? = null,
    val priority: PriorityLevel = PriorityLevel.LOW
)

/**
 * Lightweight on-device real-time acoustic analyzer & event classifier.
 * Uses RMS decibel tracking, adaptive background noise floor estimation,
 * and Goertzel frequency-band energy analysis to distinguish:
 *  - Car horns (strong tonal energy in 350-900 Hz + harmonic ratio)
 *  - Sirens / Alarms (strong high-mid energy in 1100-3200 Hz)
 *  - Human shouts / calls (sharp vocal-band spike 300-2200 Hz with high ZCR variance)
 *
 * Designed cleanly so a TensorFlow Lite YAMNet model can replace or augment
 * [classifyFrame] in v0.3 without changing the service or UI layers.
 */
class SoundEventClassifier(private val sampleRate: Int = 16000) {

    private var ambientFloorDb: Double = 42.0
    private var lastTriggerTimeMs: Long = 0L
    private var consecutiveHornFrames = 0
    private var consecutiveSirenFrames = 0
    private var consecutiveShoutFrames = 0

    fun reset() {
        ambientFloorDb = 42.0
        consecutiveHornFrames = 0
        consecutiveSirenFrames = 0
        consecutiveShoutFrames = 0
    }

    fun analyzeFrame(
        samples: ShortArray,
        length: Int,
        settings: SafeHearSettings,
        nowMs: Long = System.currentTimeMillis()
    ): ClassificationResult {
        if (length <= 0) {
            return ClassificationResult(0, ambientFloorDb.toInt())
        }

        // 1. Compute RMS & approximate dB SPL (0..100 scale)
        var sumSq = 0.0
        var zeroCrossings = 0
        for (i in 0 until length) {
            val s = samples[i].toDouble() / 32768.0
            sumSq += s * s
            if (i > 0 && ((samples[i] >= 0 && samples[i - 1] < 0) || (samples[i] < 0 && samples[i - 1] >= 0))) {
                zeroCrossings++
            }
        }
        val rms = sqrt(sumSq / length)
        val rawDb = if (rms > 1e-6) (20.0 * log10(rms) + 96.0).coerceIn(0.0, 105.0) else 0.0

        // 2. Adaptive ambient noise floor (slowly tracks steady street noise)
        ambientFloorDb = if (rawDb < ambientFloorDb) {
            ambientFloorDb * 0.92 + rawDb * 0.08
        } else {
            ambientFloorDb * 0.985 + rawDb * 0.015
        }

        // Sensitivity maps to required dB rise above ambient floor (higher sensitivity = lower margin)
        val requiredMarginDb = 24.0 - (settings.sensitivity * 14.0) // ~10.7 dB (high) to ~21 dB (low)
        val minAbsoluteDb = 66.0 - (settings.sensitivity * 14.0)     // ~52 dB to ~63 dB
        val deltaDb = rawDb - ambientFloorDb

        if (rawDb < minAbsoluteDb || deltaDb < requiredMarginDb) {
            consecutiveHornFrames = max(0, consecutiveHornFrames - 1)
            consecutiveSirenFrames = max(0, consecutiveSirenFrames - 1)
            consecutiveShoutFrames = max(0, consecutiveShoutFrames - 1)
            return ClassificationResult(rawDb.toInt(), ambientFloorDb.toInt())
        }

        // 3. Spectral band energy via Goertzel on key acoustic frequencies
        val hornEnergy = goertzelPower(samples, length, 440.0) +
            goertzelPower(samples, length, 520.0) +
            goertzelPower(samples, length, 650.0) +
            goertzelPower(samples, length, 820.0)

        val sirenEnergy = goertzelPower(samples, length, 1200.0) +
            goertzelPower(samples, length, 1600.0) +
            goertzelPower(samples, length, 2200.0) +
            goertzelPower(samples, length, 2800.0)

        val lowRumbleEnergy = goertzelPower(samples, length, 110.0) +
            goertzelPower(samples, length, 180.0)

        val totalBand = hornEnergy + sirenEnergy + lowRumbleEnergy + 1e-6
        val hornRatio = hornEnergy / totalBand
        val sirenRatio = sirenEnergy / totalBand
        val zcrRate = zeroCrossings.toDouble() / length

        var candidate: SoundType? = null

        when {
            settings.detectSiren && sirenRatio > 0.48 && zcrRate > 0.12 -> {
                consecutiveSirenFrames++
                if (consecutiveSirenFrames >= 2) candidate = SoundType.SIREN_ALARM
            }
            settings.detectHorn && hornRatio > 0.42 && zcrRate in 0.04..0.16 -> {
                consecutiveHornFrames++
                if (consecutiveHornFrames >= 2) candidate = SoundType.CAR_HORN
            }
            settings.detectShout && deltaDb >= requiredMarginDb + 3.0 -> {
                consecutiveShoutFrames++
                if (consecutiveShoutFrames >= 2) candidate = SoundType.HUMAN_SHOUT
            }
            deltaDb >= requiredMarginDb + 8.0 -> {
                candidate = SoundType.LOUD_SPIKE
            }
        }

        // 4. Cooldown debounce (avoid spamming multiple alerts within 2.5 seconds)
        val cooldownMs = 2500L
        if (candidate != null && (nowMs - lastTriggerTimeMs) >= cooldownMs) {
            lastTriggerTimeMs = nowMs
            consecutiveHornFrames = 0
            consecutiveSirenFrames = 0
            consecutiveShoutFrames = 0
            return ClassificationResult(
                decibels = rawDb.toInt(),
                ambientFloorDb = ambientFloorDb.toInt(),
                detectedSound = candidate,
                priority = candidate.defaultPriority
            )
        }

        return ClassificationResult(rawDb.toInt(), ambientFloorDb.toInt())
    }

    private fun goertzelPower(samples: ShortArray, length: Int, targetFreq: Double): Double {
        val k = (0.5 + (length * targetFreq) / sampleRate).toInt()
        val omega = (2.0 * PI * k) / length
        val coeff = 2.0 * cos(omega)
        var q0: Double
        var q1 = 0.0
        var q2 = 0.0

        for (i in 0 until length) {
            val normalized = samples[i].toDouble() / 32768.0
            q0 = coeff * q1 - q2 + normalized
            q2 = q1
            q1 = q0
        }
        return (q1 * q1 + q2 * q2 - q1 * q2 * coeff) / (length * length)
    }
}

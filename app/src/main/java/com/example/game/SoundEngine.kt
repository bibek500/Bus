package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.example.data.EngineSoundClass
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure native procedural AudioTrack synthesizer for:
 * - Dynamic RPM/throttle-reactive engine rumble (bus diesel vs SUV 4x4 vs pickup)
 * - Dual-tone Nepali mountain air horn & SUV horn
 * - Ambient mountain wind / rain / river soundscape
 * - Optional Nepali-style pentatonic Bansuri flute + Madal pulse background music
 * - One-shot UI & game SFX (coins, door hiss, passenger chime, brake hiss, indicator tick, victory fanfare)
 */
class SoundEngine {

    private val sampleRate = 22050
    private var running = false
    private var audioThread: Thread? = null

    @Volatile var sfxEnabled = true
    @Volatile var musicEnabled = true
    @Volatile var sfxVolume = 0.85f
    @Volatile var musicVolume = 0.45f

    @Volatile private var engineActive = false
    @Volatile private var engineRpm = 0.18f
    @Volatile private var engineThrottle = 0f
    @Volatile private var soundClass = EngineSoundClass.HEAVY_DIESEL_BUS
    @Volatile private var hornActive = false
    @Volatile private var brakeHissActive = false
    @Volatile private var rainIntensity = 0f
    @Volatile private var isIndicatorTick = false

    // One-shot effect triggers
    @Volatile private var pendingCoinTone = 0f
    @Volatile private var pendingPassengerTone = 0f
    @Volatile private var pendingDoorHiss = 0f
    @Volatile private var pendingVictory = 0f
    @Volatile private var pendingClick = 0f
    @Volatile private var pendingTick = 0f

    fun start() {
        if (running) return
        running = true
        audioThread = Thread(::renderLoop, "NepalAudioSynth").apply {
            isDaemon = true
            start()
        }
    }

    fun release() {
        running = false
        audioThread?.interrupt()
        audioThread = null
    }

    fun updateDrivingState(
        active: Boolean,
        rpmFraction: Float,
        throttle: Float,
        vehicleClass: EngineSoundClass,
        horn: Boolean,
        brakingHard: Boolean,
        rain: Float,
        indicatorBlinkEdge: Boolean,
    ) {
        engineActive = active
        engineRpm = rpmFraction.coerceIn(0f, 1.25f)
        engineThrottle = throttle.coerceIn(0f, 1f)
        soundClass = vehicleClass
        hornActive = horn
        brakeHissActive = brakingHard
        rainIntensity = rain.coerceIn(0f, 1f)
        if (indicatorBlinkEdge) pendingTick = 0.045f
    }

    fun playCoin() { if (sfxEnabled) pendingCoinTone = 0.18f }
    fun playPassenger() { if (sfxEnabled) pendingPassengerTone = 0.28f }
    fun playDoorHiss() { if (sfxEnabled) pendingDoorHiss = 0.35f }
    fun playVictory() { if (sfxEnabled) pendingVictory = 0.85f }
    fun playClick() { if (sfxEnabled) pendingClick = 0.055f }

    fun triggerHornPulse() {
        if (!sfxEnabled) return
        Thread {
            hornActive = true
            runCatching { Thread.sleep(320) }
            hornActive = false
        }.start()
    }

    private fun renderLoop() {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(1024)
        val bufferSamples = (minBuf / 2).coerceAtLeast(512).coerceAtMost(1024)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(bufferSamples * 2 * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        runCatching { track.play() }

        val pcm = ShortArray(bufferSamples)
        var phaseEngine = 0.0
        var phaseEngine2 = 0.0
        var phaseHorn1 = 0.0
        var phaseHorn2 = 0.0
        var phaseMusic = 0.0
        var phaseEffect = 0.0
        var windLp = 0f
        var rainLp = 0f
        var sampleIndex = 0L

        // Nepali pentatonic melody (D-E-G-A-B-D5 reminiscent of Himalayan Bansuri folk tune)
        val melodyHz = doubleArrayOf(
            293.66, 329.63, 392.00, 440.00, 392.00, 329.63, 293.66, 261.63,
            392.00, 440.00, 493.88, 587.33, 493.88, 440.00, 392.00, 329.63,
        )
        val samplesPerBeat = (sampleRate * 0.48).toLong()
        val twoPi = 2.0 * PI

        try {
            while (running) {
                val sVol = if (sfxEnabled) sfxVolume else 0f
                val mVol = if (musicEnabled) musicVolume else 0f

                for (i in 0 until bufferSamples) {
                    var mix = 0.0
                    val noise = Random.nextFloat() * 2f - 1f

                    // 1. Dynamic Engine Synthesis
                    if (engineActive && sVol > 0.01f) {
                        val baseHz = when (soundClass) {
                            EngineSoundClass.HEAVY_DIESEL_BUS -> 38.0 + engineRpm * 86.0
                            EngineSoundClass.LIGHT_DIESEL_MINI -> 52.0 + engineRpm * 112.0
                            EngineSoundClass.RUGGED_SUV_4X4 -> 62.0 + engineRpm * 145.0
                            EngineSoundClass.UTILITY_PICKUP -> 56.0 + engineRpm * 128.0
                        }
                        phaseEngine += baseHz / sampleRate
                        phaseEngine2 += (baseHz * 1.98) / sampleRate
                        if (phaseEngine >= 1.0) phaseEngine -= 1.0
                        if (phaseEngine2 >= 1.0) phaseEngine2 -= 1.0

                        val chug = sin(phaseEngine * twoPi) * 0.65 + sin(phaseEngine2 * twoPi) * 0.25
                        val harmonic = if (phaseEngine < 0.5) 0.16 else -0.16
                        val amp = (0.09 + engineThrottle * 0.13 + engineRpm * 0.05) * sVol
                        mix += (chug + harmonic * (0.4 + engineThrottle * 0.6)) * amp
                    }

                    // 2. Horn Synthesis (Dual-tone Nepali Air Horn vs SUV Horn)
                    if (hornActive && sVol > 0.01f) {
                        val (h1, h2) = when (soundClass) {
                            EngineSoundClass.HEAVY_DIESEL_BUS -> 277.0 to 349.0
                            EngineSoundClass.LIGHT_DIESEL_MINI -> 330.0 to 415.0
                            else -> 415.0 to 510.0
                        }
                        phaseHorn1 += h1 / sampleRate
                        phaseHorn2 += h2 / sampleRate
                        if (phaseHorn1 >= 1.0) phaseHorn1 -= 1.0
                        if (phaseHorn2 >= 1.0) phaseHorn2 -= 1.0
                        val wave = sin(phaseHorn1 * twoPi) * 0.6 + sin(phaseHorn2 * twoPi) * 0.55 +
                            sin(phaseHorn1 * twoPi * 2.0) * 0.18
                        mix += wave * 0.24 * sVol
                    }

                    // 3. Brake Air Hiss + Ambient Wind & Rain
                    if (sVol > 0.01f && engineActive) {
                        windLp += (noise - windLp) * 0.03f
                        mix += windLp * 0.05f * sVol

                        if (rainIntensity > 0.05f) {
                            rainLp += (noise - rainLp) * 0.35f
                            mix += rainLp * (0.11f * rainIntensity) * sVol
                        }
                        if (brakeHissActive) {
                            mix += noise * 0.09f * sVol
                        }
                    }

                    // 4. One-shot SFX
                    if (pendingDoorHiss > 0f && sVol > 0.01f) {
                        mix += noise * (pendingDoorHiss * 0.38f) * sVol
                        pendingDoorHiss -= 1f / sampleRate
                    }
                    if (pendingCoinTone > 0f && sVol > 0.01f) {
                        val freq = if (pendingCoinTone > 0.09f) 988.0 else 1318.5
                        phaseEffect += freq / sampleRate
                        if (phaseEffect >= 1.0) phaseEffect -= 1.0
                        mix += sin(phaseEffect * twoPi) * (pendingCoinTone * 1.15f) * sVol
                        pendingCoinTone -= 1f / sampleRate
                    }
                    if (pendingPassengerTone > 0f && sVol > 0.01f) {
                        val freq = if (pendingPassengerTone > 0.14f) 523.25 else 659.25
                        phaseEffect += freq / sampleRate
                        if (phaseEffect >= 1.0) phaseEffect -= 1.0
                        mix += sin(phaseEffect * twoPi) * (pendingPassengerTone * 0.85f) * sVol
                        pendingPassengerTone -= 1f / sampleRate
                    }
                    if (pendingVictory > 0f && sVol > 0.01f) {
                        val freq = when {
                            pendingVictory > 0.65f -> 523.25
                            pendingVictory > 0.45f -> 659.25
                            pendingVictory > 0.25f -> 783.99
                            else -> 1046.50
                        }
                        phaseEffect += freq / sampleRate
                        if (phaseEffect >= 1.0) phaseEffect -= 1.0
                        mix += sin(phaseEffect * twoPi) * 0.22 * sVol
                        pendingVictory -= 1f / sampleRate
                    }
                    if (pendingClick > 0f && sVol > 0.01f) {
                        phaseEffect += 720.0 / sampleRate
                        if (phaseEffect >= 1.0) phaseEffect -= 1.0
                        mix += sin(phaseEffect * twoPi) * (pendingClick * 2.2f) * sVol
                        pendingClick -= 1f / sampleRate
                    }
                    if (pendingTick > 0f && sVol > 0.01f && engineActive) {
                        phaseEffect += 1100.0 / sampleRate
                        if (phaseEffect >= 1.0) phaseEffect -= 1.0
                        mix += sin(phaseEffect * twoPi) * 0.08 * sVol
                        pendingTick -= 1f / sampleRate
                    }

                    // 5. Nepali-style Instrumental Background Music (soft Bansuri + Madal beat)
                    if (mVol > 0.01f) {
                        val beatPos = sampleIndex % samplesPerBeat
                        val noteIdx = ((sampleIndex / samplesPerBeat) % melodyHz.size).toInt()
                        val freq = melodyHz[noteIdx]
                        phaseMusic += freq / sampleRate
                        if (phaseMusic >= 1.0) phaseMusic -= 1.0
                        val env = (1.0 - (beatPos.toDouble() / samplesPerBeat)).coerceIn(0.0, 1.0)
                        val attack = (beatPos / 900.0).coerceIn(0.0, 1.0)
                        val vibrato = sin(sampleIndex * 0.0014) * 0.004
                        val flute = sin((phaseMusic + vibrato) * twoPi) * 0.72 +
                            sin((phaseMusic + vibrato) * twoPi * 2.0) * 0.14
                        // Soft Madal drum thump on alternating beats
                        val madal = if (noteIdx % 2 == 0 && beatPos < 2600) {
                            sin(beatPos * 0.032) * (1.0 - beatPos / 2600.0) * 0.35
                        } else 0.0
                        mix += (flute * env * attack * 0.16 + madal * 0.14) * mVol
                    }

                    val clamped = mix.coerceIn(-0.92, 0.92)
                    pcm[i] = (clamped * Short.MAX_VALUE).toInt().toShort()
                    sampleIndex++
                }

                track.write(pcm, 0, bufferSamples)
            }
        } catch (_: InterruptedException) {
            // graceful shutdown
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
        }
    }
}

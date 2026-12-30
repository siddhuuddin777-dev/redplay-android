package com.redplay.player.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.redplay.player.core.model.EqPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Wraps Android audio effects attached to the player's active audio session:
 * - LoudnessEnhancer for safe volume boost from 101% up to 200% (capped at +1200 mB gain).
 * - 5-band Equalizer with presets and manual band levels.
 * - BassBoost (0..1000 strength).
 */
class AudioEnhancerController {

    private var sessionId: Int = 0
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null

    private val _eqEnabled = MutableStateFlow(false)
    val eqEnabled: StateFlow<Boolean> = _eqEnabled.asStateFlow()

    private val _selectedPreset = MutableStateFlow(EqPreset.FLAT)
    val selectedPreset: StateFlow<EqPreset> = _selectedPreset.asStateFlow()

    private val _bandLevelsMb = MutableStateFlow(listOf(0, 0, 0, 0, 0))
    val bandLevelsMb: StateFlow<List<Int>> = _bandLevelsMb.asStateFlow()

    private val _bassStrength = MutableStateFlow(0)
    val bassStrength: StateFlow<Int> = _bassStrength.asStateFlow()

    private val _boostPercent = MutableStateFlow(0) // extra boost above 100% (0..100 representing 100%..200%)
    val boostPercent: StateFlow<Int> = _boostPercent.asStateFlow()

    var bandLabels: List<String> = listOf("60Hz", "230Hz", "910Hz", "3.6k", "14k")
        private set
    var minBandMb: Int = -1500
        private set
    var maxBandMb: Int = 1500
        private set

    fun attachAudioSession(newSessionId: Int) {
        if (newSessionId == 0 || newSessionId == sessionId) return
        release()
        sessionId = newSessionId

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(newSessionId).apply {
                enabled = _boostPercent.value > 0
                if (_boostPercent.value > 0) {
                    setTargetGain(boostPercentToGainMb(_boostPercent.value))
                }
            }
        }

        runCatching {
            val eq = Equalizer(0, newSessionId)
            equalizer = eq
            val range = eq.bandLevelRange
            if (range != null && range.size >= 2) {
                minBandMb = range[0].toInt()
                maxBandMb = range[1].toInt()
            }
            val numBands = eq.numberOfBands.toInt().coerceAtMost(5)
            if (numBands > 0) {
                bandLabels = (0 until numBands).map { i ->
                    val hz = eq.getCenterFreq(i.toShort()) / 1000
                    if (hz >= 1000) "${hz / 1000}k" else "${hz}Hz"
                }
            }
            eq.enabled = _eqEnabled.value
            applyBandsToHardware()
        }

        runCatching {
            bassBoost = BassBoost(0, newSessionId).apply {
                enabled = _bassStrength.value > 0
                if (strengthSupported) setStrength(_bassStrength.value.toShort())
            }
        }
    }

    /** Sets software loudness boost above 100% (`extraPercent` in `0..100` for `100%..200%`). */
    fun setBoostAbove100(extraPercent: Int) {
        val clamped = extraPercent.coerceIn(0, 100)
        _boostPercent.value = clamped
        runCatching {
            loudnessEnhancer?.let { enhancer ->
                enhancer.setTargetGain(boostPercentToGainMb(clamped))
                enhancer.enabled = clamped > 0
            }
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        _eqEnabled.value = enabled
        runCatching { equalizer?.enabled = enabled }
    }

    fun selectPreset(preset: EqPreset) {
        _selectedPreset.value = preset
        _bandLevelsMb.value = preset.bandOffsetsMb.map { it.coerceIn(minBandMb, maxBandMb) }
        if (!_eqEnabled.value && preset != EqPreset.FLAT) {
            setEqEnabled(true)
        }
        applyBandsToHardware()
    }

    fun setBandLevel(bandIndex: Int, levelMb: Int) {
        val clamped = levelMb.coerceIn(minBandMb, maxBandMb)
        val updated = _bandLevelsMb.value.toMutableList()
        if (bandIndex !in updated.indices) return
        updated[bandIndex] = clamped
        _bandLevelsMb.value = updated
        if (!_eqEnabled.value) setEqEnabled(true)
        runCatching {
            equalizer?.setBandLevel(bandIndex.toShort(), clamped.toShort())
        }
    }

    fun setBassStrength(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _bassStrength.value = clamped
        runCatching {
            bassBoost?.let { bb ->
                bb.enabled = clamped > 0
                if (bb.strengthSupported) bb.setStrength(clamped.toShort())
            }
        }
    }

    private fun applyBandsToHardware() {
        val eq = equalizer ?: return
        val levels = _bandLevelsMb.value
        val count = minOf(eq.numberOfBands.toInt(), levels.size)
        for (i in 0 until count) {
            runCatching {
                eq.setBandLevel(i.toShort(), levels[i].coerceIn(minBandMb, maxBandMb).toShort())
            }
        }
    }

    private fun boostPercentToGainMb(extraPercent: Int): Int {
        // Gentle non-clipping boost curve: +100% extra -> +1200 mB (12 dB max)
        return (extraPercent.coerceIn(0, 100) * 12)
    }

    fun release() {
        runCatching { loudnessEnhancer?.release() }
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        loudnessEnhancer = null
        equalizer = null
        bassBoost = null
        sessionId = 0
    }
}

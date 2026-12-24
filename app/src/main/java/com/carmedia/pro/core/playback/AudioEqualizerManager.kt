package com.carmedia.pro.core.playback

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import com.carmedia.pro.data.model.EqualizerPreset
import kotlin.math.ln

/**
 * Ecualizador sobre el efecto nativo de Android.
 *
 * El número de bandas lo decide el hardware (normalmente 5: 60 Hz, 230 Hz, 910 Hz, 3,6 kHz, 14 kHz).
 * Los presets se definen sobre 10 frecuencias estándar y se interpolan a las frecuencias reales del equipo,
 * así cada control de la pantalla corresponde a una banda que existe de verdad.
 * El estado (activado, preset, ganancias, Bass Boost, Loudness) se guarda entre sesiones.
 */
class AudioEqualizerManager(private val context: Context) {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    private val prefs = context.getSharedPreferences("carmedia_equalizer", Context.MODE_PRIVATE)

    // By default, equalizer is DISABLED to ensure pure, uncolored line-level audio without clipping or distortion
    var isEnabled: Boolean = prefs.getBoolean("enabled", false)
        private set

    var bassBoostEnabled: Boolean = prefs.getBoolean("bass_boost", false)
        private set

    var loudnessEnabled: Boolean = prefs.getBoolean("loudness", false)
        private set

    /**
     * Ganancia de salida (dB) aplicada con LoudnessEnhancer, que incluye limitador (no recorta como una ganancia simple).
     * Funciona aunque el DSP esté apagado: muchas emisoras y videos vienen grabados bajos y el volumen del radio
     * a la mitad se quedaba corto. 0 = sin amplificar.
     */
    var outputBoostDb: Int = prefs.getInt("output_boost_db_v3", DEFAULT_OUTPUT_BOOST_DB)
        private set

    var currentPresetName: String = prefs.getString("preset", "Flat") ?: "Flat"
        private set

    // Ganancia en dB por banda real del equipo
    private var gains: MutableList<Float> = prefs.getString("gains", null)
        ?.split(',')?.mapNotNull { it.toFloatOrNull() }?.toMutableList()
        ?: mutableListOf()

    val presets = listOf(
        EqualizerPreset("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        EqualizerPreset("Rock", listOf(3f, 2f, -1f, -1f, 1f, 2f, 3f, 3.5f, 4f, 4f)),
        EqualizerPreset("Pop", listOf(-1f, 0f, 1f, 2f, 2.5f, 2f, 0f, 1f, 1.5f, 2f)),
        EqualizerPreset("Jazz", listOf(2f, 1f, 0f, 1f, -1f, -1f, 0f, 1.5f, 2.5f, 3f)),
        EqualizerPreset("Classical", listOf(2f, 1.5f, 1f, 0.5f, -0.5f, -0.5f, 0f, 1.5f, 2.5f, 3f)),
        EqualizerPreset("Dance", listOf(3f, 2.5f, 1f, 0f, 1f, 2f, 2.5f, 2.5f, 2f, 2f)),
        EqualizerPreset("Bass Boost", listOf(3.5f, 3f, 1.5f, 0.5f, 0f, 0f, 0f, 0f, 1f, 1f)),
        EqualizerPreset("Vocal", listOf(-1f, 0f, 1f, 2.5f, 3f, 2.5f, 1.5f, 0f, -0.5f, -1f)),
        EqualizerPreset("Car", listOf(2f, 1.5f, 0.5f, 1f, 1.5f, 1f, 1.5f, 2f, 2f, 2.5f))
    )

    /** Frecuencias centrales (Hz) de las bandas reales; si aún no hay sesión de audio, las típicas de Android. */
    fun bandFrequenciesHz(): List<Int> {
        val eq = equalizer
        if (eq != null) {
            return try {
                (0 until eq.numberOfBands).map { eq.getCenterFreq(it.toShort()) / 1000 }
            } catch (e: Exception) {
                DEFAULT_BAND_FREQS_HZ
            }
        }
        return prefs.getString("band_freqs", null)
            ?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.isNotEmpty() }
            ?: DEFAULT_BAND_FREQS_HZ
    }

    /** Ganancias actuales (dB) alineadas con [bandFrequenciesHz]. */
    fun currentGains(): List<Float> {
        val freqs = bandFrequenciesHz()
        if (gains.size != freqs.size) {
            gains = presetGainsFor(currentPresetName.takeIf { it != CUSTOM } ?: "Flat", freqs).toMutableList()
        }
        return gains.toList()
    }

    fun setEnabled(enabled: Boolean, audioSessionId: Int = 0) {
        isEnabled = enabled
        save()
        if (!enabled) {
            releaseEqualizer()
            updateLoudness() // la ganancia de salida sigue activa en modo directo
        } else {
            attachToAudioSession(audioSessionId.takeIf { it > 0 } ?: attachedSessionId, force = true)
        }
    }

    /** Se llama en cada STATE_READY; solo recrea los efectos si la sesión de audio cambió. */
    fun attachToAudioSession(audioSessionId: Int, force: Boolean = false) {
        if (audioSessionId <= 0) return
        val upToDate = audioSessionId == attachedSessionId &&
            (equalizer != null) == isEnabled &&
            (loudness != null) == (loudnessGainMb() > 0)
        if (!force && upToDate) return
        release()
        attachedSessionId = audioSessionId
        if (isEnabled) {
            try {
                val eq = Equalizer(0, audioSessionId).apply { enabled = true }
                equalizer = eq
                prefs.edit().putString("band_freqs", bandFrequenciesHz().joinToString(",")).apply()
                applyGainsToHardware()
                updateBassBoost()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        updateLoudness()
    }

    fun applyPreset(presetName: String) {
        if (presets.none { it.name == presetName }) return
        currentPresetName = presetName
        gains = presetGainsFor(presetName, bandFrequenciesHz()).toMutableList()
        applyGainsToHardware()
        save()
    }

    fun setBandGain(bandIndex: Int, gainDb: Float) {
        val current = currentGains()
        if (bandIndex !in current.indices) return
        gains[bandIndex] = gainDb
        currentPresetName = CUSTOM
        // Se reaplica toda la curva: al cambiar la mayor subida cambia el margen de todas las bandas
        applyGainsToHardware()
        save()
    }

    fun setBassBoost(enabled: Boolean) {
        bassBoostEnabled = enabled
        save()
        updateBassBoost()
        applyGainsToHardware() // el margen depende de si el Bass Boost está activo
    }

    fun setLoudness(enabled: Boolean) {
        loudnessEnabled = enabled
        save()
        updateLoudness()
    }

    private fun updateBassBoost() {
        try {
            if (bassBoostEnabled && isEnabled && attachedSessionId > 0) {
                if (bassBoost == null) bassBoost = BassBoost(0, attachedSessionId)
                bassBoost?.apply {
                    setStrength(300)
                    enabled = true
                }
            } else {
                bassBoost?.release()
                bassBoost = null
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun setOutputBoost(db: Int) {
        outputBoostDb = db.coerceIn(0, MAX_OUTPUT_BOOST_DB)
        save()
        updateLoudness()
    }

    /** Ganancia total del LoudnessEnhancer: ganancia de salida + el extra del switch LOUDNESS (si el DSP está activo). */
    private fun loudnessGainMb(): Int =
        outputBoostDb * 100 + if (loudnessEnabled && isEnabled) LOUDNESS_GAIN_MB else 0

    private fun updateLoudness() {
        try {
            val gainMb = loudnessGainMb()
            if (gainMb > 0 && attachedSessionId > 0) {
                if (loudness == null) loudness = LoudnessEnhancer(attachedSessionId)
                loudness?.apply {
                    setTargetGain(gainMb)
                    enabled = true
                }
            } else {
                loudness?.release()
                loudness = null
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Margen anti-saturación (dB) que se resta a todas las bandas: el Equalizer de Android no tiene preamplificador,
     * así que subir una banda +4 dB sobre un MP3 ya masterizado al máximo lo recorta (ruido/distorsión en los golpes).
     * Restando la mayor subida, la curva conserva su forma pero nunca supera el nivel original. Con Bass Boost
     * se reservan 3 dB más para los graves que añade.
     */
    private fun headroomDb(): Float {
        val maxBoost = currentGains().maxOrNull()?.coerceAtLeast(0f) ?: 0f
        return maxBoost + if (bassBoostEnabled) 3f else 0f
    }

    private fun applyGainsToHardware() {
        val eq = equalizer ?: return
        try {
            val current = currentGains()
            val headroom = headroomDb()
            current.forEachIndexed { index, db ->
                if (index < eq.numberOfBands) eq.setBandLevel(index.toShort(), toMillibels(eq, db - headroom))
            }
            // Curva plana y sin Bass Boost: el ecualizador queda apagado y el audio sale sin procesar
            eq.enabled = bassBoostEnabled || current.any { kotlin.math.abs(it) > 0.05f }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun toMillibels(eq: Equalizer, db: Float): Short {
        val range = eq.bandLevelRange
        return (db * 100).toInt().coerceIn(range[0].toInt(), range[1].toInt()).toShort()
    }

    /** Interpola la curva del preset (10 puntos estándar) en escala logarítmica a las frecuencias dadas. */
    private fun presetGainsFor(presetName: String, freqsHz: List<Int>): List<Float> {
        val curve = presets.find { it.name == presetName }?.bandGains ?: return freqsHz.map { 0f }
        val logs = PRESET_FREQS_HZ.map { ln(it.toDouble()) }
        return freqsHz.map { f ->
            val x = ln(f.coerceAtLeast(1).toDouble())
            when {
                x <= logs.first() -> curve.first()
                x >= logs.last() -> curve.last()
                else -> {
                    val i = logs.indexOfLast { it <= x }
                    val t = ((x - logs[i]) / (logs[i + 1] - logs[i])).toFloat()
                    curve[i] + (curve[i + 1] - curve[i]) * t
                }
            }
        }
    }

    private fun save() {
        prefs.edit()
            .putBoolean("enabled", isEnabled)
            .putBoolean("bass_boost", bassBoostEnabled)
            .putBoolean("loudness", loudnessEnabled)
            .putInt("output_boost_db_v3", outputBoostDb)
            .putString("preset", currentPresetName)
            .putString("gains", gains.joinToString(","))
            .apply()
    }

    /** Libera solo ecualizador y Bass Boost (la ganancia de salida y la sesión se conservan). */
    private fun releaseEqualizer() {
        try {
            equalizer?.release()
            bassBoost?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        equalizer = null
        bassBoost = null
    }

    fun release() {
        releaseEqualizer()
        try {
            loudness?.release()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        loudness = null
        attachedSessionId = 0
    }

    companion object {
        const val CUSTOM = "Custom"
        // +3 dB: con +6 dB el limitador aplastaba la música ya fuerte y se oía distorsión
        private const val LOUDNESS_GAIN_MB = 300
        // Activa por defecto: solo sube el nivel (no ecualiza); las fuentes de internet vienen más bajas que el radio
        const val DEFAULT_OUTPUT_BOOST_DB = 9
        const val MAX_OUTPUT_BOOST_DB = 12
        val OUTPUT_BOOST_OPTIONS_DB = listOf(0, 3, 6, 9, 12)
        private val PRESET_FREQS_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        private val DEFAULT_BAND_FREQS_HZ = listOf(60, 230, 910, 3600, 14000)
    }
}

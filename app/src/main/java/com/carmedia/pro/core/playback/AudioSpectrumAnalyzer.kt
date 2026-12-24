package com.carmedia.pro.core.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Espectro real del audio que reproduce ExoPlayer (radio, música, video y TV).
 *
 * Recibe el PCM decodificado a través de un [TeeAudioProcessor] (no necesita permiso de micrófono, a diferencia de
 * android.media.audiofx.Visualizer), calcula una FFT de 1024 puntos y lo reparte en [BAR_COUNT] bandas logarítmicas.
 * La UI llama a [levelsForPlayback] en cada fotograma: el PCM llega aquí antes de pasar por el búfer de AudioTrack
 * (250-750 ms), así que cada cálculo se guarda con su posición en el audio y se muestra el que corresponde a lo que
 * realmente suena según el reloj del reproductor. [isActive] indica si llegó audio en los últimos 400 ms.
 */
@UnstableApi
object AudioSpectrumAnalyzer : TeeAudioProcessor.AudioBufferSink {

    const val BAR_COUNT = 72
    private const val FFT_SIZE = 1024
    private const val MIN_FREQ = 40f
    private const val MAX_FREQ = 16000f
    private const val ANALYSIS_INTERVAL_MS = 33L

    // Niveles 0..1 por banda (graves a la izquierda). Se reemplaza el arreglo completo para que la UI nunca vea uno a medias.
    @Volatile
    var levels: FloatArray = FloatArray(BAR_COUNT)
        private set

    @Volatile
    private var lastUpdateMs = 0L

    val isActive: Boolean
        get() = SystemClock.elapsedRealtime() - lastUpdateMs < 400L

    private var sampleRate = 44100
    private var channels = 2
    private var encoding = C.ENCODING_PCM_16BIT

    private val ring = FloatArray(FFT_SIZE)
    private var ringPos = 0
    private var lastAnalysisMs = 0L

    // Historial de cálculos: frame (desde el último flush) en que termina la ventana analizada -> niveles
    private const val HISTORY = 96
    private val historyFrames = LongArray(HISTORY)
    private val historyLevels = arrayOfNulls<FloatArray>(HISTORY)
    // Sin candados: el hilo de audio nunca espera a la UI (un bloqueo ahí puede causar chasquidos en equipos lentos).
    // La UI lee una instantánea de head/count; leer una ranura que se está reescribiendo solo afecta a un fotograma.
    @Volatile
    private var historyCount = 0
    @Volatile
    private var historyHead = 0

    @Volatile
    private var framesSinceFlush = 0L

    // Cambia en cada flush (nuevo stream, seek): la UI toma ahí la posición base del reproductor
    @Volatile
    var flushGeneration = 0
        private set

    // Lado UI (hilo principal): posición del reproductor al detectar el último flush
    private var seenGeneration = -1
    private var basePositionMs = 0L
    // Latencia medida entre lo recibido aquí y lo que suena (búfer de AudioTrack + salida)
    private var latencyMs = 300L

    private val window = FloatArray(FFT_SIZE) { i -> (0.5f - 0.5f * cos(2.0 * Math.PI * i / (FFT_SIZE - 1)).toFloat()) }
    private val re = FloatArray(FFT_SIZE)
    private val im = FloatArray(FFT_SIZE)
    private val smoothed = FloatArray(BAR_COUNT)
    private var peakRef = 1e-3f
    private var bandEdges = IntArray(BAR_COUNT + 1)

    init {
        computeBandEdges()
    }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        sampleRate = sampleRateHz
        channels = max(1, channelCount)
        this.encoding = encoding
        ringPos = 0
        framesSinceFlush = 0L
        historyCount = 0
        historyHead = 0
        computeBandEdges()
        flushGeneration++
    }

    // Lo fija MediaSourceManager: devuelve player.currentPosition (leer solo desde el hilo principal)
    var playerPositionProvider: (() -> Long)? = null

    /** Niveles sincronizados con lo que suena; sin reproductor conocido devuelve los últimos calculados. */
    fun syncedLevels(): FloatArray {
        val provider = playerPositionProvider ?: return levels
        return levelsForPlayback(provider())
    }

    /**
     * Niveles sincronizados con lo que se escucha. Llamar desde el hilo principal con la posición actual del
     * reproductor (player.currentPosition), que avanza al ritmo del audio que sale por el altavoz.
     */
    fun levelsForPlayback(playerPositionMs: Long): FloatArray {
        val gen = flushGeneration
        val rate = sampleRate.coerceAtLeast(1)
        val writtenMs = framesSinceFlush * 1000L / rate
        if (gen != seenGeneration) {
            // Si se detecta justo al empezar, aún no ha sonado nada y esta posición equivale al frame 0.
            // Si se detecta tarde (el gráfico no estaba en pantalla), se descuenta lo que ya sonó según la latencia conocida.
            seenGeneration = gen
            basePositionMs = playerPositionMs - (writtenMs - latencyMs).coerceAtLeast(0L)
        }
        val playedMs = (playerPositionMs - basePositionMs).coerceAtLeast(0L)
        if (playedMs > 500L && writtenMs > playedMs) {
            latencyMs = (latencyMs * 9 + (writtenMs - playedMs)) / 10
        }
        val audibleFrame = playedMs * rate / 1000L
        val count = historyCount
        val head = historyHead
        if (count == 0) return levels
        // Último cálculo cuya ventana ya terminó de sonar
        var best: FloatArray? = null
        var oldest: FloatArray? = null
        for (n in 0 until count) {
            val idx = (head - 1 - n + HISTORY) % HISTORY
            oldest = historyLevels[idx]
            if (historyFrames[idx] <= audibleFrame) {
                best = historyLevels[idx]
                break
            }
        }
        return best ?: oldest ?: levels
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        val buf = buffer.duplicate().order(ByteOrder.nativeOrder())
        when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val frameBytes = 2 * channels
                while (buf.remaining() >= frameBytes) {
                    var sum = 0f
                    for (c in 0 until channels) sum += buf.short / 32768f
                    push(sum / channels)
                    framesSinceFlush++
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                val frameBytes = 4 * channels
                while (buf.remaining() >= frameBytes) {
                    var sum = 0f
                    for (c in 0 until channels) sum += buf.float
                    push(sum / channels)
                    framesSinceFlush++
                }
            }
            else -> return // Otros formatos (24/32 bits enteros) son raros en streaming; se usa la animación de respaldo
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastAnalysisMs >= ANALYSIS_INTERVAL_MS) {
            lastAnalysisMs = now
            analyze()
            lastUpdateMs = now
        }
    }

    private fun push(sample: Float) {
        ring[ringPos] = sample
        ringPos = (ringPos + 1) % FFT_SIZE
    }

    private fun computeBandEdges() {
        val binHz = sampleRate.toFloat() / FFT_SIZE
        val maxFreq = min(MAX_FREQ, sampleRate / 2f - binHz)
        val ratio = maxFreq / MIN_FREQ
        val edges = IntArray(BAR_COUNT + 1)
        var prev = 0
        for (b in 0..BAR_COUNT) {
            val freq = MIN_FREQ * ratio.pow(b.toFloat() / BAR_COUNT)
            // Cada banda cubre al menos un bin, así los graves no quedan vacíos
            val bin = max((freq / binHz).toInt(), if (b == 0) 1 else prev + 1)
            edges[b] = min(bin, FFT_SIZE / 2 - 1)
            prev = edges[b]
        }
        bandEdges = edges
    }

    private fun analyze() {
        // Ventana Hann sobre las últimas FFT_SIZE muestras
        for (i in 0 until FFT_SIZE) {
            re[i] = ring[(ringPos + i) % FFT_SIZE] * window[i]
            im[i] = 0f
        }
        fft(re, im)

        val edges = bandEdges
        val raw = FloatArray(BAR_COUNT)
        var frameMax = 0f
        for (b in 0 until BAR_COUNT) {
            val from = edges[b]
            val to = max(edges[b + 1], from + 1)
            var acc = 0f
            for (k in from until min(to, FFT_SIZE / 2)) {
                acc = max(acc, sqrt(re[k] * re[k] + im[k] * im[k]))
            }
            // Compensa la caída natural de energía en agudos (~3 dB por octava)
            val tilt = 1f + 1.6f * b / BAR_COUNT
            raw[b] = acc * tilt
            frameMax = max(frameMax, raw[b])
        }

        // Normalización automática con memoria lenta: el volumen de la emisora no cambia la escala del gráfico
        peakRef = max(frameMax, peakRef * 0.995f).coerceAtLeast(1e-3f)

        val out = FloatArray(BAR_COUNT)
        for (b in 0 until BAR_COUNT) {
            // Escala logarítmica (~45 dB de rango visible)
            val db = 20f * (ln((raw[b] / peakRef).coerceAtLeast(1e-6f)) / ln(10f))
            val target = ((db + 45f) / 45f).coerceIn(0f, 1f)
            // Subida rápida, caída suave
            smoothed[b] = if (target > smoothed[b]) smoothed[b] + (target - smoothed[b]) * 0.65f
            else smoothed[b] + (target - smoothed[b]) * 0.18f
            out[b] = smoothed[b]
        }
        levels = out
        val head = historyHead
        historyFrames[head] = framesSinceFlush
        historyLevels[head] = out
        historyHead = (head + 1) % HISTORY
        if (historyCount < HISTORY) historyCount++
    }

    /** FFT radix-2 in situ. */
    private fun fft(x: FloatArray, y: FloatArray) {
        val n = x.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                var t = x[i]; x[i] = x[j]; x[j] = t
                t = y[i]; y[i] = y[j]; y[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2.0 * Math.PI / len
            val wr = cos(ang).toFloat()
            val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until len / 2) {
                    val a = i + k
                    val b = a + len / 2
                    val tr = x[b] * cr - y[b] * ci
                    val ti = x[b] * ci + y[b] * cr
                    x[b] = x[a] - tr; y[b] = y[a] - ti
                    x[a] += tr; y[a] += ti
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

package com.carmedia.pro.core.playback

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.carmedia.pro.data.model.VideoItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Portadas de video que no quedan en negro.
 *
 * Antes la miniatura salía del primer fotograma (o del segundo 3,5), que en muchos videos es negro por el fundido
 * de entrada o la intro. Aquí se prueban varios puntos del video (10 %, 25 %, 40 %, 60 %…) y se elige el primer
 * fotograma con imagen visible; si todos son oscuros se usa el más claro. El resultado se guarda en disco, así cada
 * video se procesa una sola vez.
 */
object VideoThumbnailProvider {

    /** Pocas extracciones a la vez: decodificar video es pesado para el procesador de una radio de coche. */
    private val permits = Semaphore(2)
    private val extractionScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val failed =java.util.Collections.synchronizedSet(mutableSetOf<String>())

    private const val THUMB_WIDTH = 480
    private const val DARK_LUMA = 28 // 0-255: por debajo, el fotograma se considera "negro"
    private const val TIMEOUT_MS = 20_000L

    /** Portada "de verdad" (cartel por URL de internet) que vale la pena mostrar tal cual. */
    fun remotePosterUrl(video: VideoItem): String? =
        video.thumbnailUrl?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?.takeIf { it != video.videoUri }

    /** Archivo de portada ya generado (sin trabajo), o null. */
    fun cachedThumbnail(context: Context, video: VideoItem): File? = cachedThumbnail(context, video.videoUri)

    fun cachedThumbnail(context: Context, videoUri: String): File? =
        cacheFile(context, videoUri).takeIf { it.exists() && it.length() > 0 }

    /** Devuelve la portada generada para [video], creándola si hace falta. Null si no se puede extraer. */
    suspend fun thumbnailFor(context: Context, video: VideoItem): File? {
        val uri = video.videoUri
        cachedThumbnail(context, video)?.let { return it }
        if (!canExtract(uri) || uri in failed) return null
        return withContext(Dispatchers.IO) {
            permits.withPermit {
                cachedThumbnail(context, video)?.let { return@withPermit it }
                // MediaMetadataRetriever no se puede interrumpir: si tarda demasiado (red lenta, archivo dañado)
                // se deja terminar aparte y se libera el turno para los demás videos
                val job = extractionScope.async { extractBrightFrame(context, uri) }
                val bitmap = withTimeoutOrNull(TIMEOUT_MS) { job.await() }
                if (bitmap == null) {
                    failed.add(uri)
                    return@withPermit null
                }
                val out = cacheFile(context, uri)
                try {
                    out.parentFile?.mkdirs()
                    val tmp = File(out.parentFile, out.name + ".tmp")
                    FileOutputStream(tmp).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 82, it) }
                    tmp.renameTo(out)
                    notifySaved(uri, out)
                    out
                } catch (e: Exception) {
                    e.printStackTrace()
                    null
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    /** Sube cada vez que se guarda una portada nueva, para que las tarjetas visibles la muestren sin recargar. */
    private val _coversVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    val coversVersion: kotlinx.coroutines.flow.StateFlow<Int> = _coversVersion

    /** Aviso para el reproductor (p. ej. poner la portada en "Reproduciendo ahora"). Recibe la URI del video y el archivo. */
    @Volatile var onCoverSaved: ((String, File) -> Unit)? = null

    /** True si [bitmap] tiene imagen visible (no es un fotograma negro/oscuro). */
    fun isBright(bitmap: Bitmap): Boolean = averageLuma(bitmap) >= DARK_LUMA

    /**
     * Guarda como portada un fotograma capturado del reproductor mientras se ve el video. Es el respaldo para los
     * archivos que el lector de Android del equipo no puede decodificar (el reproductor usa decodificadores propios).
     * No sustituye una portada que ya exista.
     */
    suspend fun saveFromPlayback(context: Context, videoUri: String, frame: Bitmap): File? = withContext(Dispatchers.IO) {
        val out = cacheFile(context, videoUri)
        if (out.exists() && out.length() > 0) return@withContext out
        try {
            val scaled = if (frame.width > THUMB_WIDTH) {
                val h = (frame.height * THUMB_WIDTH.toFloat() / frame.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(frame, THUMB_WIDTH, h, true)
            } else frame
            out.parentFile?.mkdirs()
            val tmp = File(out.parentFile, out.name + ".tmp")
            FileOutputStream(tmp).use { scaled.compress(Bitmap.CompressFormat.JPEG, 82, it) }
            if (scaled !== frame) scaled.recycle()
            tmp.renameTo(out)
            failed.remove(videoUri)
            notifySaved(videoUri, out)
            out
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun notifySaved(videoUri: String, file: File) {
        _coversVersion.value = _coversVersion.value + 1
        try { onCoverSaved?.invoke(videoUri, file) } catch (_: Exception) { }
    }

    /** Directos (HLS/DASH) y listas no tienen un fotograma fijo que extraer. */
    private fun canExtract(uri: String): Boolean {
        val lower = uri.lowercase()
        if (lower.isBlank()) return false
        return listOf(".m3u8", ".m3u", ".mpd", "rtmp://", "rtsp://", "udp://").none { lower.contains(it) }
    }

    private fun extractBrightFrame(context: Context, uri: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            when {
                uri.startsWith("http://") || uri.startsWith("https://") -> retriever.setDataSource(uri, HashMap())
                uri.startsWith("/") -> retriever.setDataSource(uri)
                uri.startsWith("file://") -> retriever.setDataSource(Uri.parse(uri).path)
                else -> retriever.setDataSource(context, Uri.parse(uri))
            }
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val candidatesMs = if (durationMs > 0) {
                listOf(0.10, 0.25, 0.40, 0.60, 0.80, 0.05).map { (durationMs * it).toLong() }
            } else {
                listOf(5_000L, 15_000L, 30_000L, 60_000L, 1_000L)
            }

            var best: Bitmap? = null
            var bestLuma = -1
            for (ms in candidatesMs.distinct()) {
                val frame = frameAt(retriever, ms * 1000) ?: continue
                val luma = averageLuma(frame)
                if (luma >= DARK_LUMA) {
                    best?.recycle()
                    return frame
                }
                if (luma > bestLuma) {
                    best?.recycle()
                    best = frame
                    bestLuma = luma
                } else {
                    frame.recycle()
                }
            }
            return best
        } catch (e: Exception) {
            e.printStackTrace()
            return null
        } finally {
            try { retriever.release() } catch (_: Exception) { }
        }
    }

    private fun frameAt(retriever: MediaMetadataRetriever, timeUs: Long): Bitmap? = try {
        val raw = if (Build.VERSION.SDK_INT >= 27) {
            retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMB_WIDTH, THUMB_WIDTH)
        } else {
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        }
        if (raw != null && raw.width > THUMB_WIDTH) {
            val h = (raw.height * THUMB_WIDTH.toFloat() / raw.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(raw, THUMB_WIDTH, h, true).also { if (it !== raw) raw.recycle() }
        } else raw
    } catch (e: Exception) {
        null
    }

    /** Brillo medio (0-255) muestreando una rejilla de 16x16 puntos. */
    private fun averageLuma(bitmap: Bitmap): Int {
        val steps = 16
        var sum = 0L
        var n = 0
        for (yi in 0 until steps) {
            val y = ((yi + 0.5f) * bitmap.height / steps).toInt().coerceIn(0, bitmap.height - 1)
            for (xi in 0 until steps) {
                val x = ((xi + 0.5f) * bitmap.width / steps).toInt().coerceIn(0, bitmap.width - 1)
                val c = bitmap.getPixel(x, y)
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                sum += (r * 299 + g * 587 + b * 114) / 1000
                n++
            }
        }
        return if (n > 0) (sum / n).toInt() else 0
    }

    private fun cacheFile(context: Context, uri: String): File {
        val digest = MessageDigest.getInstance("MD5").digest(uri.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(File(context.filesDir, "video_covers"), "$digest.jpg")
    }
}

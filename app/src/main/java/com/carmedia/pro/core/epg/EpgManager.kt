package com.carmedia.pro.core.epg

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Xml
import com.carmedia.pro.CarMediaApp
import com.carmedia.pro.data.model.IptvChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/**
 * Guía de programación (XMLTV) real por canal.
 *
 * Cada canal de la lista trae `epg-url` (archivo XMLTV de su país/proveedor) y `epg-id` (id del canal dentro de ese archivo).
 * Las guías se descargan solo cuando se ve un canal que las usa, se guardan 12 h en caché y en memoria se conservan
 * únicamente los programas de los canales de la lista entre 3 h atrás y 36 h adelante.
 */
object EpgManager {

    data class Program(val start: Long, val stop: Long, val title: String)
    data class NowNext(val now: Program?, val next: Program?)

    private const val CACHE_MAX_AGE_MS = 12 * 60 * 60 * 1000L
    private const val MAX_CACHE_AGE_DELETE_MS = 3 * 24 * 60 * 60 * 1000L
    private const val MAX_CACHE_BYTES = 100L * 1024 * 1024
    // En datos móviles no se bajan guías enormes (p. ej. la de EE. UU. completa)
    private const val MAX_METERED_BYTES = 20L * 1024 * 1024
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val guides = ConcurrentHashMap<String, Map<String, List<Program>>>()
    private val loadedAt = ConcurrentHashMap<String, Long>()
    private val jobs = ConcurrentHashMap<String, Job>()

    // Se incrementa cada vez que llega una guía nueva para que la UI recalcule
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    /**
     * Programa actual y siguiente, por orden de preferencia:
     * 1. iptv-org (gatotv.com), 2. open-epg.com, 3. la guía que trae la lista (`epg-url`).
     */
    fun nowNext(channel: IptvChannel, nowMs: Long = System.currentTimeMillis()): NowNext? {
        IptvOrgGuide.siteId(channel)?.let { site ->
            IptvOrgGuide.programs(site)?.let { pick(it, nowMs) }?.let { return it }
        }
        OpenEpgGuide.ref(channel)?.let { (url, id) ->
            guides[url]?.get(id)?.let { pick(it, nowMs) }?.let { return it }
        }
        val url = channel.epgUrl ?: return null
        val id = channel.epgId ?: return null
        val programs = guides[url]?.get(id) ?: return null
        return pick(programs, nowMs)
    }

    private fun pick(programs: List<Program>, nowMs: Long): NowNext? {
        val idx = programs.indexOfFirst { nowMs < it.stop }
        if (idx < 0) return null
        val current = programs[idx].takeIf { it.start <= nowMs }
        val next = programs.getOrNull(if (current != null) idx + 1 else idx)
        if (current == null && next == null) return null
        return NowNext(current, next)
    }

    private fun hasUpcoming(programs: List<Program>?): Boolean {
        val now = System.currentTimeMillis()
        return programs?.any { it.stop > now } == true
    }

    /**
     * Asegura que la guía del canal esté cargada (no bloquea). Prueba las fuentes en orden y se detiene en la primera
     * que tenga programación para ese canal: iptv-org → open-epg → guía de la lista.
     */
    fun request(context: Context, channel: IptvChannel) {
        val appContext = context.applicationContext
        IptvOrgGuide.init(appContext)
        OpenEpgGuide.init(appContext)
        val key = "chain:${channel.id}"
        if (jobs[key]?.isActive == true) return
        jobs[key] = scope.launch {
            // 1. iptv-org
            IptvOrgGuide.siteId(channel)?.let { site ->
                val ok = IptvOrgGuide.isFresh(site) || try {
                    IptvOrgGuide.load(appContext, site)
                } catch (e: Exception) {
                    e.printStackTrace()
                    false
                }
                if (ok && hasUpcoming(IptvOrgGuide.programs(site))) {
                    _version.value = _version.value + 1
                    return@launch
                }
            }
            // 2. open-epg
            OpenEpgGuide.ref(channel)?.let { (url, id) ->
                if (loadXmltv(appContext, url) { OpenEpgGuide.idsFor(url) } && hasUpcoming(guides[url]?.get(id))) {
                    _version.value = _version.value + 1
                    return@launch
                }
            }
            // 3. guía de la lista
            val url = channel.epgUrl ?: return@launch
            if (loadXmltv(appContext, url) { CarMediaApp.instance.database.iptvDao().getEpgIdsForUrl(url).toSet() }) {
                _version.value = _version.value + 1
            }
        }
    }

    private val urlLocks = ConcurrentHashMap<String, Mutex>()

    /** Descarga (o toma de caché) y lee una guía XMLTV quedándose solo con los canales [wanted]. True si quedó cargada. */
    private suspend fun loadXmltv(context: Context, url: String, wanted: suspend () -> Set<String>): Boolean {
        val lock = urlLocks.getOrPut(url) { Mutex() }
        return lock.withLock {
            val fresh = loadedAt[url]?.let { System.currentTimeMillis() - it < CACHE_MAX_AGE_MS } == true
            if (fresh && guides.containsKey(url)) return@withLock true
            try {
                val ids = wanted().toHashSet()
                if (ids.isEmpty()) return@withLock false
                val file = cachedGuide(context, url) ?: return@withLock false
                guides[url] = parse(file, ids)
                loadedAt[url] = System.currentTimeMillis()
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
    }

    private fun cachedGuide(context: Context, url: String): File? {
        val dir = File(context.cacheDir, "epg").apply { mkdirs() }
        val file = File(dir, md5(url) + ".xml")
        val age = System.currentTimeMillis() - file.lastModified()
        if (file.exists() && file.length() > 0 && age < CACHE_MAX_AGE_MS) return file
        return try {
            download(context, url, file)
            trimCache(dir, keep = file)
            file
        } catch (e: Exception) {
            e.printStackTrace()
            // Sin red: se usa la guía vieja si existe
            file.takeIf { it.exists() && it.length() > 0 }
        }
    }

    /**
     * La caché de guías podía crecer sin límite (la de EE. UU. pesa ~60 MB). Se borran las guías de más de 3 días
     * y, si aun así se superan 100 MB, las menos usadas recientemente.
     */
    private fun trimCache(dir: File, keep: File) {
        try {
            val now = System.currentTimeMillis()
            val files = dir.listFiles()?.filter { it.isFile && it != keep } ?: return
            files.filter { now - it.lastModified() > MAX_CACHE_AGE_DELETE_MS }.forEach { it.delete() }
            val remaining = (dir.listFiles()?.filter { it.isFile } ?: return).sortedByDescending { it.lastModified() }
            var total = 0L
            for (f in remaining) {
                total += f.length()
                if (total > MAX_CACHE_BYTES && f != keep) f.delete()
            }
        } catch (e: Exception) {
            android.util.Log.w("CarMediaPro", "No se pudo limpiar la caché EPG", e)
        }
    }

    private fun download(context: Context, url: String, target: File) {
        var current = URL(url)
        var conn: HttpURLConnection
        var redirects = 0
        while (true) {
            conn = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
            }
            val code = conn.responseCode
            if (code in 300..399 && redirects < 5) {
                val location = conn.getHeaderField("Location") ?: break
                current = URL(current, location)
                conn.disconnect()
                redirects++
                continue
            }
            if (code != HttpURLConnection.HTTP_OK) {
                conn.disconnect()
                throw IllegalStateException("EPG HTTP $code: $url")
            }
            break
        }
        if (isMetered(context) && conn.contentLengthLong > MAX_METERED_BYTES) {
            conn.disconnect()
            throw IllegalStateException("EPG demasiado grande para datos móviles: $url")
        }
        val tmp = File(target.parentFile, target.name + ".tmp")
        conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        conn.disconnect()
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    private fun parse(file: File, wanted: Set<String>): Map<String, List<Program>> {
        val now = System.currentTimeMillis()
        val from = now - 3 * 60 * 60 * 1000L
        val until = now + 36 * 60 * 60 * 1000L
        val format = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US)
        val result = HashMap<String, MutableList<Program>>()

        openMaybeGzip(file).use { input ->
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(input, null)
            var channelId: String? = null
            var start = 0L
            var stop = 0L
            var title: String? = null
            var inTitle = false
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "programme" -> {
                            val ch = parser.getAttributeValue(null, "channel")
                            channelId = null
                            if (ch != null && ch in wanted) {
                                start = parseTime(format, parser.getAttributeValue(null, "start"))
                                stop = parseTime(format, parser.getAttributeValue(null, "stop"))
                                if (stop > from && start < until) channelId = ch
                            }
                            title = null
                        }
                        "title" -> inTitle = channelId != null && title == null
                    }
                    XmlPullParser.TEXT -> if (inTitle) title = parser.text?.trim()
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "title" -> inTitle = false
                        "programme" -> {
                            val ch = channelId
                            val t = title
                            // Algunas guías rellenan huecos con títulos como "No Data": se ignoran
                            if (ch != null && !t.isNullOrEmpty() && !isPlaceholderTitle(t)) {
                                result.getOrPut(ch) { mutableListOf() }.add(Program(start, stop, t))
                            }
                            channelId = null
                        }
                    }
                }
                event = parser.next()
            }
        }
        return result.mapValues { (_, list) -> list.sortedBy { it.start } }
    }

    private fun isPlaceholderTitle(title: String): Boolean {
        val t = title.trim().lowercase(Locale.ROOT)
        return t == "no data" || t == "no data available" || t == "no information" || t == "sin información" ||
            t == "to be announced" || t == "tba" || t == "n/a"
    }

    private fun openMaybeGzip(file: File): InputStream {
        val input = BufferedInputStream(file.inputStream())
        input.mark(2)
        val b1 = input.read()
        val b2 = input.read()
        input.reset()
        return if (b1 == 0x1f && b2 == 0x8b) GZIPInputStream(input, 65536) else input
    }

    private fun parseTime(format: SimpleDateFormat, value: String?): Long {
        if (value.isNullOrBlank()) return 0L
        return try {
            val v = value.trim()
            // Algunas guías omiten la zona horaria: se asume UTC
            format.parse(if (v.length <= 14) "$v +0000" else v)?.time ?: 0L
        } catch (e: Exception) {
            0L
        }
    }

    private fun isMetered(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun md5(s: String): String =
        MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}

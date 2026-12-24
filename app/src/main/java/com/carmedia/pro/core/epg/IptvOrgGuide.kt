package com.carmedia.pro.core.epg

import android.content.Context
import com.carmedia.pro.data.model.IptvChannel
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * Guía principal: la de iptv-org.
 *
 * iptv-org no publica archivos de guía listos: su proyecto (github.com/iptv-org/epg) indica de qué sitio sale la guía
 * de cada canal y la lee de allí. Para los canales latinoamericanos, incluidos los dominicanos, ese sitio es
 * gatotv.com. La app hace la misma lectura que el "grabber" de iptv-org para gatotv:
 * `https://www.gatotv.com/canal/{site_id}/{AAAA-MM-DD}`, filas `tbl_EPG_row` con hora de inicio, fin y título.
 *
 * La tabla canal → site_id (`assets/epg_iptvorg.json`) se generó desde el índice `guides.json` de iptv-org, con alias
 * para los ids propios de la lista (p. ej. `Telemicro.dr` → `Telemicro.do`).
 */
object IptvOrgGuide {

    private const val CACHE_MAX_AGE_MS = 6 * 60 * 60 * 1000L
    private const val DEFAULT_UTC_OFFSET_H = -5 // la que usa iptv-org si la página no indica otra
    private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    @Volatile private var cacheCleaned = false
    @Volatile private var siteIds: Map<String, String>? = null
    private val programs = ConcurrentHashMap<String, List<EpgManager.Program>>()
    private val loadedAt = ConcurrentHashMap<String, Long>()

    private val rowRegex = Regex("""<tr class="tbl_EPG_row[^"]*"(.*?)</tr>""", RegexOption.DOT_MATCHES_ALL)
    private val timeRegex = Regex("""<time datetime="(\d{1,2}):(\d{2})"""")
    private val spanRegex = Regex("""<span>([^<]+)</span>""")
    private val offsetRegex = Regex("""utcOffset:\s*(-?\d+(?:\.\d+)?)""")

    fun init(context: Context) {
        if (siteIds != null) return
        siteIds = try {
            val json = context.assets.open("epg_iptvorg.json").bufferedReader().use { it.readText() }
            val obj = JSONObject(json).getJSONObject("gatotv")
            obj.keys().asSequence().associateWith { obj.getString(it) }
        } catch (e: Exception) {
            e.printStackTrace()
            emptyMap()
        }
    }

    /** site_id de gatotv para el canal (por su tvg-id, sin el sufijo "@HD"), o null si iptv-org no tiene su guía. */
    fun siteId(channel: IptvChannel): String? {
        val ids = siteIds ?: return null
        val base = channel.tvgId?.substringBefore('@')?.takeIf { it.isNotBlank() } ?: return null
        return ids[base]
    }

    fun programs(site: String): List<EpgManager.Program>? = programs[site]

    fun isFresh(site: String): Boolean =
        loadedAt[site]?.let { System.currentTimeMillis() - it < CACHE_MAX_AGE_MS } == true

    /** Descarga (o lee de caché) hoy y mañana. True si hay programas para ahora o más adelante. */
    fun load(context: Context, site: String): Boolean {
        val dir = File(context.cacheDir, "epg_iptvorg").apply { mkdirs() }
        if (!cacheCleaned) {
            // Una página por canal y día: sin esto la caché crecía sin límite
            cacheCleaned = true
            val limit = System.currentTimeMillis() - 2 * 24 * 60 * 60 * 1000L
            dir.listFiles()?.forEach { if (it.lastModified() < limit) it.delete() }
        }
        // Días según la hora de República Dominicana / Latinoamérica (UTC-4): ayer cubre la madrugada
        val cal = Calendar.getInstance(TimeZone.getTimeZone("GMT-4"))
        val days = (-1..1).map { delta ->
            val c = cal.clone() as Calendar
            c.add(Calendar.DAY_OF_MONTH, delta)
            Triple(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        }
        val all = mutableListOf<EpgManager.Program>()
        for ((y, m, d) in days) {
            val date = "%04d-%02d-%02d".format(y, m, d)
            val html = cachedPage(dir, site, date) ?: continue
            all += parseDay(html, y, m, d)
        }
        val now = System.currentTimeMillis()
        val list = all.distinctBy { it.start }.sortedBy { it.start }
            .filter { it.stop > now - 3 * 60 * 60 * 1000L }
        if (list.none { it.stop > now }) return false
        programs[site] = list
        loadedAt[site] = now
        return true
    }

    private fun cachedPage(dir: File, site: String, date: String): String? {
        val file = File(dir, "${site.replace(Regex("[^A-Za-z0-9_-]"), "_")}_$date.html")
        if (file.exists() && file.length() > 0 && System.currentTimeMillis() - file.lastModified() < CACHE_MAX_AGE_MS) {
            return file.readText()
        }
        return try {
            val conn = (URL("https://www.gatotv.com/canal/$site/$date").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 15000
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept-Language", "es")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_OK) return file.takeIf { it.exists() }?.readText()
                val html = conn.inputStream.bufferedReader().use { it.readText() }
                file.writeText(html)
                html
            } finally {
                conn.disconnect()
            }
        } catch (e: Exception) {
            // Sin red: se usa la copia vieja si existe
            file.takeIf { it.exists() && it.length() > 0 }?.readText()
        }
    }

    /** Filas de un día: hora de inicio/fin (hora local de la página) y título. Cruces de medianoche → día siguiente. */
    private fun parseDay(html: String, year: Int, month: Int, day: Int): List<EpgManager.Program> {
        val offsetH = offsetRegex.find(html)?.groupValues?.get(1)?.toDoubleOrNull() ?: DEFAULT_UTC_OFFSET_H.toDouble()
        val tz = TimeZone.getTimeZone("UTC")
        val baseCal = Calendar.getInstance(tz).apply {
            clear()
            set(year, month - 1, day, 0, 0, 0)
        }
        val dayStartUtc = baseCal.timeInMillis - (offsetH * 3_600_000).toLong()
        val result = mutableListOf<EpgManager.Program>()
        var dayShift = 0L
        var lastStart = -1L
        for (row in rowRegex.findAll(html)) {
            val body = row.groupValues[1]
            val times = timeRegex.findAll(body).toList()
            if (times.size < 2) continue
            val title = spanRegex.findAll(body).map { decode(it.groupValues[1]).trim() }.firstOrNull { it.isNotEmpty() } ?: continue
            fun minutes(m: MatchResult) = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
            var start = dayStartUtc + dayShift + minutes(times[0]) * 60_000L
            if (lastStart >= 0 && start < lastStart) { // la lista pasó de medianoche
                dayShift += 24 * 3_600_000L
                start += 24 * 3_600_000L
            }
            var stop = dayStartUtc + dayShift + minutes(times[1]) * 60_000L
            if (stop <= start) stop += 24 * 3_600_000L
            lastStart = start
            result += EpgManager.Program(start, stop, title)
        }
        return result
    }

    private fun decode(s: String): String =
        if ('&' in s) android.text.Html.fromHtml(s, android.text.Html.FROM_HTML_MODE_LEGACY).toString() else s
}

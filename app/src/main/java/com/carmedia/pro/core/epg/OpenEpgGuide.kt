package com.carmedia.pro.core.epg

import android.content.Context
import com.carmedia.pro.data.model.IptvChannel
import org.json.JSONObject

/**
 * Segunda fuente de guía: open-epg.com (archivos XMLTV gratuitos por país, actualizados a diario).
 *
 * open-epg identifica cada canal por un nombre largo (p. ej. "Canal 5 de República Dominicana (Telemicro).do"), no
 * por los tvg-id de la lista, así que `assets/epg_openepg.json` guarda la equivalencia tvg-id → (guía, id del canal).
 * Esa tabla se generó cruzando el país (group-title) y el nombre del canal; solo incluye coincidencias exactas.
 */
object OpenEpgGuide {

    @Volatile private var files: Map<String, String> = emptyMap()          // nombre de guía -> URL .xml.gz
    @Volatile private var channels: Map<String, Pair<String, String>> = emptyMap() // tvg-id -> (guía, id)
    @Volatile private var idsByUrl: Map<String, Set<String>> = emptyMap()
    @Volatile private var loaded = false

    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            try {
                val json = JSONObject(context.assets.open("epg_openepg.json").bufferedReader().use { it.readText() })
                val f = json.getJSONObject("files")
                files = f.keys().asSequence().associateWith { f.getString(it) }
                val c = json.getJSONObject("channels")
                channels = c.keys().asSequence().associateWith { k ->
                    val arr = c.getJSONArray(k)
                    // La lista de canales de open-epg trae "&amp;" sin decodificar; el lector XML devuelve "&"
                    arr.getString(0) to arr.getString(1).replace("&amp;", "&")
                }
                idsByUrl = channels.values
                    .mapNotNull { (guide, id) -> files[guide]?.let { it to id } }
                    .groupBy({ it.first }, { it.second })
                    .mapValues { it.value.toSet() }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            loaded = true
        }
    }

    /** (URL de la guía, id del canal en ella) para este canal, o null si open-epg no lo tiene. */
    fun ref(channel: IptvChannel): Pair<String, String>? {
        val base = channel.tvgId?.substringBefore('@')?.takeIf { it.isNotBlank() } ?: return null
        val (guide, id) = channels[base] ?: return null
        val url = files[guide] ?: return null
        return url to id
    }

    /** Ids de todos los canales de la lista que usan esta guía (para leer el archivo una sola vez). */
    fun idsFor(url: String): Set<String> = idsByUrl[url] ?: emptySet()
}

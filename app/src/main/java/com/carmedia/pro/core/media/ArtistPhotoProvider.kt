package com.carmedia.pro.core.media

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer

/**
 * Fotos de artistas para la vista "Artistas".
 *
 * Los MP3 no traen foto del artista, así que se busca por nombre en la API pública de Deezer (sin clave). Solo se
 * acepta un resultado cuyo nombre coincida con el del artista, para no poner la foto de otra persona. El resultado
 * (o "sin foto") se guarda: cada artista se consulta una sola vez; los que no tienen foto se reintentan a los 7 días.
 */
object ArtistPhotoProvider {

    private const val PREFS = "carmedia_artist_photos"
    private const val RETRY_MISSING_MS = 7L * 24 * 60 * 60 * 1000
    private val permits = Semaphore(2)

    /** URL guardada de una consulta anterior (sin red), o null. */
    fun cached(context: Context, artist: String): String? =
        prefs(context).getString(key(artist), null)?.takeIf { it.startsWith("http") }

    /** URL de la foto del artista, buscándola en internet si aún no se conoce. Null si no hay. */
    suspend fun photoUrl(context: Context, artist: String): String? {
        val name = searchName(artist) ?: return null
        val prefs = prefs(context)
        val k = key(artist)
        prefs.getString(k, null)?.let { saved ->
            if (saved.startsWith("http")) return saved
            val checkedAt = saved.removePrefix("none:").toLongOrNull() ?: 0L
            if (System.currentTimeMillis() - checkedAt < RETRY_MISSING_MS) return null
        }
        return withContext(Dispatchers.IO) {
            permits.withPermit {
                prefs.getString(k, null)?.takeIf { it.startsWith("http") }?.let { return@withPermit it }
                val result = try {
                    queryDeezer(name)
                } catch (e: Exception) {
                    // Sin conexión: no se guarda nada para volver a intentarlo la próxima vez
                    return@withPermit null
                }
                prefs.edit().putString(k, result ?: "none:${System.currentTimeMillis()}").apply()
                result
            }
        }
    }

    private fun queryDeezer(name: String): String? {
        val url = URL("https://api.deezer.com/search/artist?limit=5&q=" + URLEncoder.encode(name, "UTF-8"))
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw java.io.IOException("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val data = JSONObject(body).optJSONArray("data") ?: return null
            val wanted = normalize(name)
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                if (normalize(item.optString("name")) != wanted) continue
                val picture = item.optString("picture_medium").ifBlank { item.optString("picture_big") }
                // Deezer devuelve una silueta genérica (ruta ".../artist//...") cuando no tiene foto
                if (picture.startsWith("http") && !picture.contains("/artist//")) return picture
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    /** Nombre a buscar: el artista principal (sin "feat.", "&", ","...). Null para "Desconocido" y similares. */
    private fun searchName(artist: String): String? {
        val main = artist.trim()
            .split(Regex("""\s+(feat\.?|ft\.?|featuring|con|x|vs\.?)\s+|\s*[,&/;]\s*""", RegexOption.IGNORE_CASE))
            .firstOrNull()?.trim().orEmpty()
        if (main.length < 2) return null
        val lower = main.lowercase()
        if (lower in setOf("desconocido", "unknown", "unknown artist", "<unknown>", "various artists", "varios")) return null
        return main
    }

    private fun normalize(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace(Regex("[^a-z0-9]"), "")

    private fun key(artist: String) = normalize(artist)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}

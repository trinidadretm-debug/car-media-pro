package com.carmedia.pro.core.parser

import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Station
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.util.UUID

object M3UParser {

    /**
     * ID determinista por (tvg-id + URL). El tvg-id solo se repite entre canales distintos
     * (espejos, variantes HD/SD), y usarlo como clave hacía que Room los sobrescribiera.
     * Al ser estable, reimportar la misma lista no duplica entradas.
     */
    private fun stableId(prefix: String, tvgId: String?, streamUrl: String): String =
        prefix + "_" + UUID.nameUUIDFromBytes("${tvgId.orEmpty()}|$streamUrl".toByteArray())

    fun parse(inputStream: InputStream, defaultCountry: String = "M3U Import"): List<Station> {
        val stations = mutableListOf<Station>()
        val reader = BufferedReader(InputStreamReader(inputStream))
        var line: String?

        var currentName = ""
        var currentLogo: String? = null
        var currentGroup = "General"
        var currentCountry = defaultCountry
        var currentTvgId = ""

        val regexLogo = """tvg-logo="([^"]+)"""".toRegex()
        val regexGroup = """group-title="([^"]+)"""".toRegex()
        val regexId = """tvg-id="([^"]+)"""".toRegex()
        val regexCountry = """tvg-country="([^"]+)"""".toRegex()

        while (reader.readLine().also { line = it } != null) {
            val trimmed = line?.trim() ?: continue
            if (trimmed.isEmpty()) continue

            if (trimmed.startsWith("#EXTINF:")) {
                // Parse attributes
                regexLogo.find(trimmed)?.let { currentLogo = it.groupValues[1] }
                regexGroup.find(trimmed)?.let { currentGroup = it.groupValues[1] }
                regexId.find(trimmed)?.let { currentTvgId = it.groupValues[1] }
                regexCountry.find(trimmed)?.let { currentCountry = it.groupValues[1] }

                // Extract station display name (after comma)
                val commaIndex = trimmed.lastIndexOf(',')
                if (commaIndex != -1 && commaIndex < trimmed.length - 1) {
                    currentName = trimmed.substring(commaIndex + 1).trim()
                } else {
                    currentName = if (currentTvgId.isNotEmpty()) currentTvgId else "Emisora M3U"
                }
            } else if (!trimmed.startsWith("#") && (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("rtmp://"))) {
                // Found media URL
                val stationId = stableId("st", currentTvgId, trimmed)
                stations.add(
                    Station(
                        id = stationId,
                        name = if (currentName.isNotEmpty()) currentName else "Emisora Online",
                        streamUrl = trimmed,
                        logoUrl = currentLogo,
                        country = currentCountry,
                        category = currentGroup,
                        bitrate = "128 kbps",
                        isFavorite = false,
                        groupTitle = currentGroup,
                        orderIndex = stations.size
                    )
                )

                // Reset for next station
                currentName = ""
                currentLogo = null
                currentGroup = "General"
                currentTvgId = ""
                currentCountry = defaultCountry
            }
        }
        reader.close()
        return stations
    }

    /** Prefijo de ID para listas IPTV importadas por el usuario (la lista integrada usa "tv"). */
    const val USER_IPTV_PREFIX = "tvu"

    fun parseIptv(inputStream: InputStream, idPrefix: String = "tv"): List<IptvChannel> {
        val channels = mutableListOf<IptvChannel>()
        val reader = BufferedReader(InputStreamReader(inputStream))
        var line: String?

        var currentName = ""
        var currentLogo: String? = null
        var currentGroup = "General"
        var currentTvgId: String? = null
        var currentTvgName: String? = null
        var currentReferrer: String? = null
        var currentUserAgent: String? = null
        var currentEpgId: String? = null
        var currentEpgUrl: String? = null

        val regexEpgId = """epg-id="([^"]+)"""".toRegex()
        val regexEpgUrl = """epg-url="([^"]+)"""".toRegex()
        val regexLogo = """tvg-logo="([^"]+)"""".toRegex()
        val regexGroup = """group-title="([^"]+)"""".toRegex()
        val regexId = """tvg-id="([^"]+)"""".toRegex()
        val regexName = """tvg-name="([^"]+)"""".toRegex()
        val regexReferrer = """http-referrer="([^"]+)"""".toRegex()
        val regexUserAgent = """http-user-agent="([^"]+)"""".toRegex()

        while (reader.readLine().also { line = it } != null) {
            val trimmed = line?.trim() ?: continue
            if (trimmed.isEmpty()) continue

            if (trimmed.startsWith("#EXTINF:")) {
                regexLogo.find(trimmed)?.let { currentLogo = it.groupValues[1] }
                regexGroup.find(trimmed)?.let { currentGroup = it.groupValues[1] }
                regexId.find(trimmed)?.let { currentTvgId = it.groupValues[1] }
                regexName.find(trimmed)?.let { currentTvgName = it.groupValues[1] }
                regexReferrer.find(trimmed)?.let { currentReferrer = it.groupValues[1] }
                regexUserAgent.find(trimmed)?.let { currentUserAgent = it.groupValues[1] }
                regexEpgId.find(trimmed)?.let { currentEpgId = it.groupValues[1] }
                regexEpgUrl.find(trimmed)?.let { currentEpgUrl = it.groupValues[1] }

                val commaIndex = trimmed.lastIndexOf(',')
                if (commaIndex != -1 && commaIndex < trimmed.length - 1) {
                    currentName = trimmed.substring(commaIndex + 1).trim()
                } else {
                    currentName = currentTvgName ?: currentTvgId ?: "Canal IPTV"
                }
            } else if (trimmed.startsWith("#EXTVLCOPT:http-referrer=")) {
                currentReferrer = trimmed.substring("#EXTVLCOPT:http-referrer=".length).trim()
            } else if (trimmed.startsWith("#EXTVLCOPT:http-user-agent=")) {
                currentUserAgent = trimmed.substring("#EXTVLCOPT:http-user-agent=".length).trim()
            } else if (!trimmed.startsWith("#") && (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("rtmp://") || trimmed.startsWith("rtsp://"))) {
                var actualStreamUrl = trimmed
                if (trimmed.contains("|")) {
                    val parts = trimmed.split("|", limit = 2)
                    actualStreamUrl = parts[0].trim()
                    val headerParams = parts[1].split("&")
                    for (param in headerParams) {
                        val kv = param.split("=", limit = 2)
                        if (kv.size == 2) {
                            val key = kv[0].trim().lowercase()
                            val value = kv[1].trim()
                            if ((key == "referer" || key == "http-referrer") && currentReferrer == null) {
                                currentReferrer = value
                            } else if ((key == "user-agent" || key == "http-user-agent") && currentUserAgent == null) {
                                currentUserAgent = value
                            }
                        }
                    }
                }

                val channelId = stableId(idPrefix, currentTvgId, actualStreamUrl)
                val cleanName = if (currentName.isNotEmpty()) currentName else "Canal ${channels.size + 1}"
                channels.add(
                    IptvChannel(
                        id = channelId,
                        name = cleanName,
                        streamUrl = actualStreamUrl,
                        logoUrl = currentLogo,
                        groupTitle = if (currentGroup.isNotEmpty()) currentGroup else "General",
                        tvgId = currentTvgId,
                        tvgName = currentTvgName,
                        isFavorite = false,
                        orderIndex = channels.size,
                        httpReferrer = currentReferrer,
                        httpUserAgent = currentUserAgent,
                        epgId = currentEpgId,
                        epgUrl = currentEpgUrl
                    )
                )

                // Reset for next channel
                currentName = ""
                currentLogo = null
                currentGroup = "General"
                currentTvgId = null
                currentTvgName = null
                currentReferrer = null
                currentUserAgent = null
                currentEpgId = null
                currentEpgUrl = null
            }
        }
        reader.close()
        return channels
    }
}

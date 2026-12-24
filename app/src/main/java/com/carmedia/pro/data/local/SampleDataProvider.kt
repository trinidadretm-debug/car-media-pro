package com.carmedia.pro.data.local

import androidx.room.withTransaction
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.data.model.VideoItem

object SampleDataProvider {

    // v11: canales sin video actualizados con fuentes directas (dic 2026)
    private const val IPTV_PLAYLIST_VERSION = 11
    // v2: URLs de radio revisadas (oct 2026)
    private const val RADIO_PLAYLIST_VERSION = 2

    val sampleStations = listOf(
        Station(
            id = "los40",
            name = "LOS 40 PRINCIPALES",
            streamUrl = "https://stream.los40.com/los40/mp3/icecast.audio",
            logoUrl = "https://static.mytuner.mobi/media/tvos_radios/9z34zrkvdffu.png",
            country = "España",
            category = "Pop",
            bitrate = "128 kbps",
            isFavorite = true,
            groupTitle = "España"
        ),
        Station(
            id = "mega979",
            name = "MEGA 97.9 FM",
            streamUrl = "https://prod-54-198-111-140.wostreaming.net/sbs-wskqfmaac-ibc1",
            logoUrl = "https://static.mytuner.mobi/media/tvos_radios/87f6x55d78w7.png",
            country = "USA",
            category = "Urbano",
            bitrate = "128 kbps",
            isFavorite = false,
            groupTitle = "USA"
        ),
        Station(
            id = "rockandpop",
            name = "ROCK & POP",
            streamUrl = "https://server1.stweb.tv:19360/rockandpop/rockandpop.stream/playlist.m3u8",
            logoUrl = "https://static.mytuner.mobi/media/tvos_radios/t3n95zgv7rfa.png",
            country = "Argentina",
            category = "Rock",
            bitrate = "128 kbps",
            isFavorite = false,
            groupTitle = "Argentina"
        ),
        Station(
            id = "laz933",
            name = "LA Z 93.3 FM",
            streamUrl = "https://stream-163.zeno.fm/u3k83n00s2zuv",
            logoUrl = "https://static.mytuner.mobi/media/tvos_radios/2e38c7f99913.png",
            country = "México",
            category = "Pop",
            bitrate = "128 kbps",
            isFavorite = false,
            groupTitle = "México"
        ),
        Station(
            id = "radiocaribe",
            name = "RADIO CARIBE",
            streamUrl = "https://stream.zeno.fm/07sq0p7p9rhvv",
            logoUrl = "https://static.mytuner.mobi/media/tvos_radios/2bb82f7c0067.png",
            country = "Colombia",
            category = "Tropical",
            bitrate = "128 kbps",
            isFavorite = false,
            groupTitle = "Colombia"
        )
    )

    val sampleSongs = emptyList<Song>()

    val sampleVideos = listOf(
        VideoItem(
            id = "v1",
            title = "Naturaleza 4K",
            durationText = "03:45",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=400&h=225&fit=crop"
        ),
        VideoItem(
            id = "v2",
            title = "Viaje por Islandia",
            durationText = "04:12",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ElephantsDream.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?w=400&h=225&fit=crop"
        ),
        VideoItem(
            id = "v3",
            title = "Concierto en Vivo",
            durationText = "05:36",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=400&h=225&fit=crop"
        ),
        VideoItem(
            id = "v4",
            title = "Ciudades del Mundo",
            durationText = "03:28",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1477959858617-67f30bc75b82?w=400&h=225&fit=crop"
        ),
        VideoItem(
            id = "v5",
            title = "Atardecer en la Playa",
            durationText = "02:57",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1518495973542-4542c06a5843?w=400&h=225&fit=crop"
        )
    )

    val recommendedVideos = listOf(
        VideoItem(
            id = "rec1",
            title = "Música Relajante para Trabajar",
            durationText = "01:20:00",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoyBlazes.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1518495973542-4542c06a5843?w=300&h=180&fit=crop",
            channelOrSub = "Soothing Relaxation",
            viewsText = "8.2 M vistas",
            isRecommended = true
        ),
        VideoItem(
            id = "rec2",
            title = "Los Mejores Éxitos del 2024",
            durationText = "45:10",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?w=300&h=180&fit=crop",
            channelOrSub = "Hit Music",
            viewsText = "3.1 M vistas",
            isRecommended = true
        ),
        VideoItem(
            id = "rec3",
            title = "Paisajes Increíbles 4K ULTRA HD",
            durationText = "32:15",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?w=300&h=180&fit=crop",
            channelOrSub = "Naturaleza Extrema",
            viewsText = "1.6 M vistas",
            isRecommended = true
        ),
        VideoItem(
            id = "rec4",
            title = "Top Música Pop 2024",
            durationText = "55:00",
            videoUri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
            thumbnailUrl = "https://images.unsplash.com/photo-1470225620780-dba8ba36b745?w=300&h=180&fit=crop",
            channelOrSub = "Pop Hits",
            viewsText = "2.7 M vistas",
            isRecommended = true
        )
    )

    val sampleIptvChannels = listOf(
        IptvChannel(
            id = "Telemicro.do@SD",
            name = "Telemicro HD",
            streamUrl = "https://live2.telemicro.com.do/live/55/playlist.m3u8",
            logoUrl = "https://i.imgur.com/WhgySAk.png",
            groupTitle = "República Dominicana",
            tvgId = "Telemicro.do@SD",
            tvgName = "Telemicro HD",
            epgCurrentProgram = "Telemicro HD • Transmisión en Vivo",
            epgNextProgram = "Programación Continua",
            isFavorite = true,
            orderIndex = 0,
            httpReferrer = "https://telemicro.com.do/players/5tv/index_pc.php",
            httpUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10.15; rv:152.0) Gecko/20100101 Firefox/152.0"
        ),
        IptvChannel(
            id = "ColorVision.do@SD",
            name = "Color Visión HD",
            streamUrl = "https://cdn4.wind.do/streams/colorvision/colorvision_1080.m3u8",
            logoUrl = "https://i.imgur.com/rkgWToA.jpg",
            groupTitle = "República Dominicana",
            tvgId = "ColorVision.do@SD",
            tvgName = "Color Visión HD",
            epgCurrentProgram = "Color Visión • Canal 9 en Directo",
            epgNextProgram = "El Show del Mediodía",
            isFavorite = true,
            orderIndex = 1
        ),
        IptvChannel(
            id = "Telecentro.do@SD",
            name = "Telecentro HD",
            streamUrl = "https://live2.telemicro.com.do/live/telecentrocast_1080p/playlist.m3u8",
            logoUrl = "https://i.imgur.com/F17zNXh.png",
            groupTitle = "República Dominicana",
            tvgId = "Telecentro.do@SD",
            tvgName = "Telecentro HD",
            epgCurrentProgram = "Telecentro Canal 13 en Vivo",
            epgNextProgram = "Noticias y Variedades",
            isFavorite = true,
            orderIndex = 2,
            httpReferrer = "https://telemicro.com.do/players/13tv/index_pc.php",
            httpUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10.15; rv:152.0) Gecko/20100101 Firefox/152.0"
        ),
        IptvChannel(
            id = "Digital15.do@SD",
            name = "Digital 15 HD",
            streamUrl = "https://live2.telemicro.com.do/live/digital15cast_1080p/playlist.m3u8",
            logoUrl = "https://i.imgur.com/v3mkmZa.png",
            groupTitle = "República Dominicana",
            tvgId = "Digital15.do@SD",
            tvgName = "Digital 15 HD",
            epgCurrentProgram = "Digital 15 en Directo",
            epgNextProgram = "Música y Entretenimiento",
            isFavorite = true,
            orderIndex = 3,
            httpReferrer = "https://telemicro.com.do/players/15tv/index_pc.php",
            httpUserAgent = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10.15; rv:152.0) Gecko/20100101 Firefox/152.0"
        ),
        IptvChannel(
            id = "Antena7.do",
            name = "Antena Latina (Antena 7 HD)",
            streamUrl = "https://hls.tvabierta.net/hls/007.m3u8",
            logoUrl = "https://i.imgur.com/zKWFgeQ.png",
            groupTitle = "República Dominicana",
            tvgId = "Antena7.do",
            tvgName = "Antena 7",
            epgCurrentProgram = "Antena 7 • Transmisión Nacional",
            epgNextProgram = "Noticias SIN",
            isFavorite = true,
            orderIndex = 4
        ),
        IptvChannel(
            id = "Telesistema11.do@SD",
            name = "Telesistema 11 HD",
            streamUrl = "https://hls.tvabierta.net/hls/011.m3u8",
            logoUrl = "https://i.imgur.com/ZzeZKCu.png",
            groupTitle = "República Dominicana",
            tvgId = "Telesistema11.do@SD",
            tvgName = "Telesistema 11",
            epgCurrentProgram = "Telesistema 11 en Vivo",
            epgNextProgram = "Telenoticias y Series",
            isFavorite = true,
            orderIndex = 5
        ),
        IptvChannel(
            id = "TeleAntillas.do@SD",
            name = "Teleantillas HD",
            streamUrl = "https://hls.tvabierta.net/hls/010.m3u8",
            logoUrl = "https://dominicanchannels.com/wp-content/uploads/teleantillas.jpg",
            groupTitle = "República Dominicana",
            tvgId = "TeleAntillas.do@SD",
            tvgName = "Teleantillas Canal 2",
            epgCurrentProgram = "Teleantillas Canal 2 en Directo",
            epgNextProgram = "Películas y Variedades",
            isFavorite = true,
            orderIndex = 6
        ),
        IptvChannel(
            id = "Canal4RD.do@SD",
            name = "Canal 4 RD HD",
            streamUrl = "https://cdn.protvradiostream.com/canal4rd-1/ngrp:canal4rd-1_all/chunklist_b4628000.m3u8",
            logoUrl = "https://i.imgur.com/3AqCAji.png",
            groupTitle = "República Dominicana",
            tvgId = "Canal4RD.do@SD",
            tvgName = "Canal 4 RD",
            epgCurrentProgram = "RTVD Canal 4 República Dominicana",
            epgNextProgram = "Cultura y Educación",
            isFavorite = true,
            orderIndex = 7
        ),
        IptvChannel(
            id = "cdn37_hd",
            name = "CDN 37 HD",
            streamUrl = "https://cdn4.wind.do/streams/cdn37/cdn37_1080.m3u8",
            logoUrl = "https://i.imgur.com/eQyjIgf.png",
            groupTitle = "República Dominicana",
            tvgId = "CDN.do@SD",
            tvgName = "CDN 37",
            epgCurrentProgram = "CDN 37 • Noticias y Deportes en Vivo",
            epgNextProgram = "Enfoque Final",
            isFavorite = true,
            orderIndex = 8
        ),
        IptvChannel(
            id = "CDNDeportes.do@SD",
            name = "CDN Deportes HD",
            streamUrl = "https://hls.tvabierta.net/hls/036.m3u8",
            logoUrl = "https://i.imgur.com/yU5LqTL.png",
            groupTitle = "República Dominicana",
            tvgId = "CDNDeportes.do@SD",
            tvgName = "CDN Deportes",
            epgCurrentProgram = "CDN Deportes • Transmisión Deportiva",
            epgNextProgram = "Resumen Deportivo LIDOM",
            isFavorite = true,
            orderIndex = 9
        ),
        IptvChannel(
            id = "Antena21.do",
            name = "Antena 21 HD",
            streamUrl = "https://cdn4.wind.do/streams/antena21/antena21_1080.m3u8",
            logoUrl = "https://i.imgur.com/QE0XWLh.png",
            groupTitle = "República Dominicana",
            tvgId = "Antena21.do",
            tvgName = "Antena 21",
            epgCurrentProgram = "Antena 21 • Entretenimiento y Series",
            epgNextProgram = "Variedades Nacionales",
            isFavorite = true,
            orderIndex = 10
        ),
        IptvChannel(
            id = "dw_espanol",
            name = "DW Español",
            streamUrl = "https://dwamdstream104.akamaized.net/hls/live/2015530/dwstream104/index.m3u8",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/7/75/Deutsche_Welle_symbol_2012.svg/320px-Deutsche_Welle_symbol_2012.svg.png",
            groupTitle = "Noticias",
            tvgId = "DW.de",
            tvgName = "DW Español",
            epgCurrentProgram = "DW Noticias - Actualidad Internacional",
            epgNextProgram = "Enfoque Europa: Análisis y Reportajes",
            isFavorite = true,
            orderIndex = 10
        ),
        IptvChannel(
            id = "france24_es",
            name = "France 24 Español",
            streamUrl = "https://live.france24.com/hls/live/2037220-b/F24_ES_HI_HLS/master_5000.m3u8",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/8/87/France_24_logo.svg/320px-France_24_logo.svg.png",
            groupTitle = "Noticias",
            tvgId = "France24.es",
            tvgName = "France 24",
            epgCurrentProgram = "El Noticiero Central - Información Global",
            epgNextProgram = "Semana en América Latina",
            isFavorite = true,
            orderIndex = 11
        ),
        IptvChannel(
            id = "telesur_tv",
            name = "TeleSUR HD",
            streamUrl = "https://mblesmain01.telesur.ultrabase.net/mbliveMain/hd/playlist.m3u8",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/f/f6/TeleSUR_logo.svg/320px-TeleSUR_logo.svg.png",
            groupTitle = "Noticias",
            tvgId = "TeleSUR.tv",
            tvgName = "TeleSUR",
            epgCurrentProgram = "Edición Central de Noticias",
            epgNextProgram = "Cruce de Palabras",
            isFavorite = true,
            orderIndex = 12
        ),
        IptvChannel(
            id = "canal26_noticias",
            name = "Canal 26 HD",
            streamUrl = "https://stream-gtlc.telecentro.net.ar/hls/canal26hls/main.m3u8",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/c/c5/Canal_26_logo_%282022%29.svg/500px-Canal_26_logo_%282022%29.svg.png",
            groupTitle = "Noticias",
            tvgId = "Canal26.ar",
            tvgName = "Canal 26",
            epgCurrentProgram = "Canal 26 • Noticias Internacionales",
            epgNextProgram = "26 Global",
            isFavorite = true,
            orderIndex = 13
        ),
        IptvChannel(
            id = "tve_internacional",
            name = "TVE Internacional HD",
            streamUrl = "https://rtvelivestream-rtveplayplus.rtve.es/rtvesec/int/tvei_eu_main_1080.m3u8",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/8/82/Canal_24_horas_logo_2008.svg/320px-Canal_24_horas_logo_2008.svg.png",
            groupTitle = "General",
            tvgId = "TVE.es",
            tvgName = "TVE Internacional",
            epgCurrentProgram = "Telediario Internacional RTVE",
            epgNextProgram = "Grandes Documentales",
            isFavorite = true,
            orderIndex = 14
        ),
        IptvChannel(
            id = "bloomberg_tv",
            name = "Bloomberg TV",
            streamUrl = "https://www.bloomberg.com/media-manifest/streams/us.m3u8",
            logoUrl = "https://upload.wikimedia.org/wikipedia/commons/thumb/5/53/Bloomberg_logo.svg/320px-Bloomberg_logo.svg.png",
            groupTitle = "Economía",
            tvgId = "Bloomberg.us",
            tvgName = "Bloomberg TV",
            epgCurrentProgram = "Bloomberg Markets: Global Economy Live",
            epgNextProgram = "Tech Innovation Summit",
            isFavorite = false,
            orderIndex = 15
        ),
        IptvChannel(
            id = "redbull_tv",
            name = "Red Bull TV",
            streamUrl = "https://rbmn-live.akamaized.net/hls/live/590964/BoRB-AT/master.m3u8",
            logoUrl = "https://upload.wikimedia.org/wikipedia/en/thumb/e/e0/Red_Bull_TV_logo.svg/320px-Red_Bull_TV_logo.svg.png",
            groupTitle = "Deportes",
            tvgId = "RedBull.tv",
            tvgName = "Red Bull TV",
            epgCurrentProgram = "Extremes: World of Red Bull Live",
            epgNextProgram = "Downhill World Cup Highlights",
            isFavorite = true,
            orderIndex = 16
        )
    )

    private fun radioPrefs(context: android.content.Context) =
        context.getSharedPreferences("carmedia_playback_state", android.content.Context.MODE_PRIVATE)

    /**
     * Actualiza las emisoras ya instaladas con las URLs revisadas de Radio-RD.m3u sin perder
     * favoritos ni las listas que importó el usuario: se empareja por nombre, se corrigen URL/logo,
     * se añaden las nuevas y solo se borran las emisoras cuya URL figura como caída (radio_dead_urls.txt).
     */
    private suspend fun updateStationsFromAsset(context: android.content.Context, database: CarMediaDatabase) {
        try {
            val assetStations = context.assets.open("Radio-RD.m3u").use {
                com.carmedia.pro.core.parser.M3UParser.parse(it, "República Dominicana")
            }
            if (assetStations.isEmpty()) return
            val deadUrls = try {
                context.assets.open("radio_dead_urls.txt").bufferedReader().readLines()
                    .map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            } catch (e: Exception) {
                emptySet()
            }

            val existing = database.stationDao().getAllStationsSync()
            val existingByName = existing.associateBy { it.name.trim().lowercase() }
            val merged = assetStations.map { fresh ->
                existingByName[fresh.name.trim().lowercase()]?.copy(
                    streamUrl = fresh.streamUrl,
                    logoUrl = fresh.logoUrl ?: existingByName[fresh.name.trim().lowercase()]?.logoUrl,
                    orderIndex = fresh.orderIndex
                ) ?: fresh
            }
            val mergedIds = merged.map { it.id }.toSet()
            val toDelete = existing.filter { it.id !in mergedIds && it.streamUrl.trim() in deadUrls }

            database.withTransaction {
                database.stationDao().insertStations(merged)
                toDelete.forEach { database.stationDao().deleteStation(it) }
            }
            radioPrefs(context).edit().putInt("radio_playlist_version", RADIO_PLAYLIST_VERSION).apply()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    suspend fun populateInitialDataIfEmpty(context: android.content.Context, database: CarMediaDatabase) {
        // 1. Cargar emisoras de radio solo si la base de datos está vacía
        if (database.stationDao().getStationCount() == 0) {
            try {
                val assetStream = context.assets.open("Radio-RD.m3u")
                val rdStations = com.carmedia.pro.core.parser.M3UParser.parse(assetStream, "República Dominicana")
                if (rdStations.isNotEmpty()) {
                    database.stationDao().insertStations(rdStations)
                } else {
                    database.stationDao().insertStations(sampleStations)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                database.stationDao().insertStations(sampleStations)
            }
            radioPrefs(context).edit().putInt("radio_playlist_version", RADIO_PLAYLIST_VERSION).apply()
        } else if (radioPrefs(context).getInt("radio_playlist_version", 1) < RADIO_PLAYLIST_VERSION) {
            updateStationsFromAsset(context, database)
        }

        // 2. Música: No cargar pistas demo
        try {
            val demoIds = listOf("song_1", "song_2", "song_3", "song_4", "song_5")
            database.songDao().deleteSongsByIds(demoIds)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 3. Cargar o actualizar canales IPTV asegurando URLs funcionales y respetando favoritos del usuario
        val channelCount = database.iptvDao().getChannelCount()
        val hasHeaders = try { database.iptvDao().getChannelsWithReferrerCount() > 0 } catch (e: Exception) { false }
        val playlistVersion = try {
            val prefs = context.getSharedPreferences("carmedia_playback_state", android.content.Context.MODE_PRIVATE)
            prefs.getInt("iptv_playlist_version", 1)
        } catch (e: Exception) { 1 }

        // v10: lista revalidada, canales nuevos, EPG real (epg-id/epg-url) y deduplicación por URL / país+nombre
        if (channelCount == 0 || !hasHeaders || playlistVersion < IPTV_PLAYLIST_VERSION) {
            try {
                val existingFavoriteIds = try {
                    database.iptvDao().getFavoriteChannelIds().toSet()
                } catch (e: Exception) {
                    emptySet()
                }
                val existingFavoriteKeys = try {
                    database.iptvDao().getFavoriteChannelKeys().toSet()
                } catch (e: Exception) {
                    emptySet()
                }

                val iptvStream = context.assets.open("iptv_Global.m3u")
                val globalChannels = com.carmedia.pro.core.parser.M3UParser.parseIptv(iptvStream)
                if (globalChannels.isNotEmpty()) {
                    // Evitar duplicados exactos: misma URL, o mismo nombre dentro del mismo país.
                    // Deduplicar solo por nombre ocultaba canales homónimos de otros países.
                    val uniqueChannels = globalChannels
                        .distinctBy { it.streamUrl.trim() }
                        .distinctBy { it.groupTitle.trim().lowercase() + "|" + it.name.trim().lowercase() }
                    val channelsToInsert = uniqueChannels.mapIndexed { idx, ch ->
                        val isFav = existingFavoriteIds.contains(ch.id) || existingFavoriteKeys.contains("${ch.groupTitle}|${ch.name}")
                        ch.copy(isFavorite = isFav, orderIndex = idx)
                    }

                    // Limpiar tabla previa e insertar en una sola transacción: la lista nunca queda vacía
                    // a medias y la UI recibe una única actualización en vez de una por bloque
                    database.withTransaction {
                        // Solo se reemplaza la lista integrada; los canales importados por el usuario ("tvu_") se conservan
                        database.iptvDao().clearBundledChannels()
                        channelsToInsert.chunked(250).forEach { chunk ->
                            database.iptvDao().insertChannels(chunk)
                        }
                    }
                } else if (channelCount == 0) {
                    database.iptvDao().clearChannels()
                    database.iptvDao().insertChannels(sampleIptvChannels)
                }

                try {
                    val prefs = context.getSharedPreferences("carmedia_playback_state", android.content.Context.MODE_PRIVATE)
                    prefs.edit().putInt("iptv_playlist_version", IPTV_PLAYLIST_VERSION).apply()
                } catch (e: Exception) { android.util.Log.w("CarMediaPro", "No se pudo guardar la versión de la lista IPTV", e) }
            } catch (e: Exception) {
                e.printStackTrace()
                if (channelCount == 0) {
                    database.iptvDao().insertChannels(sampleIptvChannels)
                }
            }
        }
    }
}

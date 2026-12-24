package com.carmedia.pro.core.playback

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.data.model.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import android.net.Uri

const val MEDIA_ID_STATION_PREFIX = "station:"
const val MEDIA_ID_SONG_PREFIX = "song:"
/** Tiempo sonando sin cortes para considerar recuperado un directo. */
private const val STABLE_PLAYBACK_MS = 5_000L
const val RADIO_USER_AGENT = "VLC/3.0.20 LibVLC/3.0.20"

enum class MediaSourceType {
    ALL, RADIO, MUSIC, VIDEO, TV
}

data class NowPlayingState(
    val title: String = "Primera 88.1 FM",
    val subtitle: String = "República Dominicana • Romántica / Pop",
    val artworkUri: String? = "https://cdn.onlineradiobox.com/img/l/3/32293.v12.png",
    val isLive: Boolean = true,
    val bitrate: String = "128 kbps",
    // Intención de reproducir (botón Pausa visible), aunque todavía esté cargando o reconectando
    val isPlaying: Boolean = false,
    // Está saliendo audio de verdad: mueve el gráfico y los indicadores
    val isSounding: Boolean = false,
    val currentPositionMs: Long = 0,
    val totalDurationMs: Long = 0,
    val sourceType: MediaSourceType = MediaSourceType.RADIO,
    val isFavorite: Boolean = true,
    // ID del elemento en su tabla (Station/Song/VideoItem/IptvChannel). Identifica la pista sin depender del título.
    val mediaId: String = ""
)

data class PlaybackProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L
)

class SmartHttpDataSource(
    private val baseDataSource: HttpDataSource,
    // Para playlists HLS/DASH (.m3u8/.mpd): tiempos de espera cortos. Si el servidor se atasca al refrescar la lista
    // en un directo, se corta y se reintenta al momento en vez de esperar 20 s y quedar fuera de la ventana en vivo.
    private val playlistDataSource: HttpDataSource,
    private val getDynamicHeaders: (Uri) -> Map<String, String>
) : HttpDataSource {

    private var active: HttpDataSource = baseDataSource

    private fun isPlaylist(uri: Uri): Boolean {
        val path = uri.path?.lowercase() ?: return false
        return path.endsWith(".m3u8") || path.endsWith(".m3u") || path.endsWith(".mpd")
    }

    override fun open(dataSpec: DataSpec): Long {
        active = if (isPlaylist(dataSpec.uri)) playlistDataSource else baseDataSource
        active.clearAllRequestProperties()
        val headers = getDynamicHeaders(dataSpec.uri)
        for ((key, value) in headers) {
            active.setRequestProperty(key, value)
        }
        if (!headers.containsKey("User-Agent")) {
            active.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
            )
        }
        return active.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        active.read(buffer, offset, length)

    override fun getUri(): Uri? = active.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        active.responseHeaders

    override fun getResponseCode(): Int =
        active.responseCode

    override fun close() = active.close()

    override fun addTransferListener(transferListener: TransferListener) {
        baseDataSource.addTransferListener(transferListener)
        playlistDataSource.addTransferListener(transferListener)
    }

    override fun setRequestProperty(name: String, value: String) {
        baseDataSource.setRequestProperty(name, value)
        playlistDataSource.setRequestProperty(name, value)
    }

    override fun clearRequestProperty(name: String) {
        baseDataSource.clearRequestProperty(name)
        playlistDataSource.clearRequestProperty(name)
    }

    override fun clearAllRequestProperties() {
        baseDataSource.clearAllRequestProperties()
        playlistDataSource.clearAllRequestProperties()
    }
}

class SmartHttpDataSourceFactory(
    private val baseFactory: DefaultHttpDataSource.Factory,
    private val playlistFactory: DefaultHttpDataSource.Factory,
    private val getDynamicHeaders: (Uri) -> Map<String, String>
) : HttpDataSource.Factory {

    override fun createDataSource(): HttpDataSource {
        return SmartHttpDataSource(baseFactory.createDataSource(), playlistFactory.createDataSource(), getDynamicHeaders)
    }

    override fun setDefaultRequestProperties(defaultRequestProperties: Map<String, String>): HttpDataSource.Factory {
        baseFactory.setDefaultRequestProperties(defaultRequestProperties)
        playlistFactory.setDefaultRequestProperties(defaultRequestProperties)
        return this
    }
}

class MediaSourceManager(private val context: Context) {

    // Sin setUserAgent: DefaultHttpDataSource lo aplica DESPUÉS de las cabeceras de la petición y pisaría el
    // User-Agent de cada canal. SmartHttpDataSource pone el de navegador cuando el canal no define otro.
    private val rawHttpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(null)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(20000)
        .setReadTimeoutMs(20000)
        .setKeepPostFor302Redirects(true)

    // Playlists: lectura máx. 2,5 s (una respuesta normal tarda ~0,3 s; un refresco atascado se reintenta con otra petición)
    private val playlistHttpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(null)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(4000)
        .setReadTimeoutMs(2500)
        .setKeepPostFor302Redirects(true)

    private val httpDataSourceFactory = SmartHttpDataSourceFactory(rawHttpDataSourceFactory, playlistHttpDataSourceFactory) { uri ->
        resolveDynamicHeaders(uri)
    }

    private val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)

    // Fotogramas clave no IDR: igual que en HLS (ver liveHlsFactory), para streams .ts directos
    private val extractorsFactory = DefaultExtractorsFactory()
        .setConstantBitrateSeekingEnabled(true)
        .setTsExtractorFlags(androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES)

    private val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)

    private val audioAttributes = AudioAttributes.Builder()
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setUsage(C.USAGE_MEDIA)
        .build()

    private val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
        // min alto: descarga continua. Con min=1500 se dejaba de bajar hasta quedar 1,5 s y en directos de ventana corta
        // (p. ej. Telemicro, 12 s) un segmento lento congelaba la imagen. Arranque rápido (0,5 s); tras un corte se
        // acumulan 2,5 s antes de seguir para no encadenar microcortes.
        .setBufferDurationsMs(
            /* minBufferMs = */ 15000,
            /* maxBufferMs = */ 30000,
            /* bufferForPlaybackMs = */ 500,
            /* bufferForPlaybackAfterRebufferMs = */ 2500
        )
        .build()

    // NextRenderersFactory (nextlib) añade decodificadores por software: video AV1/HEVC/VP9 en Android viejos
    // (p. ej. BlueStacks) y audio AC3/E-AC3/DTS en radios de coche.
    // El sink de audio pasa una copia del PCM a AudioSpectrumAnalyzer para el visualizador real.
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private val renderersFactory = object : io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean
        ): androidx.media3.exoplayer.audio.AudioSink =
            androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                // Búfer como en Media3 1.3.1 (4 x el mínimo de AudioTrack). Desde 1.4 es un valor fijo de 500 ms que no
                // encaja con el tamaño de bloque de algunas salidas de audio (BlueStacks, ciertas radios) y suena con ruido.
                .setAudioTrackBufferSizeProvider(
                    androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider.Builder()
                        .setPcmBufferMultiplicationFactor(4)
                        .build()
                )
                .setAudioProcessors(arrayOf(androidx.media3.exoplayer.audio.TeeAudioProcessor(AudioSpectrumAnalyzer)))
                .build()
    }.apply {
        // ON: primero el decodificador del sistema (hardware del coche); el de software solo si aquel no puede
        setExtensionRendererMode(androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        setEnableDecoderFallback(true)
        // Orden de decodificadores: 1) OMX.ffmpeg.* si el equipo lo trae (multihilo; en BlueStacks es el único que
        // decodifica 1080p en tiempo real: con él el canal 121 va fluido), 2) los del fabricante (hardware del coche),
        // 3) los genéricos de Google (OMX.google.* / c2.android.*: software de un solo hilo, la imagen se congelaba).
        // Si el elegido falla al iniciar, el "fallback" pasa al siguiente.
        setMediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
            androidx.media3.exoplayer.mediacodec.MediaCodecSelector.DEFAULT
                .getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
                .sortedBy { info ->
                    val n = info.name.lowercase()
                    when {
                        n.startsWith("omx.ffmpeg.") -> -1
                        n.startsWith("omx.google.") || n.startsWith("c2.android.") -> 1
                        else -> 0
                    }
                }
        }
    }

    // Permite acercar el punto de reproducción al directo en canales de ventana corta (ver adjustShortLiveWindow)
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    // Velocidad fija 1,0x: por defecto ExoPlayer acelera/frena los directos (0,97x-1,03x) para seguir el punto
    // objetivo, y al estirar el audio se oye "deslizarse". El sonido debe ser natural: la posición se corrige con saltos.
    private val liveSpeedControl = androidx.media3.exoplayer.DefaultLivePlaybackSpeedControl.Builder()
        .setFallbackMinPlaybackSpeed(1.0f)
        .setFallbackMaxPlaybackSpeed(1.0f)
        .build()

    val player: ExoPlayer = ExoPlayer.Builder(context, renderersFactory)
        .setLivePlaybackSpeedControl(liveSpeedControl)
        .setMediaSourceFactory(mediaSourceFactory)
        .setLoadControl(loadControl)
        .setAudioAttributes(audioAttributes, true)
        // Con la pantalla apagada el sistema podía dormir la CPU o el Wi-Fi y cortar la emisora
        .setWakeMode(C.WAKE_MODE_NETWORK)
        // Pausa al desconectar Bluetooth o auriculares, en vez de seguir por el altavoz
        .setHandleAudioBecomingNoisy(true)
        .build().apply {
            volume = 1.0f // Always output at 100% full line level into car radio amplifier
            // Tope 720p: en streams adaptativos (HLS/DASH) evita bajar variantes 1080p/4K y reduce cortes en redes lentas.
            // Si un canal solo ofrece una calidad mayor se reproduce igual (exceedVideoConstraintsIfNecessary por defecto).
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setMaxVideoSize(1280, 720)
                .setMaxVideoBitrate(3_000_000)
                .build()
            AudioSpectrumAnalyzer.playerPositionProvider = { currentPosition }
            // La primera reproducción tras abrir la app recorría la lista de códecs del sistema antes de sonar.
            // Se hace aquí en segundo plano para que la primera emisora arranque antes.
            Thread({
                try {
                    for (mime in listOf(
                        androidx.media3.common.MimeTypes.AUDIO_AAC,
                        androidx.media3.common.MimeTypes.AUDIO_MPEG,
                        androidx.media3.common.MimeTypes.VIDEO_H264
                    )) {
                        androidx.media3.exoplayer.mediacodec.MediaCodecUtil.getDecoderInfos(mime, false, false)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }, "CodecWarmup").apply { priority = Thread.MIN_PRIORITY }.start()
            // Solo en compilaciones debug: registro detallado de carga/búfer/decodificador en logcat (etiqueta EventLogger)
            if (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                addAnalyticsListener(androidx.media3.exoplayer.util.EventLogger())
            }
        }

    val equalizerManager: AudioEqualizerManager = AudioEqualizerManager(context)

    private val _nowPlaying = MutableStateFlow(NowPlayingState())
    val nowPlaying: StateFlow<NowPlayingState> = _nowPlaying.asStateFlow()

    private var currentStation: Station? = null
    private var currentSong: Song? = null
    private var currentVideo: VideoItem? = null
    // Se lee desde el hilo de carga de ExoPlayer (resolveDynamicHeaders)
    @Volatile
    private var currentIptvChannel: IptvChannel? = null

    private fun resolveDynamicHeaders(uri: Uri): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        val uriString = uri.toString().lowercase()
        val host = uri.host?.lowercase() ?: ""

        // 1. Cabeceras específicas del canal IPTV activo (parseadas de la lista M3U)
        val channel = currentIptvChannel
        if (channel != null) {
            channel.httpReferrer?.takeIf { it.isNotBlank() }?.let {
                headers["Referer"] = it
            }
            channel.httpUserAgent?.takeIf { it.isNotBlank() }?.let {
                headers["User-Agent"] = it
            }
        }

        // 2. Reglas inteligentes y auditoría de dominios conocidos que requieren Referer
        if (!headers.containsKey("Referer")) {
            when {
                host.contains("telemicro.com.do") || uriString.contains("telemicro.com.do") -> {
                    headers["Referer"] = "https://telemicro.com.do/players/5tv/index_pc.php"
                    if (!headers.containsKey("User-Agent")) {
                        headers["User-Agent"] = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10.15; rv:152.0) Gecko/20100101 Firefox/152.0"
                    }
                }
                host.contains("castr.com") || host.contains("castr.net") || uriString.contains("castr.com") -> {
                    headers["Referer"] = "https://player.castr.com/"
                }
                host.contains("streamprolive.com") || uriString.contains("acentotv") -> {
                    headers["Referer"] = "https://acentotv01.streamprolive.com/i/cp/hls/player.html"
                }
                host.contains("nuevodiario") -> {
                    headers["Referer"] = "https://nuevodiario01.streamprolive.com/i/cp/hls/player.html"
                }
                host.contains("teleuniontvrd.com") || host.contains("server2grupocam.com") -> {
                    headers["Referer"] = "https://teleuniontvrd.com/portal/"
                }
                host.contains("rotana.hibridcdn.net") || host.contains("rotana.net") -> {
                    headers["Referer"] = "https://rotana.net/"
                }
                host.contains("televizor24tochka.ru") || host.contains("televizor-24-tochka.ru") || host.contains("televizor24.cc") -> {
                    headers["Referer"] = "https://televizor24tochka.ru/"
                    if (!headers.containsKey("User-Agent")) {
                        headers["User-Agent"] = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/144.0.0.0 Safari/537.36"
                    }
                }
                host.contains("tvp.pl") || uriString.contains("tvpi.travny.workers.dev") -> {
                    headers["Referer"] = "https://vod.tvp.pl/"
                }
                host.contains("desdeparaguay.net") || host.contains("desde-paraguay.com") -> {
                    headers["Referer"] = "https://www.desde-paraguay.com/"
                }
                host.contains("staratv.id") -> {
                    headers["Referer"] = "https://$host/"
                }
                host.contains("streamingconnect.com") -> {
                    headers["Referer"] = "https://player.streamingconnect.com/"
                }
                host.contains("voxtvhd.com.br") -> {
                    headers["Referer"] = "https://voxtvhd.com.br/"
                }
                host.contains("kcnawatch.org") || host.contains("streamer.nknews.org") -> {
                    headers["Referer"] = "https://kcnawatch.org/"
                }
                host.contains("clarosports.com") -> {
                    headers["Referer"] = "https://www.clarosports.com/"
                }
                host.contains("alwasat.ly") || host.contains("alwasattv") -> {
                    headers["Referer"] = "https://alwasat.ly/"
                }
            }
        }

        // Radio: los servidores Shoutcast/Icecast responden con una página HTML a los User-Agent de navegador.
        // Un User-Agent de reproductor obtiene el audio directamente.
        if (channel == null && !headers.containsKey("User-Agent")) {
            headers["User-Agent"] = RADIO_USER_AGENT
        }

        // wind.do (Color Visión, CDN 37, Antena 21) entrega una placa de "Región no compatible" a los User-Agent
        // de navegador; con un User-Agent de reproductor sirve el video real.
        if (!headers.containsKey("User-Agent") && (host == "wind.do" || host.endsWith(".wind.do"))) {
            headers["User-Agent"] = RADIO_USER_AGENT
        }

        return headers
    }

    private val _lastSelectedVideo = MutableStateFlow<VideoItem?>(null)
    val lastSelectedVideo: StateFlow<VideoItem?> = _lastSelectedVideo.asStateFlow()

    fun setLastSelectedVideo(video: VideoItem) {
        _lastSelectedVideo.value = video
    }

    var onMediaEndedListener: (() -> Unit)? = null

    /** Aviso para el usuario cuando algo no se puede reproducir. */
    var onPlaybackProblem: ((String) -> Unit)? = null

    /** Play sin nada cargado (primer arranque, o tras salir de la TV): la app vuelve a cargar lo que muestra la tarjeta. */
    var onReplayRequested: (() -> Unit)? = null

    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main + kotlinx.coroutines.SupervisorJob())
    private var progressJob: kotlinx.coroutines.Job? = null

    // La posición va en su propio flujo: así solo se recompone la barra de progreso y no toda la pantalla
    private val _progress = MutableStateFlow(PlaybackProgress())
    val progress: StateFlow<PlaybackProgress> = _progress.asStateFlow()

    /** URI del elemento cargado en el reproductor (para guardar/restaurar la sesión sin buscar en listas). */
    val currentMediaUri: String?
        get() = player.currentMediaItem?.localConfiguration?.uri?.toString()

    private fun publishProgress() {
        _progress.value = PlaybackProgress(
            positionMs = player.currentPosition.coerceAtLeast(0L),
            durationMs = player.duration.coerceAtLeast(0L)
        )
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (player.isPlaying) {
                publishProgress()
                kotlinx.coroutines.delay(500L)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        publishProgress()
        _nowPlaying.value = _nowPlaying.value.copy(
            currentPositionMs = _progress.value.positionMs,
            totalDurationMs = _progress.value.durationMs
        )
    }

    /** Resolución del video o bitrate del audio que suena, según el formato real que entrega el reproductor. */
    private fun realQualityLabel(): String? {
        player.videoFormat?.let { f -> if (f.height > 0) return "${f.height}p" }
        player.audioFormat?.let { f ->
            if (f.bitrate > 0) return "${f.bitrate / 1000} kbps"
            if (f.sampleRate > 0) return "${f.sampleRate / 1000} kHz"
        }
        return null
    }

    // MediaItem para el que ya se ajustó la posición en directo
    private var shortWindowAdjustedFor: String? = null

    /**
     * En directos con ventana muy corta (p. ej. Telemicro: 6 segmentos de 2 s = 12 s), ExoPlayer arranca a ~3 segmentos
     * del final, es decir a unos 2 s del inicio de la ventana: cualquier atasco del servidor lo deja fuera
     * (BEHIND_LIVE_WINDOW) y la imagen se congela. Aquí se apunta al 45 % de la ventana desde el directo, dejando
     * margen por detrás. Ventanas normales (> 20 s) no se tocan.
     */
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private fun adjustShortLiveWindow() {
        // Solo TV: en una emisora que se corta pronto, el salto provocaba una segunda conexión
        if (!player.isCurrentMediaItemLive || _nowPlaying.value.sourceType != MediaSourceType.TV) {
            liveSpeedControl.setTargetLiveOffsetOverrideUs(C.TIME_UNSET)
            return
        }
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return
        val window = timeline.getWindow(player.currentMediaItemIndex, androidx.media3.common.Timeline.Window())
        val durationMs = window.durationMs
        if (durationMs == C.TIME_UNSET || durationMs <= 0L) return
        if (durationMs > 20_000L) {
            liveSpeedControl.setTargetLiveOffsetOverrideUs(C.TIME_UNSET)
            return
        }
        val targetOffsetMs = (durationMs * 45 / 100).coerceAtLeast(3_000L)
        liveSpeedControl.setTargetLiveOffsetOverrideUs(targetOffsetMs * 1000)
        val itemId = player.currentMediaItem?.let { it.mediaId + "|" + it.localConfiguration?.uri } ?: return
        if (shortWindowAdjustedFor != itemId) {
            shortWindowAdjustedFor = itemId
            // Salto inicial al punto objetivo (posición relativa a la ventana)
            player.seekTo((durationMs - targetOffsetMs).coerceAtLeast(0L))
        }
    }

    // Reintentos automáticos de directos tras un error o un corte del servidor
    private val retryHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var liveRetryCount = 0
    private val MAX_LIVE_RETRIES = 5
    private var retryPending = false
    // Momento en que el directo empezó a sonar. Solo si aguantó unos segundos se reinicia la cuenta de reintentos:
    // así un servidor que acepta y cierra al instante no se reintenta para siempre.
    private var liveReadyAtMs = 0L

    private fun cancelRetry() {
        retryHandler.removeCallbacksAndMessages(null)
        retryPending = false
    }

    /** Contenido nuevo: no hereda los reintentos gastados ni el ajuste de ventana del anterior. */
    private fun resetLiveState() {
        cancelRetry()
        liveRetryCount = 0
        liveReadyAtMs = 0L
        shortWindowAdjustedFor = null
    }

    /** Vuelve a conectar el directo en curso. False si ya se agotaron los intentos. */
    private fun scheduleLiveRetry(immediate: Boolean = false): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (liveReadyAtMs != 0L && now - liveReadyAtMs > STABLE_PLAYBACK_MS) liveRetryCount = 0
        liveReadyAtMs = 0L
        if (liveRetryCount >= if (immediate) MAX_LIVE_RETRIES * 2 else MAX_LIVE_RETRIES) return false
        liveRetryCount++
        cancelRetry()
        retryPending = true
        // Quedarse atrás de la ventana se corrige al instante; los fallos de red esperan 1 s, 2 s, 3 s...
        retryHandler.postDelayed({
            retryPending = false
            if (player.currentMediaItem != null && player.playWhenReady) {
                shortWindowAdjustedFor = null // al recargar se vuelve a colocar con margen
                player.resumePlayback(isLive = true)
            }
        }, if (immediate) 0L else 1000L * liveRetryCount)
        return true
    }

    /** El botón refleja la intención del usuario: mientras carga o reconecta sigue ofreciendo "Pausa". */
    private fun refreshIsPlaying() {
        val playing = player.isActivelyPlaying() || (retryPending && player.playWhenReady)
        val sounding = player.isPlaying
        val now = _nowPlaying.value
        if (now.isPlaying != playing || now.isSounding != sounding) {
            _nowPlaying.value = now.copy(isPlaying = playing, isSounding = sounding)
        }
    }

    private fun notifyPlaybackFailed() {
        val now = _nowPlaying.value
        onPlaybackProblem?.invoke(
            if (now.isLive) "${now.title} no responde. Pulsa Play para reintentar o elige otra."
            else "No se pudo reproducir \"${now.title}\": el archivo no está disponible o su formato no es compatible."
        )
    }

    init {
        // Portada de video recién generada/capturada: si es la del video en curso, se muestra en "Reproduciendo ahora"
        VideoThumbnailProvider.onCoverSaved = { uri, file ->
            if (currentVideo?.videoUri == uri && _nowPlaying.value.sourceType == MediaSourceType.VIDEO) {
                _nowPlaying.value = _nowPlaying.value.copy(artworkUri = file.absolutePath)
            }
        }
        player.addListener(object : Player.Listener {
            // Directo en pausa: la ventana sigue avanzando y la posición queda por detrás de su inicio (negativa).
            // Al reanudar desde ahí el reproductor se quedaba cargando para siempre. Saltar al directo dentro de lo ya
            // descargado tampoco bastaba (con fotogramas clave no IDR el decodificador no volvía a arrancar), así que
            // se recarga desde cero en el punto en vivo, igual que al elegir el canal.
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) cancelRetry()
                refreshIsPlaying()
                if (playWhenReady && player.isCurrentMediaItemLive && player.currentPosition < 0L) {
                    shortWindowAdjustedFor = null
                    player.stop()
                    player.seekToDefaultPosition()
                    player.prepare()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                refreshIsPlaying()
                if (isPlaying) {
                    startProgressUpdates()
                } else {
                    stopProgressUpdates()
                }
            }

            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                adjustShortLiveWindow()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    player.volume = 1.0f
                    publishProgress()
                    if (_nowPlaying.value.totalDurationMs != _progress.value.durationMs) {
                        _nowPlaying.value = _nowPlaying.value.copy(totalDurationMs = _progress.value.durationMs)
                    }
                    saveRealVideoDuration()
                    // Solo crea el ecualizador si cambió la sesión de audio (no en cada re-buffer de la radio)
                    equalizerManager.attachToAudioSession(player.audioSessionId)
                    if (liveReadyAtMs == 0L) liveReadyAtMs = android.os.SystemClock.elapsedRealtime()
                    // Calidad real (antes eran textos fijos como "1080p FHD" o "320 kbps")
                    realQualityLabel()?.let { label ->
                        if (_nowPlaying.value.bitrate != label) _nowPlaying.value = _nowPlaying.value.copy(bitrate = label)
                    }
                } else if (playbackState == Player.STATE_ENDED) {
                    if (_nowPlaying.value.isLive) {
                        // Un directo no termina: el servidor cerró la conexión. Se reconecta al mismo canal
                        // (antes se saltaba a la siguiente emisora de la lista).
                        if (player.playWhenReady && !scheduleLiveRetry()) notifyPlaybackFailed()
                    } else {
                        onMediaEndedListener?.invoke()
                    }
                }
                refreshIsPlaying()
            }

            override fun onPlayerError(error: PlaybackException) {
                android.util.Log.e("CarMediaPro", "ExoPlayer playback error: ${error.errorCodeName} - ${error.message}", error)
                // Antes el reproductor quedaba parado en el último fotograma. En directo (TV/radio) se recupera solo.
                val behindWindow = error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW
                val ioError = error.errorCode in 2000..2999 // ERROR_CODE_IO_*: red, timeouts, HTTP
                val recoverable = _nowPlaying.value.isLive && (behindWindow || ioError)
                // En pausa no se reintenta ni se avisa: Play vuelve a preparar el contenido
                if (player.playWhenReady && !(recoverable && scheduleLiveRetry(immediate = behindWindow))) {
                    notifyPlaybackFailed()
                }
                refreshIsPlaying()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                resetLiveState()
                mediaItem?.let { syncNowPlayingFromExternalItem(it) }
            }
        })
    }

    /**
     * Elementos iniciados desde fuera de la UI (Android Auto, controladores de MediaSession)
     * llevan un mediaId "station:" / "song:"; se refleja su metadata en la tarjeta "Reproduciendo ahora".
     */
    private fun syncNowPlayingFromExternalItem(mediaItem: MediaItem) {
        val id = mediaItem.mediaId
        val type = when {
            id.startsWith(MEDIA_ID_STATION_PREFIX) -> MediaSourceType.RADIO
            id.startsWith(MEDIA_ID_SONG_PREFIX) -> MediaSourceType.MUSIC
            else -> return
        }
        currentIptvChannel = null
        val meta = mediaItem.mediaMetadata
        _nowPlaying.value = NowPlayingState(
            title = meta.title?.toString() ?: "",
            subtitle = meta.artist?.toString() ?: "",
            artworkUri = meta.artworkUri?.toString(),
            isLive = type == MediaSourceType.RADIO,
            bitrate = if (type == MediaSourceType.RADIO) "128 kbps" else "320 kbps",
            isPlaying = player.isPlaying,
            sourceType = type,
            isFavorite = false,
            mediaId = id.substringAfter(':')
        )
    }

    fun setNowPlayingState(state: NowPlayingState) {
        _nowPlaying.value = state
        _progress.value = PlaybackProgress(state.currentPositionMs, state.totalDurationMs)
    }

    /** Fija el canal IPTV activo sin reproducir (al restaurar la sesión), para que sus cabeceras se apliquen. */
    fun setCurrentIptvChannel(channel: IptvChannel?) {
        currentIptvChannel = channel
    }

    fun playStation(station: Station) {
        resetLiveState()
        currentStation = station
        currentIptvChannel = null
        val mediaItem = MediaItem.Builder()
            .setUri(station.streamUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist(station.category)
                    .setArtworkUri(station.logoUrl?.let { android.net.Uri.parse(it) })
                    .build()
            )
            .build()

        _nowPlaying.value = NowPlayingState(
            title = station.name,
            subtitle = "${station.country} • ${station.category}",
            artworkUri = station.logoUrl,
            isLive = true,
            bitrate = station.bitrate,
            isPlaying = true,
            sourceType = MediaSourceType.RADIO,
            isFavorite = station.isFavorite,
            mediaId = station.id
        )

        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
    }

    fun playSong(song: Song) {
        resetLiveState()
        currentSong = song
        currentIptvChannel = null
        val artUri = song.albumArtUri
        if (artUri.isNullOrEmpty()) {
            // La extracción de la carátula lee el archivo (USB lento): se hace fuera del hilo principal
            scope.launch {
                val extracted = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    extractEmbeddedArt(song.audioUri)
                }
                if (extracted != null && _nowPlaying.value.mediaId == song.id) {
                    _nowPlaying.value = _nowPlaying.value.copy(artworkUri = extracted)
                }
            }
        }

        val mediaItem = MediaItem.Builder()
            .setUri(song.audioUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(artUri?.let { android.net.Uri.parse(it) })
                    .build()
            )
            .build()

        _nowPlaying.value = NowPlayingState(
            title = song.title,
            subtitle = "${song.artist} • ${song.year}",
            artworkUri = artUri,
            isLive = false,
            bitrate = "320 kbps",
            isPlaying = true,
            currentPositionMs = 0,
            totalDurationMs = song.durationSeconds * 1000L,
            sourceType = MediaSourceType.MUSIC,
            isFavorite = song.isFavorite,
            mediaId = song.id
        )

        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
    }

    private fun extractEmbeddedArt(audioUri: String): String? {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            val uri = android.net.Uri.parse(audioUri)
            if (uri.scheme == "content") {
                retriever.setDataSource(context, uri)
            } else {
                retriever.setDataSource(if (uri.scheme == "file") uri.path ?: audioUri else audioUri)
            }
            val picture = retriever.embeddedPicture ?: return null
            val artDir = java.io.File(context.filesDir, "album_art").apply { if (!exists()) mkdirs() }
            val artFile = java.io.File(artDir, "art_${audioUri.hashCode().toUInt()}.jpg")
            if (!artFile.exists() || artFile.length() == 0L) {
                artFile.writeBytes(picture)
            }
            artFile.absolutePath
        } catch (e: Exception) {
            null
        } finally {
            try { retriever.release() } catch (e: Exception) { /* liberar recursos: un fallo aquí no afecta */ }
        }
    }

    /**
     * Guarda en la biblioteca la duración real del video en curso. Al importar, si Android no podía leer el archivo,
     * quedaba "03:00" por defecto; el reproductor sí conoce la duración exacta en cuanto el video está listo.
     */
    private fun saveRealVideoDuration() {
        val video = currentVideo ?: return
        if (_nowPlaying.value.sourceType != MediaSourceType.VIDEO || player.isCurrentMediaItemLive) return
        val durationMs = player.duration
        if (durationMs == C.TIME_UNSET || durationMs <= 0) return
        val totalSec = durationMs / 1000
        val text = if (totalSec >= 3600) {
            "%d:%02d:%02d".format(totalSec / 3600, (totalSec / 60) % 60, totalSec % 60)
        } else {
            "%02d:%02d".format(totalSec / 60, totalSec % 60)
        }
        if (text == video.durationText) return
        currentVideo = video.copy(durationText = text)
        val app = context.applicationContext as? com.carmedia.pro.CarMediaApp ?: return
        app.applicationScope.launch {
            try {
                app.database.videoDao().updateVideoDuration(video.videoUri, text)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun playVideo(video: VideoItem) {
        resetLiveState()
        currentVideo = video
        currentIptvChannel = null
        _lastSelectedVideo.value = video
        // Portada: la generada sin fotogramas negros si existe; si no, la guardada al importar
        val coverUri = VideoThumbnailProvider.cachedThumbnail(context, video)?.let { android.net.Uri.fromFile(it).toString() }
            ?: video.thumbnailUrl
        val mediaItem = MediaItem.Builder()
            .setUri(video.videoUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(video.title)
                    .setArtist(video.channelOrSub)
                    .setArtworkUri(coverUri?.let { android.net.Uri.parse(it) })
                    .build()
            )
            .build()

        _nowPlaying.value = NowPlayingState(
            title = video.title,
            subtitle = video.channelOrSub,
            artworkUri = coverUri,
            isLive = false,
            bitrate = "1080p FHD",
            isPlaying = true,
            currentPositionMs = 0,
            totalDurationMs = 0L,
            sourceType = MediaSourceType.VIDEO,
            isFavorite = false,
            mediaId = video.id
        )

        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
    }

    fun playIptvChannel(channel: IptvChannel) {
        resetLiveState()
        currentIptvChannel = channel
        com.carmedia.pro.core.epg.EpgManager.request(context, channel)
        val epgNow = com.carmedia.pro.core.epg.EpgManager.nowNext(channel)?.now?.title
        val mediaItem = MediaItem.Builder()
            .setUri(channel.streamUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(channel.name)
                    .setArtist(epgNow ?: "${channel.groupTitle} • TV en Vivo")
                    .setArtworkUri(channel.logoUrl?.let { android.net.Uri.parse(it) })
                    .build()
            )
            .build()

        _nowPlaying.value = NowPlayingState(
            title = channel.name,
            subtitle = epgNow ?: "${channel.groupTitle} • TV en Vivo",
            artworkUri = channel.logoUrl,
            isLive = true,
            bitrate = "HD 720p",
            isPlaying = true,
            sourceType = MediaSourceType.TV,
            isFavorite = channel.isFavorite,
            mediaId = channel.id
        )

        setLiveMediaItem(mediaItem)
        player.prepare()
        player.play()
    }

    /**
     * HLS de TV que acepta fotogramas clave que no son IDR. Algunos canales (p. ej. Nickelodeon HD, 190.93.224.42)
     * codifican sin ningún fotograma IDR: usan fotogramas I normales con SEI de "punto de recuperación". Por defecto
     * Media3 solo marca como clave los IDR, el decodificador esperaba uno que nunca llegaba y el canal se quedaba
     * cargando para siempre (solo audio listo, imagen negra, sin error). Con FLAG_ALLOW_NON_IDR_KEYFRAMES arranca.
     */
    @get:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    private val liveHlsFactory by lazy {
        androidx.media3.exoplayer.hls.HlsMediaSource.Factory(dataSourceFactory)
            // Sin preparación rápida: con ella las pistas salen solo del atributo CODECS de la lista principal, y este
            // canal declara solo el video (CODECS="avc1.640028") aunque los segmentos traen audio MP2: se veía sin
            // sonido. Así se lee el primer segmento y aparecen las pistas reales.
            .setAllowChunklessPreparation(false)
            .setExtractorFactory(
                androidx.media3.exoplayer.hls.DefaultHlsExtractorFactory(
                    androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES,
                    /* exposeCea608WhenMissingDeclarations = */ true
                )
            )
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun setLiveMediaItem(mediaItem: MediaItem) {
        val config = mediaItem.localConfiguration
        val type = if (config != null) androidx.media3.common.util.Util.inferContentTypeForUriAndMimeType(config.uri, config.mimeType)
            else C.CONTENT_TYPE_OTHER
        if (type == C.CONTENT_TYPE_HLS) {
            player.setMediaSource(liveHlsFactory.createMediaSource(mediaItem))
        } else {
            player.setMediaItem(mediaItem)
        }
    }

    fun togglePlayPause() {
        if (_nowPlaying.value.isPlaying && player.currentMediaItem != null) player.pause() else play()
    }

    fun seekTo(positionMs: Long) {
        player.seekTo(positionMs)
    }

    fun seekForward(ms: Long = 10000) {
        player.seekTo(player.currentPosition + ms)
    }

    fun seekBackward(ms: Long = 10000) {
        player.seekTo((player.currentPosition - ms).coerceAtLeast(0))
    }

    fun pause() {
        player.pause()
    }

    fun play() {
        if (player.currentMediaItem == null) {
            onReplayRequested?.invoke()
            return
        }
        cancelRetry()
        liveRetryCount = 0
        player.resumePlayback(_nowPlaying.value.isLive)
    }

    fun toggleFavorite() {
        val current = _nowPlaying.value
        _nowPlaying.value = current.copy(isFavorite = !current.isFavorite)
    }

    fun setFavorite(isFavorite: Boolean) {
        _nowPlaying.value = _nowPlaying.value.copy(isFavorite = isFavorite)
    }

    fun stop() {
        resetLiveState()
        player.stop()
        player.clearMediaItems()
        currentIptvChannel = null
        currentVideo = null
        _nowPlaying.value = _nowPlaying.value.copy(isPlaying = false, isSounding = false)
    }

    fun release() {
        equalizerManager.release()
        player.release()
    }
}

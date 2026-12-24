package com.carmedia.pro.presentation

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.carmedia.pro.CarMediaApp
import com.carmedia.pro.core.parser.M3UParser
import com.carmedia.pro.core.playback.MediaSourceManager
import com.carmedia.pro.core.playback.MediaSourceType
import com.carmedia.pro.core.playback.NowPlayingState
import com.carmedia.pro.core.vehicle.VehicleControlManager
import com.carmedia.pro.data.model.CanBusEvent
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.data.model.VideoItem
import com.carmedia.pro.data.repository.MediaRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.net.URL
import android.content.Context
import android.media.AudioManager
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlin.math.roundToInt

data class ClimateState(
    val leftTemp: Float = 22.0f,
    val rightTemp: Float = 22.0f,
    val fanSpeed: Int = 3,
    val isAcOn: Boolean = true,
    val isRecirculationOn: Boolean = false,
    val masterVolume: Float = 0.8f,
    val isMuted: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    internal val repository = MediaRepository((application as CarMediaApp).database)
    // Reproductor único de la app, compartido con MediaPlaybackService (notificación, Android Auto, botones multimedia)
    val mediaSourceManager: MediaSourceManager = (application as CarMediaApp).mediaSourceManager
    val vehicleControlManager = VehicleControlManager(viewModelScope)

    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val volumeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: android.content.Intent?) {
            if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                updateVolumeFromSystem()
            }
        }
    }

    private fun updateVolumeFromSystem() {
        try {
            val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val ratio = if (maxVol > 0) currentVol.toFloat() / maxVol.toFloat() else 1.0f
            climateState.value = climateState.value.copy(masterVolume = ratio, isMuted = currentVol == 0)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // UI State
    val activeSource = MutableStateFlow(MediaSourceType.ALL)
    val nowPlaying: StateFlow<NowPlayingState> = mediaSourceManager.nowPlaying

    val stations = repository.getAllStations().stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    val songs = repository.getAllSongs().stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    val playlistVideos = repository.getPlaylistVideos().stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    val recommendedVideos = repository.getRecommendedVideos().stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    val lastWatchedVideo: StateFlow<VideoItem?> = mediaSourceManager.lastSelectedVideo

    // Los ~8.000 canales se cargan solo al usar la TV (o 8 s después de abrir): antes se leían en cada arranque
    // y retrasaban la app y la primera emisora en equipos lentos.
    private val iptvLoadRequested = MutableStateFlow(false)

    fun ensureIptvLoaded() {
        iptvLoadRequested.value = true
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val iptvChannels = iptvLoadRequested
        .flatMapLatest { requested -> if (requested) repository.getAllIptvChannels() else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val currentIptvChannel = MutableStateFlow<IptvChannel?>(null)

    val climateState = MutableStateFlow(ClimateState())

    // Modals & Playback Settings
    val showEqualizerDialog = MutableStateFlow(false)
    val showAddM3uDialog = MutableStateFlow(false)
    val showAddIptvDialog = MutableStateFlow(false)
    val showVehicleDialog = MutableStateFlow(false)
    val showSettingsDialog = MutableStateFlow(false)
    val showMoreOptionsDialog = MutableStateFlow(false)
    val isNightMode = MutableStateFlow(true)
    val isVideoFullscreen = MutableStateFlow(false)

    val isShuffleMode = MutableStateFlow(false)
    val repeatMode = MutableStateFlow(0) // 0: Normal / Loop playlist, 1: Repeat One, 2: Repeat Off
    val visualizerStyle = MutableStateFlow(3) // Por defecto EQ Tricolor. 0: Montaña Neón, 1: Blanco Lumínico, 2: Azul y Amarillo, 3: Tricolor (Verde/Amarillo/Rojo)
    val sleepTimerMinutesLeft = MutableStateFlow<Int?>(null)
    private var sleepTimerJob: kotlinx.coroutines.Job? = null

    // Colas activas de reproducción contextuales (por carpeta, artista, álbum, favoritos, etc.)
    val currentMusicQueue = MutableStateFlow<List<Song>>(emptyList())
    val currentVideoQueue = MutableStateFlow<List<VideoItem>>(emptyList())

    fun toggleShuffle() {
        isShuffleMode.value = !isShuffleMode.value
        savePlaybackState()
    }

    fun cycleRepeatMode() {
        repeatMode.value = (repeatMode.value + 1) % 3
        savePlaybackState()
    }

    fun setRepeatMode(mode: Int) {
        repeatMode.value = mode.coerceIn(0, 2)
        savePlaybackState()
    }

    fun cycleVisualizerStyle() {
        visualizerStyle.value = (visualizerStyle.value + 1) % 4
        savePlaybackState()
    }

    fun setVisualizerStyle(style: Int) {
        visualizerStyle.value = style.coerceIn(0, 3)
        savePlaybackState()
    }

    fun setSleepTimer(minutes: Int?) {
        sleepTimerJob?.cancel()
        if (minutes == null || minutes <= 0) {
            sleepTimerMinutesLeft.value = null
            return
        }
        sleepTimerMinutesLeft.value = minutes
        sleepTimerJob = viewModelScope.launch {
            var remaining = minutes
            while (remaining > 0) {
                kotlinx.coroutines.delay(60_000L)
                remaining--
                if (remaining <= 0) {
                    sleepTimerMinutesLeft.value = null
                    mediaSourceManager.pause()
                    break
                } else {
                    sleepTimerMinutesLeft.value = remaining
                }
            }
        }
    }

    // CAN Bus logs
    val canBusLogs = MutableStateFlow<List<CanBusEvent>>(emptyList())

    // Declaradas antes de init: el bloque init las usa (restorePlaybackState, importaciones en segundo plano).
    // Antes estaban más abajo y al arrancar valían null, así que nunca se restauraba lo que estaba sonando.
    private val playbackPrefs by lazy {
        application.getSharedPreferences("carmedia_playback_state", Context.MODE_PRIVATE)
    }
    val isImporting = MutableStateFlow(false)
    val importStatusMessage = MutableStateFlow<String?>(null)

    init {
        // Collect CAN Bus events
        viewModelScope.launch {
            vehicleControlManager.canBusAdapter.observeEvents().collect { event ->
                canBusLogs.value = (listOf(event) + canBusLogs.value).take(50)
                event.decodedCommand?.let { cmd ->
                    val action = when {
                        cmd.contains("NEXT", ignoreCase = true) || cmd.contains("CHANNEL_UP", ignoreCase = true) -> "NEXT_TRACK"
                        cmd.contains("PREV", ignoreCase = true) || cmd.contains("CHANNEL_DOWN", ignoreCase = true) -> "PREVIOUS_TRACK"
                        cmd.contains("PLAY", ignoreCase = true) -> "PLAY_PAUSE"
                        cmd.contains("MODE", ignoreCase = true) -> "CHANGE_SOURCE"
                        cmd.contains("VOL_UP", ignoreCase = true) || cmd.contains("VOLUME_UP", ignoreCase = true) -> "VOLUME_UP"
                        cmd.contains("VOL_DOWN", ignoreCase = true) || cmd.contains("VOLUME_DOWN", ignoreCase = true) -> "VOLUME_DOWN"
                        cmd.contains("MUTE", ignoreCase = true) -> "MUTE"
                        else -> null
                    }
                    if (action != null) {
                        handleVehicleCommand(action)
                    }
                }
            }
        }

        // Collect steering wheel commands
        viewModelScope.launch {
            vehicleControlManager.commands.collect { cmd ->
                handleVehicleCommand(cmd)
            }
        }

        // Initialize and listen to system radio volume
        updateVolumeFromSystem()
        try {
            val filter = android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            application.registerReceiver(volumeReceiver, filter)
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // Auto-play next video/song when current item finishes
        mediaSourceManager.onMediaEndedListener = {
            onTrackEnded()
        }
        mediaSourceManager.onPlaybackProblem = { importStatusMessage.value = it }
        mediaSourceManager.onReplayRequested = { replayCurrent() }

        viewModelScope.launch {
            activeSource.collect { if (it == MediaSourceType.TV) ensureIptvLoaded() }
        }
        viewModelScope.launch {
            kotlinx.coroutines.delay(8_000L)
            ensureIptvLoaded()
        }

        // Restore last playback state from previous session or car ignition
        restorePlaybackState()

        // Periodically persist playback position while playing (barato: sin búsquedas en listas)
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(10_000L)
                if (mediaSourceManager.player.isPlaying) {
                    savePlaybackState()
                }
            }
        }

        // Restore last watched video preview if available
        viewModelScope.launch {
            playlistVideos.collect { list ->
                if (list.isNotEmpty() && mediaSourceManager.lastSelectedVideo.value == null) {
                    val savedId = playbackPrefs.getString("last_watched_video_id", null)
                    val vid = list.find { it.id == savedId } ?: list.firstOrNull()
                    if (vid != null) {
                        mediaSourceManager.setLastSelectedVideo(vid)
                    }
                }
            }
        }

        // Limpiar duplicados previos de canciones y videos
        deduplicateMediaDatabase()

        // Auto-enriquecer carátulas integradas para canciones existentes que no tengan carátula
        autoEnrichMissingAlbumArt(application)
    }

    fun savePlaybackState() {
        try {
            val current = nowPlaying.value
            // Intención de reproducir: si el coche se apaga justo mientras carga, al volver debe seguir sonando
            val isPlaying = current.isPlaying && mediaSourceManager.player.currentMediaItem != null
            val pos = mediaSourceManager.player.currentPosition.coerceAtLeast(0L)
            val dur = mediaSourceManager.player.duration.coerceAtLeast(0L)

            val currentUri = mediaSourceManager.currentMediaUri

            playbackPrefs.edit().apply {
                putString("media_id", current.mediaId)
                putString("active_source", activeSource.value.name)
                putString("source_type", current.sourceType.name)
                putString("title", current.title)
                putString("subtitle", current.subtitle)
                putString("artwork_uri", current.artworkUri)
                putString("bitrate", current.bitrate)
                putBoolean("is_live", current.isLive)
                putBoolean("is_favorite", current.isFavorite)
                putLong("position_ms", pos)
                putLong("duration_ms", dur)
                putBoolean("was_playing", isPlaying)
                if (!currentUri.isNullOrEmpty()) {
                    putString("media_uri", currentUri)
                }
                putInt("repeat_mode", repeatMode.value)
                putBoolean("is_shuffle", isShuffleMode.value)
                putInt("visualizer_style", visualizerStyle.value)
                apply()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun restorePlaybackState() {
        try {
            // EQ Tricolor pasa a ser el estilo por defecto; se aplica una vez también a quien ya tenía otro guardado
            if (!playbackPrefs.getBoolean("visualizer_tricolor_default_applied", false)) {
                playbackPrefs.edit()
                    .putInt("visualizer_style", 3)
                    .putBoolean("visualizer_tricolor_default_applied", true)
                    .apply()
            }
            visualizerStyle.value = playbackPrefs.getInt("visualizer_style", 3).coerceIn(0, 3)
            if (!playbackPrefs.contains("title")) return
            // El reproductor vive en el proceso: si ya tiene contenido (p. ej. siguió sonando en segundo plano), no se interrumpe
            if (mediaSourceManager.player.currentMediaItem != null) return

            val savedActiveSourceName = playbackPrefs.getString("active_source", null)
            if (savedActiveSourceName != null) {
                try {
                    activeSource.value = MediaSourceType.valueOf(savedActiveSourceName)
                } catch (e: Exception) { /* valor guardado de una versión anterior: se ignora */ }
            }

            repeatMode.value = playbackPrefs.getInt("repeat_mode", 0)
            isShuffleMode.value = playbackPrefs.getBoolean("is_shuffle", false)

            val savedSourceTypeName = playbackPrefs.getString("source_type", null) ?: return
            val savedSourceType = try {
                MediaSourceType.valueOf(savedSourceTypeName)
            } catch (e: Exception) {
                MediaSourceType.RADIO
            }

            val savedTitle = playbackPrefs.getString("title", "") ?: ""
            if (savedTitle.isEmpty()) return

            val savedSubtitle = playbackPrefs.getString("subtitle", "") ?: ""
            val savedArtwork = playbackPrefs.getString("artwork_uri", null)
            val savedBitrate = playbackPrefs.getString("bitrate", "128 kbps") ?: "128 kbps"
            val isLive = playbackPrefs.getBoolean("is_live", true)
            val isFavorite = playbackPrefs.getBoolean("is_favorite", false)
            val positionMs = playbackPrefs.getLong("position_ms", 0L)
            val durationMs = playbackPrefs.getLong("duration_ms", 0L)
            val wasPlaying = playbackPrefs.getBoolean("was_playing", false)
            val mediaUri = playbackPrefs.getString("media_uri", null)
            val savedMediaId = playbackPrefs.getString("media_id", "") ?: ""

            // Set restored NowPlayingState in MediaSourceManager
            mediaSourceManager.setNowPlayingState(
                NowPlayingState(
                    title = savedTitle,
                    subtitle = savedSubtitle,
                    artworkUri = savedArtwork,
                    isLive = isLive,
                    bitrate = savedBitrate,
                    isPlaying = wasPlaying,
                    currentPositionMs = positionMs,
                    totalDurationMs = durationMs,
                    sourceType = savedSourceType,
                    isFavorite = isFavorite,
                    mediaId = savedMediaId
                )
            )

            if (mediaUri.isNullOrEmpty()) return

            if (savedSourceType == MediaSourceType.TV) {
                // Los canales de TV pueden requerir Referer/User-Agent: se recupera el canal antes de preparar
                viewModelScope.launch {
                    val channel = repository.findIptvChannel(savedMediaId, mediaUri)
                    if (channel != null) {
                        mediaSourceManager.setCurrentIptvChannel(channel)
                        currentIptvChannel.value = channel
                    }
                    if (mediaSourceManager.player.currentMediaItem == null) {
                        prepareRestoredItem(mediaUri, savedTitle, savedSubtitle, savedArtwork, isLive, positionMs, wasPlaying)
                    }
                }
            } else {
                prepareRestoredItem(mediaUri, savedTitle, savedSubtitle, savedArtwork, isLive, positionMs, wasPlaying)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun prepareRestoredItem(
        mediaUri: String,
        savedTitle: String,
        savedSubtitle: String,
        savedArtwork: String?,
        isLive: Boolean,
        positionMs: Long,
        wasPlaying: Boolean
    ) {
        try {
            run {
                val mediaItem = MediaItem.Builder()
                    .setUri(mediaUri)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(savedTitle)
                            .setArtist(savedSubtitle)
                            .setArtworkUri(savedArtwork?.let { Uri.parse(it) })
                            .build()
                    )
                    .build()

                if (isLive) {
                    // Mismo armado que al elegir el canal (HLS sin preparación rápida)
                    mediaSourceManager.setLiveMediaItem(mediaItem)
                } else {
                    mediaSourceManager.player.setMediaItem(mediaItem)
                }
                if (!isLive && positionMs > 0L) {
                    mediaSourceManager.player.seekTo(positionMs)
                }
                mediaSourceManager.player.prepare()
                if (wasPlaying) {
                    mediaSourceManager.player.play()
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun selectSource(source: MediaSourceType) {
        val previous = activeSource.value
        activeSource.value = source
        if (source != MediaSourceType.VIDEO && source != MediaSourceType.ALL) {
            isVideoFullscreen.value = false
        }
        if (source != MediaSourceType.TV && (previous == MediaSourceType.TV || mediaSourceManager.nowPlaying.value.sourceType == MediaSourceType.TV)) {
            mediaSourceManager.stop()
            currentIptvChannel.value = null
        }
        savePlaybackState()
    }

    fun playStation(station: Station) {
        if (activeSource.value != MediaSourceType.ALL) {
            activeSource.value = MediaSourceType.RADIO
        }
        isVideoFullscreen.value = false
        currentIptvChannel.value = null
        mediaSourceManager.playStation(station)
        savePlaybackState()
    }

    fun playSong(song: Song, queue: List<Song>? = null) {
        if (activeSource.value != MediaSourceType.ALL) {
            activeSource.value = MediaSourceType.MUSIC
        }
        isVideoFullscreen.value = false
        currentIptvChannel.value = null
        if (!queue.isNullOrEmpty()) {
            currentMusicQueue.value = queue
        } else if (currentMusicQueue.value.none { it.id == song.id || it.audioUri == song.audioUri }) {
            currentMusicQueue.value = songs.value
        }
        mediaSourceManager.playSong(song)
        savePlaybackState()
    }

    fun playVideo(video: VideoItem, queue: List<VideoItem>? = null) {
        if (activeSource.value != MediaSourceType.ALL) {
            activeSource.value = MediaSourceType.VIDEO
        }
        currentIptvChannel.value = null
        if (!queue.isNullOrEmpty()) {
            currentVideoQueue.value = queue
        } else if (currentVideoQueue.value.none { it.id == video.id }) {
            currentVideoQueue.value = playlistVideos.value
        }
        try {
            playbackPrefs.edit().putString("last_watched_video_id", video.id).apply()
        } catch (e: Exception) { android.util.Log.w("CarMediaPro", "No se pudo guardar el último video", e) }
        mediaSourceManager.playVideo(video)
        savePlaybackState()
    }

    fun playIptvChannel(channel: IptvChannel) {
        ensureIptvLoaded()
        currentIptvChannel.value = channel
        if (activeSource.value != MediaSourceType.ALL) {
            activeSource.value = MediaSourceType.TV
        }
        isVideoFullscreen.value = false
        mediaSourceManager.playIptvChannel(channel)
        savePlaybackState()
    }

    fun togglePlayPause() {
        mediaSourceManager.togglePlayPause()
        savePlaybackState()
    }

    /** ¿Es [id]/[title] el elemento que suena? Se compara por ID; el título solo sirve de respaldo para sesiones antiguas sin ID. */
    private fun isCurrent(id: String, title: String): Boolean {
        val current = nowPlaying.value
        return if (current.mediaId.isNotEmpty()) current.mediaId == id else current.title == title
    }

    private fun <T> neighborIndex(list: List<T>, currentIndex: Int, forward: Boolean): Int {
        if (isShuffleMode.value && list.size > 1) {
            return list.indices.filter { it != currentIndex }.random()
        }
        return if (forward) {
            if (currentIndex >= 0) (currentIndex + 1) % list.size else 0
        } else {
            if (currentIndex > 0) currentIndex - 1 else list.size - 1
        }
    }

    /** Ejecuta [block] sin cambiar la pestaña que el usuario está mirando. */
    private inline fun keepingView(block: () -> Unit) {
        val view = activeSource.value
        block()
        if (activeSource.value != view) {
            activeSource.value = view
            savePlaybackState()
        }
    }

    /**
     * Siguiente/anterior actúa sobre lo que suena, no sobre la pestaña abierta: antes, si sonaba música y se miraba la
     * lista de radio, al acabar la canción empezaba una emisora.
     */
    private fun skip(forward: Boolean, fromTrackEnd: Boolean) = keepingView {
        when (nowPlaying.value.sourceType) {
            MediaSourceType.RADIO, MediaSourceType.ALL -> {
                val list = stations.value
                if (list.isNotEmpty()) {
                    val idx = list.indexOfFirst { isCurrent(it.id, it.name) }
                    playStation(list[neighborIndex(list, idx, forward)])
                }
            }
            MediaSourceType.MUSIC -> {
                val queue = currentMusicQueue.value
                val list = if (queue.any { isCurrent(it.id, it.title) }) queue else songs.value
                if (list.isNotEmpty()) {
                    val idx = list.indexOfFirst { isCurrent(it.id, it.title) }
                    // "Repetir uno" solo aplica cuando la pista termina sola, no al pulsar siguiente/anterior
                    val target = if (fromTrackEnd && repeatMode.value == 1 && idx >= 0) idx else neighborIndex(list, idx, forward)
                    playSong(list[target], list)
                }
            }
            MediaSourceType.VIDEO -> {
                val queue = currentVideoQueue.value
                val list = if (queue.any { isCurrent(it.id, it.title) }) queue else playlistVideos.value
                if (list.isNotEmpty()) {
                    val idx = list.indexOfFirst { isCurrent(it.id, it.title) }
                    val target = if (fromTrackEnd && repeatMode.value == 1 && idx >= 0) idx else neighborIndex(list, idx, forward)
                    playVideo(list[target], list)
                }
            }
            MediaSourceType.TV -> {
                ensureIptvLoaded()
                viewModelScope.launch {
                    // Tras abrir la app los canales tardan unos segundos en cargar: se espera en vez de ignorar la tecla
                    val all = iptvChannels.first { it.isNotEmpty() }
                    if (nowPlaying.value.sourceType != MediaSourceType.TV) return@launch
                    val currentId = currentIptvChannel.value?.id
                    val matches = { ch: IptvChannel -> if (currentId != null) ch.id == currentId else isCurrent(ch.id, ch.name) }
                    // Se recorre la lista que se ve (país, favoritos o búsqueda) si el canal actual está en ella
                    val list = visibleIptvChannels.takeIf { v -> v.any(matches) } ?: all
                    playIptvChannel(list[neighborIndex(list, list.indexOfFirst(matches), forward)])
                }
            }
        }
    }

    /** Canales que muestra la pantalla de TV con los filtros aplicados. */
    var visibleIptvChannels: List<IptvChannel> = emptyList()

    /** Vuelve a cargar lo que muestra "Reproduciendo ahora" cuando el reproductor está vacío. */
    private fun replayCurrent() {
        when (nowPlaying.value.sourceType) {
            MediaSourceType.RADIO, MediaSourceType.ALL ->
                stations.value.find { isCurrent(it.id, it.name) }?.let { keepingView { playStation(it) } }
            MediaSourceType.MUSIC ->
                songs.value.find { isCurrent(it.id, it.title) }?.let { keepingView { playSong(it) } }
            MediaSourceType.VIDEO ->
                playlistVideos.value.find { isCurrent(it.id, it.title) }?.let { keepingView { playVideo(it) } }
            MediaSourceType.TV -> {
                ensureIptvLoaded()
                viewModelScope.launch {
                    iptvChannels.first { it.isNotEmpty() }.find { isCurrent(it.id, it.name) }?.let { playIptvChannel(it) }
                }
            }
        }
    }

    fun playNext() = skip(forward = true, fromTrackEnd = false)

    fun playPrevious() = skip(forward = false, fromTrackEnd = false)

    /** Fin natural de la pista: respeta "repetir uno" y "sin repetición" al final de la cola. */
    private fun onTrackEnded() {
        val type = nowPlaying.value.sourceType
        if (repeatMode.value == 2 && !isShuffleMode.value) {
            val atEnd = when (type) {
                MediaSourceType.MUSIC -> {
                    val list = currentMusicQueue.value.takeIf { q -> q.any { isCurrent(it.id, it.title) } } ?: songs.value
                    list.indexOfFirst { isCurrent(it.id, it.title) } == list.lastIndex
                }
                MediaSourceType.VIDEO -> {
                    val list = currentVideoQueue.value.takeIf { q -> q.any { isCurrent(it.id, it.title) } } ?: playlistVideos.value
                    list.indexOfFirst { isCurrent(it.id, it.title) } == list.lastIndex
                }
                else -> false
            }
            if (atEnd) return
        }
        skip(forward = true, fromTrackEnd = true)
    }

    fun toggleFavorite() {
        val current = nowPlaying.value
        if (current.sourceType == MediaSourceType.VIDEO) {
            // Los videos no tienen favoritos: antes la estrella se encendía pero no se guardaba nada
            importStatusMessage.value = "Los favoritos son para emisoras, canciones y canales de TV"
            return
        }
        val newFav = !current.isFavorite
        viewModelScope.launch {
            when (current.sourceType) {
                MediaSourceType.RADIO -> stations.value.find { isCurrent(it.id, it.name) }
                    ?.let { repository.toggleStationFavorite(it) }
                MediaSourceType.MUSIC -> songs.value.find { isCurrent(it.id, it.title) }
                    ?.let { repository.toggleSongFavorite(it) }
                MediaSourceType.TV -> (currentIptvChannel.value?.let { ch -> iptvChannels.value.find { it.id == ch.id } }
                    ?: iptvChannels.value.find { isCurrent(it.id, it.name) }
                    // Sesión restaurada: la lista completa puede no haberse cargado todavía
                    ?: currentIptvChannel.value?.copy(isFavorite = current.isFavorite))
                    ?.let { repository.toggleIptvFavorite(it) }
                else -> {}
            }
        }
        mediaSourceManager.setFavorite(newFav)
        savePlaybackState()
    }

    fun toggleSongFavorite(song: Song) {
        viewModelScope.launch {
            repository.toggleSongFavorite(song)
        }
        if (isCurrent(song.id, song.title)) {
            mediaSourceManager.setFavorite(!song.isFavorite)
            savePlaybackState()
        }
    }

    fun toggleStationFavorite(station: Station) {
        viewModelScope.launch {
            repository.toggleStationFavorite(station)
        }
        if (isCurrent(station.id, station.name)) {
            mediaSourceManager.setFavorite(!station.isFavorite)
            savePlaybackState()
        }
    }

    fun toggleIptvFavorite(channel: IptvChannel) {
        viewModelScope.launch {
            repository.toggleIptvFavorite(channel)
        }
        if (isCurrent(channel.id, channel.name)) {
            mediaSourceManager.setFavorite(!channel.isFavorite)
            savePlaybackState()
        }
    }

    // Climate Adjustments
    fun adjustLeftTemp(delta: Float) {
        climateState.value = climateState.value.copy(
            leftTemp = (climateState.value.leftTemp + delta).coerceIn(16.0f, 30.0f)
        )
    }

    fun adjustRightTemp(delta: Float) {
        climateState.value = climateState.value.copy(
            rightTemp = (climateState.value.rightTemp + delta).coerceIn(16.0f, 30.0f)
        )
    }

    fun cycleFanSpeed() {
        val next = (climateState.value.fanSpeed % 7) + 1
        climateState.value = climateState.value.copy(fanSpeed = next)
    }

    fun toggleMute() {
        val isMuted = !climateState.value.isMuted
        try {
            if (isMuted) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI)
                climateState.value = climateState.value.copy(isMuted = true)
            } else {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, AudioManager.FLAG_SHOW_UI)
                updateVolumeFromSystem()
            }
        } catch (e: Exception) {
            climateState.value = climateState.value.copy(isMuted = isMuted)
        }
        mediaSourceManager.player.volume = 1.0f
    }

    fun setMasterVolume(volume: Float) {
        try {
            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val targetVol = (volume * maxVol).roundToInt().coerceIn(0, maxVol)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, AudioManager.FLAG_SHOW_UI)
            updateVolumeFromSystem()
        } catch (e: Exception) {
            climateState.value = climateState.value.copy(masterVolume = volume, isMuted = false)
        }
        // Player volume ALWAYS 1.0f full line level - audio is controlled directly by the car radio
        mediaSourceManager.player.volume = 1.0f
    }

    // M3U Import
    /** Descarga una lista con tiempos de espera (URL.openStream() podía quedarse colgado indefinidamente). */
    private fun openPlaylistStream(urlStr: String): java.io.InputStream {
        var url = URL(urlStr.trim())
        // Las redirecciones se siguen a mano: HttpURLConnection no pasa de http a https (acortadores, GitHub, etc.)
        repeat(6) {
            val connection = url.openConnection() as? java.net.HttpURLConnection
                ?: throw java.io.IOException("La dirección debe empezar por http:// o https://")
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", com.carmedia.pro.core.playback.RADIO_USER_AGENT)
            val code = connection.responseCode
            if (code in 200..299) return connection.inputStream
            val location = connection.getHeaderField("Location")
            connection.disconnect()
            if (code !in 300..399 || location == null) throw java.io.IOException("El servidor respondió HTTP $code")
            url = URL(url, location)
        }
        throw java.io.IOException("Demasiadas redirecciones")
    }

    /** Inserta emisoras conservando el favorito de las que ya existían (mismo ID estable). */
    private suspend fun saveImportedStations(parsed: List<Station>) {
        if (parsed.isEmpty()) {
            importStatusMessage.value = "La lista no contiene emisoras válidas"
            return
        }
        val favorites = repository.getFavoriteStationIds()
        val baseOrder = (stations.value.maxOfOrNull { it.orderIndex } ?: -1) + 1
        repository.insertStations(parsed.map {
            it.copy(isFavorite = it.id in favorites, orderIndex = baseOrder + it.orderIndex)
        })
        importStatusMessage.value = "Se importaron ${parsed.size} emisoras"
    }

    /** Inserta canales del usuario (prefijo "tvu_"): no se borran al recargar la lista integrada. */
    private suspend fun saveImportedChannels(parsed: List<IptvChannel>) {
        if (parsed.isEmpty()) {
            importStatusMessage.value = "La lista no contiene canales válidos"
            return
        }
        val favorites = repository.getFavoriteIptvChannelIds()
        val baseOrder = repository.getIptvMaxOrderIndex() + 1
        repository.insertIptvChannels(parsed.map {
            it.copy(isFavorite = it.id in favorites, orderIndex = baseOrder + it.orderIndex)
        })
        importStatusMessage.value = "Se importaron ${parsed.size} canales"
    }

    fun importM3uFromUrl(urlStr: String, countryTag: String = "M3U") {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val parsedStations = openPlaylistStream(urlStr).use { M3UParser.parse(it, countryTag) }
                saveImportedStations(parsedStations)
            } catch (e: Exception) {
                e.printStackTrace()
                importStatusMessage.value = "No se pudo descargar la lista: ${e.message}"
            }
        }
    }

    fun importM3uFromStream(inputStream: java.io.InputStream) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                saveImportedStations(inputStream.use { M3UParser.parse(it) })
            } catch (e: Exception) {
                e.printStackTrace()
                importStatusMessage.value = "No se pudo leer la lista: ${e.message}"
            }
        }
    }

    // IPTV Import
    fun importIptvFromUrl(urlStr: String) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val parsedChannels = openPlaylistStream(urlStr).use {
                    M3UParser.parseIptv(it, idPrefix = M3UParser.USER_IPTV_PREFIX)
                }
                saveImportedChannels(parsedChannels)
            } catch (e: Exception) {
                e.printStackTrace()
                importStatusMessage.value = "No se pudo descargar la lista: ${e.message}"
            }
        }
    }

    fun importIptvFromStream(inputStream: java.io.InputStream) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                saveImportedChannels(inputStream.use {
                    M3UParser.parseIptv(it, idPrefix = M3UParser.USER_IPTV_PREFIX)
                })
            } catch (e: Exception) {
                e.printStackTrace()
                importStatusMessage.value = "No se pudo leer la lista: ${e.message}"
            }
        }
    }

    fun handleVehicleCommand(action: String) {
        when (action) {
            "NEXT_TRACK", "CHANNEL_UP" -> playNext()
            "PREVIOUS_TRACK", "CHANNEL_DOWN" -> playPrevious()
            "PLAY_PAUSE" -> togglePlayPause()
            // Teclas separadas: PAUSE nunca arranca la reproducción y PLAY nunca la detiene
            "PLAY" -> if (!nowPlaying.value.isPlaying) togglePlayPause()
            "PAUSE" -> {
                mediaSourceManager.pause()
                savePlaybackState()
            }
            "VOLUME_UP" -> {
                try {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                    updateVolumeFromSystem()
                } catch (e: Exception) {
                    setMasterVolume((climateState.value.masterVolume + 0.05f).coerceAtMost(1f))
                }
            }
            "VOLUME_DOWN" -> {
                try {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                    updateVolumeFromSystem()
                } catch (e: Exception) {
                    setMasterVolume((climateState.value.masterVolume - 0.05f).coerceAtLeast(0f))
                }
            }
            "MUTE" -> toggleMute()
            "CHANGE_SOURCE" -> {
                val nextSource = when (activeSource.value) {
                    MediaSourceType.ALL -> MediaSourceType.RADIO
                    MediaSourceType.RADIO -> MediaSourceType.MUSIC
                    MediaSourceType.MUSIC -> MediaSourceType.VIDEO
                    MediaSourceType.VIDEO -> MediaSourceType.TV
                    MediaSourceType.TV -> MediaSourceType.ALL
                }
                selectSource(nextSource)
            }
        }
    }

    // Media Import & Scanning from USB / Local Storage

    fun clearImportStatusMessage() {
        importStatusMessage.value = null
    }


    override fun onCleared() {
        super.onCleared()
        try {
            getApplication<Application>().unregisterReceiver(volumeReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        // El reproductor es del proceso y lo sigue usando MediaPlaybackService: no se libera aquí
        mediaSourceManager.onMediaEndedListener = null
        mediaSourceManager.onPlaybackProblem = null
        mediaSourceManager.onReplayRequested = null
    }
}

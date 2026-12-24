package com.carmedia.pro.presentation.dashboard

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carmedia.pro.core.playback.MediaSourceType
import com.carmedia.pro.core.theme.*
import com.carmedia.pro.presentation.MainViewModel
import com.carmedia.pro.presentation.clearMusicLibrary
import com.carmedia.pro.presentation.clearVideoLibrary
import com.carmedia.pro.presentation.importFromTreeUri
import com.carmedia.pro.presentation.importMediaFromDirectory
import com.carmedia.pro.presentation.importSongsFromUris
import com.carmedia.pro.presentation.importVideosFromUris
import com.carmedia.pro.presentation.dashboard.components.*
import com.carmedia.pro.presentation.explorer.StorageExplorerDialog
import com.carmedia.pro.presentation.iptv.AddIptvDialog
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activeSource by viewModel.activeSource.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val stations by viewModel.stations.collectAsState()
    val songs by viewModel.songs.collectAsState()
    val playlistVideos by viewModel.playlistVideos.collectAsState()
    val recommendedVideos by viewModel.recommendedVideos.collectAsState()
    val iptvChannels by viewModel.iptvChannels.collectAsState()
    val isVideoFullscreen by viewModel.isVideoFullscreen.collectAsState()

    BackHandler(enabled = isVideoFullscreen) {
        viewModel.isVideoFullscreen.value = false
    }
    val currentIptvChannel by viewModel.currentIptvChannel.collectAsState()
    val showAddIptvDialog by viewModel.showAddIptvDialog.collectAsState()
    val isNightMode by viewModel.isNightMode.collectAsState()
    val lastWatchedVideo by viewModel.lastWatchedVideo.collectAsState()

    val isShuffle by viewModel.isShuffleMode.collectAsState()
    val visualizerStyle by viewModel.visualizerStyle.collectAsState()
    val showMoreOptionsDialog by viewModel.showMoreOptionsDialog.collectAsState()
    val repeatMode by viewModel.repeatMode.collectAsState()
    val sleepTimerMinutesLeft by viewModel.sleepTimerMinutesLeft.collectAsState()

    val isImporting by viewModel.isImporting.collectAsState()
    val importStatusMessage by viewModel.importStatusMessage.collectAsState()

    LaunchedEffect(importStatusMessage) {
        if (importStatusMessage != null) {
            android.widget.Toast.makeText(context, importStatusMessage, android.widget.Toast.LENGTH_LONG).show()
            delay(4000L)
            viewModel.clearImportStatusMessage()
        }
    }

    var showAudioModal by remember { mutableStateOf(false) }
    var showVideoModal by remember { mutableStateOf(false) }

    // Android 11+: el explorador integrado lee rutas del USB con java.io.File, lo que requiere
    // "Acceso a todos los archivos". Se pide una vez por sesión al abrir el explorador.
    var allFilesAccessAsked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(showAudioModal, showVideoModal) {
        if ((showAudioModal || showVideoModal) && !allFilesAccessAsked &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
            !android.os.Environment.isExternalStorageManager()
        ) {
            allFilesAccessAsked = true
            android.widget.Toast.makeText(
                context,
                "Para ver todos los archivos del USB, active \"Acceso a todos los archivos\" para Car Media Pro",
                android.widget.Toast.LENGTH_LONG
            ).show()
            try {
                context.startActivity(
                    android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        android.net.Uri.parse("package:${context.packageName}")
                    )
                )
            } catch (e: Exception) {
                try {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                } catch (e2: Exception) {
                    e2.printStackTrace()
                }
            }
        }
    }

    // System File Pickers for Audio and Video (USB / Storage)
    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (!uris.isNullOrEmpty()) {
            viewModel.importSongsFromUris(uris, context)
        }
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (!uris.isNullOrEmpty()) {
            viewModel.importVideosFromUris(uris, context)
        }
    }

    val audioTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromTreeUri(uri, isVideo = false, context = context)
        }
    }

    val videoTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.importFromTreeUri(uri, isVideo = true, context = context)
        }
    }

    // Root Container hosting Dashboard and Fullscreen Overlay
    Box(modifier = modifier.fillMaxSize()) {
        // Main Fullscreen Automotive Console Layout
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(CockpitDark)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
        // Top Status and Source Navigation Bar
        TopHeaderBar(
            activeSource = activeSource,
            onSourceSelected = { viewModel.selectSource(it) },
            isNightMode = isNightMode,
            onToggleNightMode = { viewModel.isNightMode.value = !isNightMode },
            onOpenSettings = { viewModel.showSettingsDialog.value = true },
            onOpenVehicleControl = { viewModel.showVehicleDialog.value = true }
        )

        // Central Content Area: Dedicated Fullscreen View per Selected Source
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 4.dp)
        ) {
            when (activeSource) {
                MediaSourceType.ALL -> {
                    // ALL MODULES TOGETHER (Full Cockpit Grid View)
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // TOP ROW (RADIO M3U • REPRODUCIENDO AHORA • MÚSICA MP3)
                        Row(
                            modifier = Modifier
                                .weight(1.35f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RadioM3uCard(
                                stations = stations,
                                currentPlayingTitle = nowPlaying.title,
                                isPlaying = nowPlaying.isSounding,
                                onSelectStation = { viewModel.playStation(it) },
                                onToggleFavorite = { viewModel.toggleStationFavorite(it) },
                                onAddM3uClicked = { viewModel.showAddM3uDialog.value = true },
                                modifier = Modifier.weight(1.15f)
                            )

                            NowPlayingCard(
                                nowPlaying = nowPlaying,
                                isShuffle = isShuffle,
                                visualizerStyle = visualizerStyle,
                                onTogglePlayPause = { viewModel.togglePlayPause() },
                                onPlayNext = { viewModel.playNext() },
                                onPlayPrevious = { viewModel.playPrevious() },
                                onToggleFavorite = { viewModel.toggleFavorite() },
                                onToggleShuffle = { viewModel.toggleShuffle() },
                                onOpenEqualizer = { viewModel.showEqualizerDialog.value = true },
                                onCycleVisualizer = { viewModel.cycleVisualizerStyle() },
                                onOpenMore = { viewModel.showMoreOptionsDialog.value = true },
                                onSelectRadio = { viewModel.selectSource(MediaSourceType.RADIO) },
                                progressFlow = viewModel.mediaSourceManager.progress,
                                modifier = Modifier.weight(1.3f)
                            )

                            MusicMp3Card(
                                songs = songs,
                                currentPlayingTitle = nowPlaying.title,
                                onSelectSong = { song, queue -> viewModel.playSong(song, queue) },
                                onExploreMusic = { showAudioModal = true },
                                onToggleFavorite = { viewModel.toggleSongFavorite(it) },
                                modifier = Modifier.weight(1.25f)
                            )
                        }

                        // BOTTOM ROW (REPRODUCTOR DE VIDEO • CONTENIDO RECOMENDADO)
                        Row(
                            modifier = Modifier
                                .weight(1.15f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VideoPlayerCard(
                                player = viewModel.mediaSourceManager.player,
                                videoList = playlistVideos,
                                activeSource = activeSource,
                                nowPlaying = nowPlaying,
                                lastWatchedVideo = lastWatchedVideo,
                                onSelectVideo = { video, queue -> viewModel.playVideo(video, queue) },
                                onExploreVideos = { showVideoModal = true },
                                onPlayNext = { viewModel.playNext() },
                                onPlayPrevious = { viewModel.playPrevious() },
                                isFullscreen = isVideoFullscreen,
                                onToggleFullscreen = { viewModel.isVideoFullscreen.value = it },
                                modifier = Modifier.weight(2.45f)
                            )

                            RecommendedVideosCard(
                                recommendedVideos = recommendedVideos,
                                currentPlayingTitle = nowPlaying.title,
                                onSelectVideo = { video, queue -> viewModel.playVideo(video, queue) },
                                onExploreVideos = { showVideoModal = true },
                                modifier = Modifier.weight(1.25f)
                            )
                        }
                    }
                }

                MediaSourceType.RADIO -> {
                    // DEDICATED RADIO MODE: Full-height station list + Big Radio Player
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RadioM3uCard(
                            stations = stations,
                            currentPlayingTitle = nowPlaying.title,
                            isPlaying = nowPlaying.isSounding,
                            onSelectStation = { viewModel.playStation(it) },
                            onToggleFavorite = { viewModel.toggleStationFavorite(it) },
                            onAddM3uClicked = { viewModel.showAddM3uDialog.value = true },
                            modifier = Modifier.weight(1.15f)
                        )

                        NowPlayingCard(
                            nowPlaying = nowPlaying,
                            isShuffle = isShuffle,
                            visualizerStyle = visualizerStyle,
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onPlayNext = { viewModel.playNext() },
                            onPlayPrevious = { viewModel.playPrevious() },
                            onToggleFavorite = { viewModel.toggleFavorite() },
                            onToggleShuffle = { viewModel.toggleShuffle() },
                            onOpenEqualizer = { viewModel.showEqualizerDialog.value = true },
                            onCycleVisualizer = { viewModel.cycleVisualizerStyle() },
                            onOpenMore = { viewModel.showMoreOptionsDialog.value = true },
                            onSelectRadio = { viewModel.selectSource(MediaSourceType.RADIO) },
                                progressFlow = viewModel.mediaSourceManager.progress,
                            modifier = Modifier.weight(1.35f)
                        )
                    }
                }

                MediaSourceType.MUSIC -> {
                    // DEDICATED MUSIC MODE: Full-height songs library + Big Music Player
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MusicMp3Card(
                            songs = songs,
                            currentPlayingTitle = nowPlaying.title,
                            onSelectSong = { song, queue -> viewModel.playSong(song, queue) },
                            onExploreMusic = { showAudioModal = true },
                            onToggleFavorite = { viewModel.toggleSongFavorite(it) },
                            modifier = Modifier.weight(1.15f)
                        )

                        NowPlayingCard(
                            nowPlaying = nowPlaying,
                            isShuffle = isShuffle,
                            visualizerStyle = visualizerStyle,
                            onTogglePlayPause = { viewModel.togglePlayPause() },
                            onPlayNext = { viewModel.playNext() },
                            onPlayPrevious = { viewModel.playPrevious() },
                            onToggleFavorite = { viewModel.toggleFavorite() },
                            onToggleShuffle = { viewModel.toggleShuffle() },
                            onOpenEqualizer = { viewModel.showEqualizerDialog.value = true },
                            onCycleVisualizer = { viewModel.cycleVisualizerStyle() },
                            onOpenMore = { viewModel.showMoreOptionsDialog.value = true },
                            onSelectRadio = { viewModel.selectSource(MediaSourceType.RADIO) },
                                progressFlow = viewModel.mediaSourceManager.progress,
                            modifier = Modifier.weight(1.35f)
                        )
                    }
                }

                MediaSourceType.VIDEO -> {
                    // DEDICATED YOUTUBE-STYLE VIDEO MODE:
                    // Arriba: La lista a la izquierda, el cuadro de video a la derecha
                    // Abajo: Lo recomendado en forma de carrete abajo
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Top Section: Lista a la izquierda + Cuadro de Video a la derecha
                        Row(
                            modifier = Modifier
                                .weight(1.85f)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // La lista a la izquierda
                            VideoPlaylistCard(
                                videoList = playlistVideos,
                                selectedVideoId = lastWatchedVideo?.id ?: "",
                                currentPlayingTitle = nowPlaying.title,
                                onSelectVideo = { video, queue -> viewModel.playVideo(video, queue) },
                                onExploreVideos = { showVideoModal = true },
                                modifier = Modifier.weight(1.0f)
                            )

                            // El cuadro de video a la derecha
                            VideoViewportCard(
                                player = viewModel.mediaSourceManager.player,
                                activeSource = activeSource,
                                nowPlaying = nowPlaying,
                                videoList = playlistVideos,
                                lastWatchedVideo = lastWatchedVideo,
                                onSelectVideo = { video, queue -> viewModel.playVideo(video, queue) },
                                onExploreVideos = { showVideoModal = true },
                                onPlayNext = { viewModel.playNext() },
                                onPlayPrevious = { viewModel.playPrevious() },
                                isFullscreen = isVideoFullscreen,
                                onToggleFullscreen = { viewModel.isVideoFullscreen.value = it },
                                modifier = Modifier.weight(2.05f)
                            )
                        }

                        // Bottom Section: Lo recomendado en forma de carrete abajo
                        RecommendedVideosCard(
                            recommendedVideos = recommendedVideos,
                            currentPlayingTitle = nowPlaying.title,
                            onSelectVideo = { video, queue -> viewModel.playVideo(video, queue) },
                            onExploreVideos = { showVideoModal = true },
                            modifier = Modifier
                                .weight(1.05f)
                                .fillMaxWidth()
                        )
                    }
                }

                MediaSourceType.TV -> {
                    // DEDICATED IPTV SCREEN (TV EN VIVO)
                    // Reproductor a pantalla completa con lista translúcida a la izquierda y barra EPG translúcida abajo
                    IptvPlayerScreen(
                        player = viewModel.mediaSourceManager.player,
                        channels = iptvChannels,
                        currentChannel = currentIptvChannel,
                        activeSource = activeSource,
                        onSelectChannel = { viewModel.playIptvChannel(it) },
                        onToggleFavorite = { viewModel.toggleIptvFavorite(it) },
                        onOpenAddM3u = { viewModel.showAddIptvDialog.value = true },
                        onVisibleChannelsChange = { viewModel.visibleIptvChannels = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    // SUPERPOSICIÓN TOTAL PANTALLA COMPLETA 100% EDGE-TO-EDGE
    // Cubre herméticamente toda la pantalla sin dejar visible ni un solo píxel de los módulos debajo o a la derecha
    if (isVideoFullscreen && (activeSource == MediaSourceType.ALL || activeSource == MediaSourceType.VIDEO)) {
            FullscreenVideoOverlay(
                player = viewModel.mediaSourceManager.player,
                nowPlaying = nowPlaying,
                onDismiss = { viewModel.isVideoFullscreen.value = false },
                onPlayNext = { viewModel.playNext() },
                onPlayPrevious = { viewModel.playPrevious() }
            )
        }
    }

    // Audio USB / Storage Explorer Dialog (Con soporte de subcarpetas completas)
    if (showAudioModal) {
        StorageExplorerDialog(
            isVideo = false,
            onImportDirectory = { dir ->
                viewModel.importMediaFromDirectory(dir, isVideo = false, context = context)
            },
            onOpenSystemPicker = {
                showAudioModal = false
                try {
                    audioTreeLauncher.launch(null)
                } catch (e: Exception) {
                    try {
                        audioLauncher.launch(arrayOf("audio/*", "*/*"))
                    } catch (e2: Exception) {
                        android.widget.Toast.makeText(context, "El selector del sistema no está disponible en este dispositivo. Use el explorador integrado.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { showAudioModal = false }
        )
    }

    // Video USB / Storage Explorer Dialog (Con soporte de subcarpetas completas)
    if (showVideoModal) {
        StorageExplorerDialog(
            isVideo = true,
            onImportDirectory = { dir ->
                viewModel.importMediaFromDirectory(dir, isVideo = true, context = context)
            },
            onOpenSystemPicker = {
                showVideoModal = false
                try {
                    videoTreeLauncher.launch(null)
                } catch (e: Exception) {
                    try {
                        videoLauncher.launch(arrayOf("video/*", "*/*"))
                    } catch (e2: Exception) {
                        android.widget.Toast.makeText(context, "El selector del sistema no está disponible en este dispositivo. Use el explorador integrado.", android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { showVideoModal = false }
        )
    }

    // Indicador flotante de escaneo e importación de carpetas
    if (isImporting) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            containerColor = Color(0xFF161924),
            shape = RoundedCornerShape(14.dp),
            title = {
                Text(
                    text = "IMPORTANDO MULTIMEDIA",
                    color = NeonGreen,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.padding(vertical = 8.dp)
                ) {
                    CircularProgressIndicator(
                        color = NeonGreen,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = importStatusMessage ?: "Escaneando carpeta y todas sus subcarpetas...",
                        color = TextPrimary,
                        fontSize = 12.sp
                    )
                }
            }
        )
    }

    // IPTV Import M3U Dialog (URL / USB)
    if (showAddIptvDialog) {
        AddIptvDialog(
            onImportUrl = { url ->
                viewModel.importIptvFromUrl(url)
            },
            onImportFile = { uri ->
                try {
                    val stream = context.contentResolver.openInputStream(uri)
                    if (stream != null) {
                        viewModel.importIptvFromStream(stream)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            },
            onDismiss = { viewModel.showAddIptvDialog.value = false }
        )
    }

    // Now Playing More Options Dialog (Repeat mode, Sleep timer, Track metadata, DSP shortcuts, Clean library)
    if (showMoreOptionsDialog) {
        TrackMoreOptionsDialog(
            nowPlaying = nowPlaying,
            repeatMode = repeatMode,
            onSetRepeatMode = { viewModel.setRepeatMode(it) },
            sleepTimerMinutesLeft = sleepTimerMinutesLeft,
            onSetSleepTimer = { viewModel.setSleepTimer(it) },
            onOpenEqualizer = { viewModel.showEqualizerDialog.value = true },
            onOpenExplorer = { showAudioModal = true },
            onClearMusicLibrary = { viewModel.clearMusicLibrary() },
            onClearVideoLibrary = { viewModel.clearVideoLibrary() },
            songsCount = songs.size,
            videosCount = playlistVideos.size,
            onDismiss = { viewModel.showMoreOptionsDialog.value = false }
        )
    }
}

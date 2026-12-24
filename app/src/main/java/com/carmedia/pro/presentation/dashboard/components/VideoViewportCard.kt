package com.carmedia.pro.presentation.dashboard.components

import com.carmedia.pro.core.playback.resumePlayback
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.carmedia.pro.core.playback.MediaSourceType
import com.carmedia.pro.core.playback.NowPlayingState
import com.carmedia.pro.core.theme.*
import com.carmedia.pro.data.model.VideoItem
import kotlinx.coroutines.delay
import java.util.Locale

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.graphics.Brush

/**
 * Cuadro de Video independiente (Reproductor de Video a la derecha)
 * Con controles dinámicos 100% reales, auto-ocultado de 5s, modo Fill por defecto y pantalla completa fluida.
 */
@OptIn(UnstableApi::class)
// Reproductor de video de la pantalla principal (separado de VideoPlayerCard.kt).

@Composable
fun VideoViewportCard(
    player: ExoPlayer,
    activeSource: MediaSourceType,
    nowPlaying: NowPlayingState? = null,
    videoList: List<VideoItem> = emptyList(),
    lastWatchedVideo: VideoItem? = null,
    onSelectVideo: (VideoItem, List<VideoItem>) -> Unit,
    onExploreVideos: () -> Unit,
    onPlayNext: () -> Unit = {},
    onPlayPrevious: () -> Unit = {},
    isFullscreen: Boolean = false,
    onToggleFullscreen: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    // Solo si lo cargado es un video: con la radio sonando, la pestaña VIDEOS mostraba un visor negro
    val isVideoActive = player.currentMediaItem != null &&
            (nowPlaying?.sourceType ?: activeSource) == MediaSourceType.VIDEO

    var isPlaying by remember { mutableStateOf(player.isPlaying && isVideoActive) }
    var currentPositionMs by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var durationMs by remember { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }

    // Proporción de aspecto del video actual (ancho / alto)
    var currentVideoRatio by remember {
        mutableFloatStateOf(
            if (player.videoSize.height > 0) {
                player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
            } else {
                1.777f
            }
        )
    }

    // Modo de visualización: "AUTO" (Adaptativo inteligente), "FILL" (Llenar 16:9), "FIT" (Original), "ZOOM" (Recortar)
    var aspectMode by remember { mutableStateOf("AUTO") }

    val effectiveResizeMode = when (aspectMode) {
        "FIT" -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        "FILL" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        "ZOOM" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> {
            // MODO AUTO INTELIGENTE:
            // - Videos móviles / Instagram / TikTok / verticales (ratio < 1.05): Mantiene proporción original (FIT) sin deformar
            // - Videos 4:3 u horizontales (ratio >= 1.05): Se adaptan a 16:9 pantalla panorámica (FILL) sin bordes negros y sin recortar la imagen
            if (currentVideoRatio < 1.05f) {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
        }
    }

    // Control de visibilidad OSD con auto-ocultado tras 5 segundos de inactividad
    var showOsd by remember { mutableStateOf(true) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun refreshInteraction() {
        lastInteractionTime = System.currentTimeMillis()
        if (!showOsd) showOsd = true
    }

    // Auto-ocultado estable de 5 segundos
    LaunchedEffect(showOsd, isPlaying) {
        if (showOsd && isPlaying) {
            while (true) {
                delay(500L)
                val idle = System.currentTimeMillis() - lastInteractionTime
                if (idle >= 5000L) {
                    showOsd = false
                    break
                }
            }
        }
    }

    // Sincronización inmediata cuando cambia el estado activo de video
    LaunchedEffect(isVideoActive, nowPlaying?.isPlaying) {
        if (isVideoActive) {
            isPlaying = player.isPlaying
            durationMs = player.duration.coerceAtLeast(0L)
            currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.videoSize.height > 0) {
                currentVideoRatio = player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
            }
        } else {
            isPlaying = false
        }
    }

    // Sincronización en tiempo real con eventos de ExoPlayer
    // Clave por tipo de fuente (no por nowPlaying completo): antes el listener se quitaba y volvía a
    // registrar con cada cambio de estado de reproducción
    DisposableEffect(player, activeSource, nowPlaying?.sourceType) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.height > 0) {
                    currentVideoRatio = videoSize.width.toFloat() / videoSize.height.toFloat()
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (nowPlaying?.sourceType == MediaSourceType.VIDEO) {
                    isPlaying = playing
                } else {
                    isPlaying = false
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (nowPlaying?.sourceType == MediaSourceType.VIDEO) {
                    durationMs = player.duration.coerceAtLeast(0L)
                    currentPositionMs = player.currentPosition.coerceAtLeast(0L)
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                if (nowPlaying?.sourceType == MediaSourceType.VIDEO) {
                    durationMs = player.duration.coerceAtLeast(0L)
                    currentPositionMs = 0L
                    if (player.videoSize.height > 0) {
                        currentVideoRatio = player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
                    }
                }
            }
        }
        player.addListener(listener)
        if (isVideoActive) {
            isPlaying = player.isPlaying
            durationMs = player.duration.coerceAtLeast(0L)
            currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            if (player.videoSize.height > 0) {
                currentVideoRatio = player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
            }
        }
        onDispose {
            player.removeListener(listener)
        }
    }

    // Actualización de posición en bucle mientras el video reproduce
    LaunchedEffect(isPlaying, isVideoActive) {
        while (isPlaying && isVideoActive) {
            currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            delay(250L)
        }
    }

    Card(
        modifier = modifier
            .fillMaxHeight()
            .border(1.5.dp, NeonGreenBorder, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "REPRODUCTOR DE VIDEO",
                    color = NeonGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )

                if (isVideoActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(if (isPlaying) NeonGreen else Color.Gray)
                        )
                        Text(
                            text = if (isPlaying) "EN REPRODUCCIÓN" else "EN PAUSA",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPlaying) NeonGreen else Color.Gray
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (!isFullscreen) {
                    if (isVideoActive) {
                        var cardPlayerView by remember { mutableStateOf<PlayerView?>(null) }

                        // Guarda una portada desde la imagen del video si el archivo no la tenía
                        val coverContext = LocalContext.current.applicationContext
                        LaunchedEffect(cardPlayerView) {
                            cardPlayerView?.let { capturePlaybackCovers(coverContext, it, player) }
                        }

                        // Re-vincular de forma garantizada la superficie cuando se retorna de pantalla completa o cambia de vista
                        LaunchedEffect(isFullscreen) {
                            if (!isFullscreen) {
                                cardPlayerView?.let { pv ->
                                    pv.player = null
                                    pv.player = player
                                }
                            }
                        }

                        Box(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            // Vista activa de ExoPlayer (SurfaceView)
                            AndroidView(
                                factory = { ctx ->
                                    (android.view.LayoutInflater.from(ctx).inflate(
                                        com.carmedia.pro.R.layout.view_car_video_player,
                                        null
                                    ) as PlayerView).apply {
                                        this.player = player
                                        this.useController = false
                                        this.resizeMode = effectiveResizeMode
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                        cardPlayerView = this
                                    }
                                },
                                update = { view ->
                                    if (view.player !== player) {
                                        view.player = player
                                    }
                                    view.resizeMode = effectiveResizeMode
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            // Capa de gestos táctiles (Tap simple: OSD, Doble tap: Pantalla Completa)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onDoubleTap = {
                                                onToggleFullscreen(!isFullscreen)
                                            },
                                            onTap = {
                                                showOsd = !showOsd
                                                if (showOsd) refreshInteraction()
                                            }
                                        )
                                    }
                            )

                            // Botón central de Play si está pausado
                            if (!isPlaying) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Color(0x99000000))
                                        .border(1.5.dp, NeonGreen, CircleShape)
                                        .clickable {
                                            player.resumePlayback()
                                            isPlaying = true
                                            refreshInteraction()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Reproducir",
                                        tint = NeonGreen,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            }

                            // OSD Inferior Translúcido con auto-ocultado de 5s
                            androidx.compose.animation.AnimatedVisibility(
                                visible = showOsd || !isPlaying,
                                enter = androidx.compose.animation.fadeIn(),
                                exit = androidx.compose.animation.fadeOut(),
                                modifier = Modifier.align(Alignment.BottomCenter)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                                listOf(
                                                    Color.Transparent,
                                                    Color(0x66000000),
                                                    Color(0x99000000)
                                                )
                                            )
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    // Video Anterior
                                    IconButton(
                                        onClick = {
                                            refreshInteraction()
                                            onPlayPrevious()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SkipPrevious,
                                            contentDescription = "Video Anterior",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // Play/Pausa
                                    IconButton(
                                        onClick = {
                                            refreshInteraction()
                                            if (player.isPlaying) {
                                                player.pause()
                                                isPlaying = false
                                            } else {
                                                player.resumePlayback()
                                                isPlaying = true
                                            }
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = "Play/Pausa",
                                            tint = NeonGreen,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    // Video Siguiente
                                    IconButton(
                                        onClick = {
                                            refreshInteraction()
                                            onPlayNext()
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.SkipNext,
                                            contentDescription = "Video Siguiente",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // Tiempo transcurrido real
                                    Text(
                                        text = formatVideoTime(currentPositionMs),
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.White
                                    )

                                    // Barra deslizadora interactiva táctil
                                    val sliderValue = if (durationMs > 0L) {
                                        (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                    } else 0f

                                    Slider(
                                        value = sliderValue,
                                        onValueChange = { fraction ->
                                            refreshInteraction()
                                            if (durationMs > 0L) {
                                                val targetMs = (fraction * durationMs).toLong()
                                                currentPositionMs = targetMs
                                                player.seekTo(targetMs)
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(24.dp),
                                        colors = SliderDefaults.colors(
                                            thumbColor = NeonGreen,
                                            activeTrackColor = NeonGreen,
                                            inactiveTrackColor = Color(0x44FFFFFF)
                                        )
                                    )

                                    // Duración total real
                                    Text(
                                        text = if (durationMs > 0L) formatVideoTime(durationMs) else "--:--",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color.LightGray
                                    )

                                    // Selector de Aspect Ratio Inteligente (Auto 16:9 sin bordes / Fill / Fit / Zoom)
                                    IconButton(
                                        onClick = {
                                            refreshInteraction()
                                            aspectMode = when (aspectMode) {
                                                "AUTO" -> "FILL"
                                                "FILL" -> "FIT"
                                                "FIT" -> "ZOOM"
                                                else -> "AUTO"
                                            }
                                        },
                                        modifier = Modifier.width(44.dp).height(24.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AspectRatio,
                                                contentDescription = "Aspect Ratio",
                                                tint = if (aspectMode == "AUTO") NeonGreen else Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = when (aspectMode) {
                                                    "AUTO" -> if (currentVideoRatio < 1.05f) "MOV" else "16:9"
                                                    "FILL" -> "16:9"
                                                    "FIT" -> "ORIG"
                                                    else -> "ZOOM"
                                                },
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (aspectMode == "AUTO") NeonGreen else Color.White
                                            )
                                        }
                                    }

                                    // Botón Pantalla Completa
                                    IconButton(
                                        onClick = {
                                            refreshInteraction()
                                            onToggleFullscreen(true)
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Fullscreen,
                                            contentDescription = "Pantalla Completa",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val previewVideo = lastWatchedVideo ?: videoList.firstOrNull()
                        if (previewVideo != null) {
                            // Cartel interactivo del último video visto con botón Play e información completa
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.Black)
                                    .clickable { onSelectVideo(previewVideo, videoList) },
                                contentAlignment = Alignment.Center
                            ) {
                                VideoThumbnail(video = previewVideo, modifier = Modifier.fillMaxSize(), iconSize = 48.dp)

                                // Viñeta cinematográfica elegante
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(
                                                    Color(0x66000000),
                                                    Color(0x22000000),
                                                    Color(0xCC000000)
                                                )
                                            )
                                        )
                                )

                                // Etiqueta superior izquierda de Vista Previa
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xAA000000))
                                        .border(1.dp, Color(0x4400E676), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(NeonGreen)
                                        )
                                        Text(
                                            text = "VISTA PREVIA",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = NeonGreen,
                                            letterSpacing = 0.5.sp
                                        )
                                    }
                                }

                                // Botón central de Play Neón
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xB3000000))
                                        .border(1.5.dp, NeonGreen, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Reproducir Video",
                                        tint = NeonGreen,
                                        modifier = Modifier.size(36.dp)
                                    )
                                }

                                // Fila inferior con Título y Duración
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = previewVideo.title,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = previewVideo.channelOrSub,
                                            color = TextMuted,
                                            fontSize = 9.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Color(0xCC000000))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = previewVideo.durationText,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = NeonGreen
                                        )
                                    }
                                }
                            }
                        } else {
                            // Pantalla de espera limpia si aún no se ha cargado ningún video
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF080A10)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SmartDisplay,
                                    contentDescription = null,
                                    tint = Color(0x1FFFFFFF),
                                    modifier = Modifier.size(46.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Contenedor minimalista mientras se proyecta en pantalla completa
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "PROYECTANDO A PANTALLA COMPLETA",
                            color = NeonGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}


/**
 * Lista de Videos independiente (La lista a la izquierda)
 */
/**
 * Lista de Videos independiente (La lista a la izquierda) con pestañas VIDEOS y CARPETAS
 */

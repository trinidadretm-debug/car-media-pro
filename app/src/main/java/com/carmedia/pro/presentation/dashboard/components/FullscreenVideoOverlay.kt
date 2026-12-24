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
// Reproductor de video a pantalla completa (separado de VideoPlayerCard.kt).

@Composable
fun FullscreenVideoOverlay(
    player: ExoPlayer,
    nowPlaying: NowPlayingState? = null,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit = {},
    onPlayPrevious: () -> Unit = {}
) {
    var fullscreenPlayerView by remember { mutableStateOf<PlayerView?>(null) }
    var fullscreenShowOsd by remember { mutableStateOf(true) }
    var fullscreenLastInteraction by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var currentPositionMs by remember { mutableLongStateOf(player.currentPosition.coerceAtLeast(0L)) }
    var durationMs by remember { mutableLongStateOf(player.duration.coerceAtLeast(0L)) }

    var currentVideoRatio by remember {
        mutableFloatStateOf(
            if (player.videoSize.height > 0) {
                player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
            } else {
                1.777f
            }
        )
    }

    var aspectMode by remember { mutableStateOf("AUTO") }

    val effectiveResizeMode = when (aspectMode) {
        "FIT" -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        "FILL" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        "ZOOM" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        else -> {
            if (currentVideoRatio < 1.05f) {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
        }
    }

    fun refreshFsInteraction() {
        fullscreenLastInteraction = System.currentTimeMillis()
        if (!fullscreenShowOsd) fullscreenShowOsd = true
    }

    LaunchedEffect(fullscreenShowOsd, isPlaying) {
        if (fullscreenShowOsd && isPlaying) {
            while (true) {
                delay(500L)
                val idle = System.currentTimeMillis() - fullscreenLastInteraction
                if (idle >= 5000L) {
                    fullscreenShowOsd = false
                    break
                }
            }
        }
    }

    LaunchedEffect(isPlaying) {
        while (isPlaying) {
            currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            durationMs = player.duration.coerceAtLeast(0L)
            delay(250L)
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.height > 0) {
                    currentVideoRatio = videoSize.width.toFloat() / videoSize.height.toFloat()
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                durationMs = player.duration.coerceAtLeast(0L)
                currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                durationMs = player.duration.coerceAtLeast(0L)
                currentPositionMs = 0L
                if (player.videoSize.height > 0) {
                    currentVideoRatio = player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
                }
            }
        }
        player.addListener(listener)
        isPlaying = player.isPlaying
        durationMs = player.duration.coerceAtLeast(0L)
        currentPositionMs = player.currentPosition.coerceAtLeast(0L)
        if (player.videoSize.height > 0) {
            currentVideoRatio = player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
        }
        onDispose {
            player.removeListener(listener)
            fullscreenPlayerView = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .zIndex(9999f)
    ) {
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
                    fullscreenPlayerView = this
                }
            },
            update = { view ->
                if (view.player != player) {
                    view.player = player
                }
                view.resizeMode = effectiveResizeMode
            },
            modifier = Modifier.fillMaxSize()
        )

        // Capa de gestos táctiles: Doble tap sale de pantalla completa, Tap simple conmuta OSD
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            onDismiss()
                        },
                        onTap = {
                            fullscreenShowOsd = !fullscreenShowOsd
                            if (fullscreenShowOsd) refreshFsInteraction()
                        }
                    )
                }
        )

        // Botón superior de salir de pantalla completa
        androidx.compose.animation.AnimatedVisibility(
            visible = fullscreenShowOsd || !isPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(42.dp)
                    .background(Color(0x77000000), CircleShape)
            ) {
                Icon(
                    imageVector = Icons.Default.FullscreenExit,
                    contentDescription = "Salir de Pantalla Completa",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // Botón central de Play si está pausado
        if (!isPlaying) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .align(Alignment.Center)
                    .clip(CircleShape)
                    .background(NeonGreen.copy(alpha = 0.85f))
                    .clickable {
                        player.resumePlayback()
                        isPlaying = true
                        refreshFsInteraction()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play Video",
                    tint = Color.Black,
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        // Controles inferiores translúcidos con auto-ocultado tras 5s
        androidx.compose.animation.AnimatedVisibility(
            visible = fullscreenShowOsd || !isPlaying,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color(0x66000000),
                                Color(0x99000000)
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Video Anterior
                IconButton(
                    onClick = {
                        refreshFsInteraction()
                        onPlayPrevious()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Video Anterior",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                // Play / Pausa
                IconButton(
                    onClick = {
                        refreshFsInteraction()
                        if (player.isPlaying) {
                            player.pause()
                            isPlaying = false
                        } else {
                            player.resumePlayback()
                            isPlaying = true
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pausa",
                        tint = NeonGreen,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Video Siguiente
                IconButton(
                    onClick = {
                        refreshFsInteraction()
                        onPlayNext()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Video Siguiente",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Text(
                    text = formatVideoTime(currentPositionMs),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color.White
                )

                val sliderValue = if (durationMs > 0L) {
                    (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f

                Slider(
                    value = sliderValue,
                    onValueChange = { fraction ->
                        refreshFsInteraction()
                        if (durationMs > 0L) {
                            val targetMs = (fraction * durationMs).toLong()
                            currentPositionMs = targetMs
                            player.seekTo(targetMs)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                    colors = SliderDefaults.colors(
                        thumbColor = NeonGreen,
                        activeTrackColor = NeonGreen,
                        inactiveTrackColor = Color(0x44FFFFFF)
                    )
                )

                Text(
                    text = if (durationMs > 0L) formatVideoTime(durationMs) else "--:--",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color.LightGray
                )

                IconButton(
                    onClick = {
                        refreshFsInteraction()
                        aspectMode = when (aspectMode) {
                            "AUTO" -> "FILL"
                            "FILL" -> "FIT"
                            "FIT" -> "ZOOM"
                            else -> "AUTO"
                        }
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AspectRatio,
                            contentDescription = "Aspect Ratio",
                            tint = if (aspectMode == "AUTO") NeonGreen else Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = when (aspectMode) {
                                "AUTO" -> if (currentVideoRatio < 1.05f) "MÓVIL (ORIG)" else "16:9 AUTO"
                                "FILL" -> "16:9 LLENO"
                                "FIT" -> "ORIGINAL"
                                else -> "ZOOM"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (aspectMode == "AUTO") NeonGreen else Color.White
                        )
                    }
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.FullscreenExit,
                        contentDescription = "Salir",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

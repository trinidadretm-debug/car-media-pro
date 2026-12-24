package com.carmedia.pro.presentation.dashboard.components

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
@Composable
fun VideoPlayerCard(
    player: ExoPlayer,
    videoList: List<VideoItem>,
    activeSource: MediaSourceType,
    nowPlaying: NowPlayingState? = null,
    lastWatchedVideo: VideoItem? = null,
    onSelectVideo: (VideoItem, List<VideoItem>) -> Unit,
    onExploreVideos: () -> Unit,
    onPlayNext: () -> Unit = {},
    onPlayPrevious: () -> Unit = {},
    isFullscreen: Boolean = false,
    onToggleFullscreen: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxHeight()
            .border(1.5.dp, NeonGreenBorder, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            VideoViewportCard(
                player = player,
                activeSource = activeSource,
                nowPlaying = nowPlaying,
                videoList = videoList,
                lastWatchedVideo = lastWatchedVideo,
                onSelectVideo = onSelectVideo,
                onExploreVideos = onExploreVideos,
                onPlayNext = onPlayNext,
                onPlayPrevious = onPlayPrevious,
                isFullscreen = isFullscreen,
                onToggleFullscreen = onToggleFullscreen,
                modifier = Modifier.weight(1.5f)
            )

            VideoPlaylistCard(
                videoList = videoList,
                selectedVideoId = lastWatchedVideo?.id ?: "",
                currentPlayingTitle = nowPlaying?.title ?: "",
                onSelectVideo = onSelectVideo,
                onExploreVideos = onExploreVideos,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Superposición 100% Pantalla Completa Edge-to-Edge nativa de Jetpack Compose.
 * Se renderiza en la ventana principal de la Actividad, cubriendo de forma hermética
 * todos los bordes, barras y módulos del tablero sin depender de Diálogos flotantes del sistema.
 */
@OptIn(UnstableApi::class)
internal fun formatVideoTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
}

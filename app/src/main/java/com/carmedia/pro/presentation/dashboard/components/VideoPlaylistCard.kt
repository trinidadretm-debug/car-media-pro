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
// Lista de videos: pestañas, carpetas y filas (separado de VideoPlayerCard.kt).

@Composable
fun VideoPlaylistCard(
    videoList: List<VideoItem>,
    selectedVideoId: String = "",
    currentPlayingTitle: String = "",
    onSelectVideo: (VideoItem, List<VideoItem>) -> Unit,
    onExploreVideos: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubtab by rememberPersistedString("video_subtab", "VIDEOS")
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var selectedFolder by rememberPersistedNullableString("video_folder")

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
            val foldersCount = remember(videoList) { videoList.map { getVideoFolder(it) }.distinct().size }
            val videoViews = listOf(
                ViewOption("VIDEOS", "Videos", Icons.Default.Movie, videoList.size),
                ViewOption("CARPETAS", "Carpetas", Icons.Default.Folder, foldersCount)
            )

            // Cabecera: título + selector de vista (botón grande para la pantalla del coche) + acciones
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "VIDEOS",
                    color = Color(0xFF69F0AE),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )

                ViewSelectorButton(
                    options = videoViews,
                    selectedKey = selectedSubtab,
                    onSelect = {
                        selectedSubtab = it
                        selectedFolder = null
                    },
                    accent = NeonGreen,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = {
                        showSearchBar = !showSearchBar
                        if (!showSearchBar) searchQuery = ""
                    },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Buscar",
                        tint = if (showSearchBar) NeonGreen else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onExploreVideos,
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "Cargar Video USB",
                        tint = NeonGreen,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            if (showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar video o carpeta...", fontSize = 10.sp, color = TextMuted) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonGreen,
                        unfocusedBorderColor = NeonGreenBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            if (videoList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x0AFFFFFF))
                        .clickable { onExploreVideos() },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Usb,
                            contentDescription = null,
                            tint = NeonGreen,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Sin videos en lista",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = "Toque para cargar desde USB",
                            fontSize = 9.sp,
                            color = TextMuted
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    when (selectedSubtab) {
                        "VIDEOS" -> {
                            val displayedVideos = remember(videoList, searchQuery) {
                                if (searchQuery.isBlank()) videoList
                                else videoList.filter {
                                    it.title.contains(searchQuery, true) ||
                                            it.channelOrSub.contains(searchQuery, true)
                                }
                            }

                            if (displayedVideos.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Sin resultados para \"$searchQuery\"",
                                        fontSize = 10.sp,
                                        color = TextMuted
                                    )
                                }
                            } else {
                                val videoListState = androidx.compose.foundation.lazy.rememberLazyListState()
                                LaunchedEffect(currentPlayingTitle, selectedVideoId, displayedVideos) {
                                    val idx = displayedVideos.indexOfFirst {
                                        it.title == currentPlayingTitle || it.id == selectedVideoId
                                    }
                                    if (idx >= 0) {
                                        com.carmedia.pro.core.util.centerOnItem(videoListState, idx)
                                    }
                                }

                                LazyColumn(
                                    state = videoListState,
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    items(items = displayedVideos, key = { it.id }) { video ->
                                        val isSelected = (selectedVideoId.isNotEmpty() && selectedVideoId == video.id) ||
                                                (currentPlayingTitle.isNotEmpty() && currentPlayingTitle == video.title)
                                        VideoPlaylistRow(
                                            video = video,
                                            isSelected = isSelected,
                                            onClick = { onSelectVideo(video, displayedVideos) }
                                        )
                                    }
                                }
                            }
                        }

                        "CARPETAS" -> {
                            if (selectedFolder == null) {
                                val folders = remember(videoList, searchQuery) {
                                    videoList.groupBy { getVideoFolder(it) }
                                        .filter { (folder, _) -> searchQuery.isBlank() || folder.contains(searchQuery, true) }
                                        .toList()
                                        .sortedBy { it.first.lowercase() }
                                }

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    items(items = folders, key = { it.first }) { (folder, folderVids) ->
                                        GroupItemRow(
                                            title = folder,
                                            subtitle = "${folderVids.size} video${if (folderVids.size > 1) "s" else ""}",
                                            icon = Icons.Default.Folder,
                                            accent = NeonGreen,
                                            onClick = { selectedFolder = folder }
                                        )
                                    }
                                }
                            } else {
                                val folderVideos = remember(videoList, selectedFolder, searchQuery) {
                                    videoList.filter {
                                        getVideoFolder(it).equals(selectedFolder, ignoreCase = true) &&
                                                (searchQuery.isBlank() || it.title.contains(searchQuery, true))
                                    }
                                }

                                Column(modifier = Modifier.fillMaxSize()) {
                                    DrilldownHeader(
                                        label = "Carpeta",
                                        title = selectedFolder ?: "",
                                        countText = "${folderVideos.size} video${if (folderVideos.size != 1) "s" else ""}",
                                        onBack = { selectedFolder = null },
                                        onPlayAll = if (folderVideos.isNotEmpty()) {
                                            { onSelectVideo(folderVideos.first(), folderVideos) }
                                        } else null,
                                        accent = NeonGreen
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    val folderVideoListState = androidx.compose.foundation.lazy.rememberLazyListState()
                                    LaunchedEffect(currentPlayingTitle, selectedVideoId, folderVideos) {
                                        val idx = folderVideos.indexOfFirst {
                                            it.title == currentPlayingTitle || it.id == selectedVideoId
                                        }
                                        if (idx >= 0) {
                                            com.carmedia.pro.core.util.centerOnItem(folderVideoListState, idx)
                                        }
                                    }

                                    LazyColumn(
                                        state = folderVideoListState,
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        items(items = folderVideos, key = { it.id }) { video ->
                                            val isSelected = (selectedVideoId.isNotEmpty() && selectedVideoId == video.id) ||
                                                    (currentPlayingTitle.isNotEmpty() && currentPlayingTitle == video.title)
                                            VideoPlaylistRow(
                                                video = video,
                                                isSelected = isSelected,
                                                onClick = { onSelectVideo(video, folderVideos) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            OutlinedButton(
                onClick = onExploreVideos,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(30.dp),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, NeonGreenBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonGreen)
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "EXPLORAR VIDEOS / USB",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
            }
        }
    }
}

@Composable
fun VideoPlaylistRow(
    video: VideoItem,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) Color(0x2600E676) else Color(0x0AFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 80.dp, height = 46.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            VideoThumbnail(video = video, modifier = Modifier.fillMaxSize(), iconSize = 24.dp)
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                color = if (isSelected) NeonGreen else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = video.channelOrSub,
                fontSize = 12.sp,
                color = TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Text(
            text = video.durationText,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = TextMuted
        )
    }
}

fun getVideoFolder(video: VideoItem): String {
    return try {
        if (video.channelOrSub.isNotBlank() &&
            video.channelOrSub != "General" &&
            video.channelOrSub != "USB / Almacenamiento" &&
            video.channelOrSub != "YouTube / Online" &&
            video.channelOrSub != "USB / Local") {
            video.channelOrSub
        } else if (video.videoUri.startsWith("file://") || video.videoUri.startsWith("/")) {
            val path = android.net.Uri.parse(video.videoUri).path ?: ""
            val file = java.io.File(path)
            file.parentFile?.name ?: "Videos"
        } else {
            val path = android.net.Uri.parse(video.videoUri).path ?: ""
            val segments = path.split("/").filter { it.isNotEmpty() }
            if (segments.size >= 2) {
                segments[segments.size - 2]
            } else {
                video.channelOrSub.ifBlank { "Videos" }
            }
        }
    } catch (e: Exception) {
        video.channelOrSub.ifBlank { "Videos" }
    }
}

/**
 * Componente combinado (Cuadro de Video + Lista de Videos) para el modo TODO
 */

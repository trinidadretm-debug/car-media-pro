package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.carmedia.pro.core.theme.*
import com.carmedia.pro.data.model.Song

@Composable
fun MusicMp3Card(
    songs: List<Song>,
    currentPlayingTitle: String,
    onSelectSong: (Song, List<Song>) -> Unit,
    onExploreMusic: () -> Unit,
    onToggleFavorite: (Song) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedSubtab by rememberPersistedString("music_subtab", "CANCIONES")
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }

    // Drilldown states para Artistas, Álbumes y Carpetas
    var selectedArtist by rememberPersistedNullableString("music_artist")
    var selectedAlbum by rememberPersistedNullableString("music_album")
    var selectedFolder by rememberPersistedNullableString("music_folder")

    Card(
        modifier = modifier
            .fillMaxHeight()
            .border(1.5.dp, NeonCyanBorder, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
        ) {
            // Cantidades por vista
            val favCount = remember(songs) { songs.count { it.isFavorite } }
            val artistsCount = remember(songs) { songs.map { it.artist.trim().ifEmpty { "Desconocido" } }.distinct().size }
            val albumsCount = remember(songs) { songs.map { it.album.trim().ifEmpty { "Desconocido" } }.distinct().size }
            val foldersCount = remember(songs) { songs.map { getSongFolder(it) }.distinct().size }

            val views = listOf(
                ViewOption("CANCIONES", "Canciones", Icons.Default.MusicNote, songs.size),
                ViewOption("★ FAVORITOS", "Favoritos", Icons.Default.Star, favCount, accent = StarYellow),
                ViewOption("ARTISTAS", "Artistas", Icons.Default.Person, artistsCount),
                ViewOption("ÁLBUMES", "Álbumes", Icons.Default.Album, albumsCount),
                ViewOption("CARPETAS", "Carpetas", Icons.Default.Folder, foldersCount)
            )

            // Cabecera: título + selector de vista (un solo botón grande, fácil de tocar en el coche) + acciones
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "MÚSICA MP3",
                    color = NeonCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    maxLines = 1
                )

                ViewSelectorButton(
                    options = views,
                    selectedKey = selectedSubtab,
                    onSelect = {
                        selectedSubtab = it
                        selectedArtist = null
                        selectedAlbum = null
                        selectedFolder = null
                    },
                    accent = NeonCyan,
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
                        tint = if (showSearchBar) NeonCyan else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = onExploreMusic,
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = "Explorar",
                        tint = TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Search bar if expanded
            if (showSearchBar) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar canción, artista o álbum...", fontSize = 13.sp, color = TextMuted) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = NeonCyanBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            // Main Content depending on Subtab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedSubtab) {
                    "CANCIONES" -> {
                        val displayedSongs = remember(songs, searchQuery) {
                            if (searchQuery.isBlank()) songs
                            else songs.filter {
                                it.title.contains(searchQuery, true) ||
                                        it.artist.contains(searchQuery, true) ||
                                        it.album.contains(searchQuery, true)
                            }
                        }

                        if (displayedSongs.isEmpty()) {
                            if (searchQuery.isNotBlank()) {
                                EmptyMusicState(
                                    icon = Icons.Default.SearchOff,
                                    title = "Sin resultados para \"$searchQuery\"",
                                    subtitle = "Intenta con otro término de búsqueda",
                                    actionText = "LIMPIAR BÚSQUEDA",
                                    onAction = { searchQuery = "" }
                                )
                            } else {
                                EmptyMusicState(
                                    icon = Icons.Default.MusicNote,
                                    title = "Sin canciones cargadas",
                                    subtitle = "Explora o importa canciones desde el almacenamiento o USB",
                                    actionText = "EXPLORAR MÚSICA / USB",
                                    onAction = onExploreMusic
                                )
                            }
                        } else {
                            val songsListState = androidx.compose.foundation.lazy.rememberLazyListState()
                            LaunchedEffect(currentPlayingTitle, displayedSongs) {
                                val idx = displayedSongs.indexOfFirst { it.title == currentPlayingTitle }
                                if (idx >= 0) {
                                    com.carmedia.pro.core.util.centerOnItem(songsListState, idx)
                                }
                            }

                            LazyColumn(
                                state = songsListState,
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = displayedSongs,
                                    key = { it.id.ifEmpty { "song_${it.audioUri.hashCode()}" } }
                                ) { song ->
                                    SongItemRow(
                                        song = song,
                                        isCurrentPlaying = currentPlayingTitle == song.title,
                                        onClick = { onSelectSong(song, displayedSongs) },
                                        onToggleFavorite = onToggleFavorite
                                    )
                                }
                            }
                        }
                    }

                    "★ FAVORITOS" -> {
                        val favoriteSongs = remember(songs, searchQuery) {
                            songs.filter { song ->
                                song.isFavorite && (searchQuery.isBlank() ||
                                        song.title.contains(searchQuery, true) ||
                                        song.artist.contains(searchQuery, true))
                            }
                        }

                        if (favoriteSongs.isEmpty()) {
                            EmptyMusicState(
                                icon = Icons.Default.Star,
                                title = "Sin favoritos guardados",
                                subtitle = "Toca la estrella ★ en cualquier canción para guardarla aquí",
                                iconTint = StarYellow,
                                actionText = if (songs.isNotEmpty()) "VER TODAS LAS CANCIONES (${songs.size})" else null,
                                onAction = { selectedSubtab = "CANCIONES" }
                            )
                        } else {
                            val favListState = androidx.compose.foundation.lazy.rememberLazyListState()
                            LaunchedEffect(currentPlayingTitle, favoriteSongs) {
                                val idx = favoriteSongs.indexOfFirst { it.title == currentPlayingTitle }
                                if (idx >= 0) {
                                    com.carmedia.pro.core.util.centerOnItem(favListState, idx)
                                }
                            }

                            LazyColumn(
                                state = favListState,
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(
                                    items = favoriteSongs,
                                    key = { it.id.ifEmpty { "song_${it.audioUri.hashCode()}" } }
                                ) { song ->
                                    SongItemRow(
                                        song = song,
                                        isCurrentPlaying = currentPlayingTitle == song.title,
                                        onClick = { onSelectSong(song, favoriteSongs) },
                                        onToggleFavorite = onToggleFavorite
                                    )
                                }
                            }
                        }
                    }

                    "ARTISTAS" -> {
                        if (selectedArtist == null) {
                            val artists = remember(songs, searchQuery) {
                                songs.groupBy { it.artist.trim().ifEmpty { "Desconocido" } }
                                    .filter { (artist, _) -> searchQuery.isBlank() || artist.contains(searchQuery, true) }
                                    .toList()
                                    .sortedBy { it.first.lowercase() }
                            }

                            if (artists.isEmpty()) {
                                EmptyMusicState(
                                    icon = Icons.Default.Person,
                                    title = "Sin artistas",
                                    subtitle = "No se encontraron canciones agrupadas por artista",
                                    actionText = if (songs.isNotEmpty()) "VER TODAS LAS CANCIONES (${songs.size})" else null,
                                    onAction = { selectedSubtab = "CANCIONES" }
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(
                                        items = artists,
                                        key = { it.first.ifEmpty { "art_${it.hashCode()}" } }
                                    ) { (artist, artistSongs) ->
                                        // Foto del artista (internet); mientras tanto o si no hay, la carátula de una de sus canciones
                                        val context = androidx.compose.ui.platform.LocalContext.current
                                        val fallbackArt = remember(artistSongs) {
                                            artistSongs.firstOrNull { !it.albumArtUri.isNullOrEmpty() }?.albumArtUri
                                        }
                                        val artistPhoto by produceState(
                                            initialValue = com.carmedia.pro.core.media.ArtistPhotoProvider.cached(context, artist),
                                            artist
                                        ) {
                                            if (value == null) {
                                                value = com.carmedia.pro.core.media.ArtistPhotoProvider.photoUrl(context.applicationContext, artist)
                                            }
                                        }
                                        GroupItemRow(
                                            title = artist,
                                            subtitle = "${artistSongs.size} canción${if (artistSongs.size > 1) "es" else ""}",
                                            icon = Icons.Default.Person,
                                            thumbUri = artistPhoto ?: fallbackArt,
                                            circleThumb = true,
                                            onClick = { selectedArtist = artist }
                                        )
                                    }
                                }
                            }
                        } else {
                            val artistSongs = remember(songs, selectedArtist, searchQuery) {
                                songs.filter {
                                    it.artist.equals(selectedArtist, ignoreCase = true) &&
                                            (searchQuery.isBlank() || it.title.contains(searchQuery, true))
                                }
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                DrilldownHeader(
                                    label = "Artista",
                                    title = selectedArtist ?: "",
                                    countText = "${artistSongs.size} canciones",
                                    onBack = { selectedArtist = null },
                                    onPlayAll = { if (artistSongs.isNotEmpty()) onSelectSong(artistSongs.first(), artistSongs) }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val artistSongsListState = androidx.compose.foundation.lazy.rememberLazyListState()
                                LaunchedEffect(currentPlayingTitle, artistSongs) {
                                    val idx = artistSongs.indexOfFirst { it.title == currentPlayingTitle }
                                    if (idx >= 0) {
                                        com.carmedia.pro.core.util.centerOnItem(artistSongsListState, idx)
                                    }
                                }
                                LazyColumn(
                                    state = artistSongsListState,
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(
                                        items = artistSongs,
                                        key = { it.id.ifEmpty { "song_${it.audioUri.hashCode()}" } }
                                    ) { song ->
                                        SongItemRow(
                                            song = song,
                                            isCurrentPlaying = currentPlayingTitle == song.title,
                                            onClick = { onSelectSong(song, artistSongs) },
                                            onToggleFavorite = onToggleFavorite
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "ÁLBUMES" -> {
                        if (selectedAlbum == null) {
                            val albums = remember(songs, searchQuery) {
                                songs.groupBy { it.album.trim().ifEmpty { "Desconocido" } }
                                    .filter { (album, _) -> searchQuery.isBlank() || album.contains(searchQuery, true) }
                                    .toList()
                                    .sortedBy { it.first.lowercase() }
                            }

                            if (albums.isEmpty()) {
                                EmptyMusicState(
                                    icon = Icons.Default.Album,
                                    title = "Sin álbumes",
                                    subtitle = "No se encontraron canciones agrupadas por álbum",
                                    actionText = if (songs.isNotEmpty()) "VER TODAS LAS CANCIONES (${songs.size})" else null,
                                    onAction = { selectedSubtab = "CANCIONES" }
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(
                                        items = albums,
                                        key = { it.first.ifEmpty { "alb_${it.hashCode()}" } }
                                    ) { (album, albumSongs) ->
                                        val firstArtist = albumSongs.firstOrNull()?.artist ?: ""
                                        val art = albumSongs.firstOrNull { !it.albumArtUri.isNullOrEmpty() }?.albumArtUri
                                        GroupItemRow(
                                            title = album,
                                            subtitle = "$firstArtist • ${albumSongs.size} canción${if (albumSongs.size > 1) "es" else ""}",
                                            icon = Icons.Default.Album,
                                            thumbUri = art,
                                            onClick = { selectedAlbum = album }
                                        )
                                    }
                                }
                            }
                        } else {
                            val albumSongs = remember(songs, selectedAlbum, searchQuery) {
                                songs.filter {
                                    it.album.equals(selectedAlbum, ignoreCase = true) &&
                                            (searchQuery.isBlank() || it.title.contains(searchQuery, true))
                                }
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                DrilldownHeader(
                                    label = "Álbum",
                                    title = selectedAlbum ?: "",
                                    countText = "${albumSongs.size} canciones",
                                    onBack = { selectedAlbum = null },
                                    onPlayAll = { if (albumSongs.isNotEmpty()) onSelectSong(albumSongs.first(), albumSongs) }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val albumSongsListState = androidx.compose.foundation.lazy.rememberLazyListState()
                                LaunchedEffect(currentPlayingTitle, albumSongs) {
                                    val idx = albumSongs.indexOfFirst { it.title == currentPlayingTitle }
                                    if (idx >= 0) {
                                        com.carmedia.pro.core.util.centerOnItem(albumSongsListState, idx)
                                    }
                                }
                                LazyColumn(
                                    state = albumSongsListState,
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(
                                        items = albumSongs,
                                        key = { it.id.ifEmpty { "song_${it.audioUri.hashCode()}" } }
                                    ) { song ->
                                        SongItemRow(
                                            song = song,
                                            isCurrentPlaying = currentPlayingTitle == song.title,
                                            onClick = { onSelectSong(song, albumSongs) },
                                            onToggleFavorite = onToggleFavorite
                                        )
                                    }
                                }
                            }
                        }
                    }

                    "CARPETAS" -> {
                        if (selectedFolder == null) {
                            val folders = remember(songs, searchQuery) {
                                songs.groupBy { getSongFolder(it) }
                                    .filter { (folder, _) -> searchQuery.isBlank() || folder.contains(searchQuery, true) }
                                    .toList()
                                    .sortedBy { it.first.lowercase() }
                            }

                            if (folders.isEmpty()) {
                                EmptyMusicState(
                                    icon = Icons.Default.Folder,
                                    title = "Sin carpetas",
                                    subtitle = "Carga carpetas o explora una memoria USB",
                                    actionText = if (songs.isNotEmpty()) "VER TODAS LAS CANCIONES (${songs.size})" else null,
                                    onAction = { selectedSubtab = "CANCIONES" }
                                )
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(
                                        items = folders,
                                        key = { it.first.ifEmpty { "fol_${it.hashCode()}" } }
                                    ) { (folder, folderSongs) ->
                                        GroupItemRow(
                                            title = folder,
                                            subtitle = "${folderSongs.size} canción${if (folderSongs.size > 1) "es" else ""}",
                                            icon = Icons.Default.Folder,
                                            onClick = { selectedFolder = folder }
                                        )
                                    }
                                }
                            }
                        } else {
                            val folderSongs = remember(songs, selectedFolder, searchQuery) {
                                songs.filter {
                                    getSongFolder(it).equals(selectedFolder, ignoreCase = true) &&
                                            (searchQuery.isBlank() || it.title.contains(searchQuery, true))
                                }
                            }

                            Column(modifier = Modifier.fillMaxSize()) {
                                DrilldownHeader(
                                    label = "Carpeta",
                                    title = selectedFolder ?: "",
                                    countText = "${folderSongs.size} canciones",
                                    onBack = { selectedFolder = null },
                                    onPlayAll = { if (folderSongs.isNotEmpty()) onSelectSong(folderSongs.first(), folderSongs) }
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                val folderSongsListState = androidx.compose.foundation.lazy.rememberLazyListState()
                                LaunchedEffect(currentPlayingTitle, folderSongs) {
                                    val idx = folderSongs.indexOfFirst { it.title == currentPlayingTitle }
                                    if (idx >= 0) {
                                        com.carmedia.pro.core.util.centerOnItem(folderSongsListState, idx)
                                    }
                                }
                                LazyColumn(
                                    state = folderSongsListState,
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    items(
                                        items = folderSongs,
                                        key = { it.id.ifEmpty { "song_${it.audioUri.hashCode()}" } }
                                    ) { song ->
                                        SongItemRow(
                                            song = song,
                                            isCurrentPlaying = currentPlayingTitle == song.title,
                                            onClick = { onSelectSong(song, folderSongs) },
                                            onToggleFavorite = onToggleFavorite
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Bottom Explore / USB Button
            OutlinedButton(
                onClick = onExploreMusic,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, NeonCyanBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan)
            ) {
                Icon(
                    imageVector = Icons.Default.MusicNote,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "EXPLORAR MÚSICA / USB",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Composable
fun SongItemRow(
    song: Song,
    isCurrentPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: (Song) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isCurrentPlaying) Color(0x2600B0FF) else Color(0x0AFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Album Thumb
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF11131C)),
                contentAlignment = Alignment.Center
            ) {
                if (!song.albumArtUri.isNullOrEmpty()) {
                    AsyncImage(
                        model = song.albumArtUri,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isCurrentPlaying) NeonCyan else TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${song.artist} • ${song.album}",
                    fontSize = 13.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = formatSeconds(song.durationSeconds),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = TextMuted
            )

            IconButton(
                onClick = { onToggleFavorite(song) },
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (song.isFavorite) Icons.Default.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Favorito",
                    tint = if (song.isFavorite) StarYellow else TextMuted,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun GroupItemRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    thumbUri: String? = null,
    circleThumb: Boolean = false,
    accent: Color = NeonCyan,
    onClick: () -> Unit
) {
    // Tamaños pensados para la pantalla del coche: fila alta, ícono/foto grande y nombre legible
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x0AFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(if (circleThumb) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(8.dp))
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                if (!thumbUri.isNullOrEmpty()) {
                    AsyncImage(
                        model = thumbUri,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 13.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(26.dp)
        )
    }
}

@Composable
fun DrilldownHeader(
    label: String,
    title: String,
    countText: String,
    onBack: () -> Unit,
    onPlayAll: (() -> Unit)? = null,
    accent: Color = NeonCyan
) {
    // Cabecera de una carpeta/artista/álbum abierto: botón Volver y Reproducir grandes para tocarlos en el coche
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.12f))
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Volver",
                tint = accent,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$label • $countText",
                    fontSize = 12.sp,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onPlayAll != null) {
            Surface(
                modifier = Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPlayAll() },
                color = accent.copy(alpha = 0.2f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Reproducir todo",
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "REPRODUCIR",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyMusicState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color = NeonCyan.copy(alpha = 0.6f),
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                fontSize = 10.sp,
                color = TextMuted,
                textAlign = TextAlign.Center
            )
            if (actionText != null && onAction != null) {
                Spacer(modifier = Modifier.height(2.dp))
                OutlinedButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonCyan),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text(
                        text = actionText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

fun getSongFolder(song: Song): String {
    return try {
        if (song.audioUri.startsWith("file://") || song.audioUri.startsWith("/")) {
            val path = android.net.Uri.parse(song.audioUri).path ?: ""
            val file = java.io.File(path)
            file.parentFile?.name ?: song.genre.ifEmpty { "Música" }
        } else {
            val path = android.net.Uri.parse(song.audioUri).path ?: ""
            val segments = path.split("/").filter { it.isNotEmpty() }
            if (segments.size >= 2) {
                segments[segments.size - 2]
            } else {
                song.album.ifEmpty { song.genre.ifEmpty { "Música Local" } }
            }
        }
    } catch (e: Exception) {
        song.genre.ifEmpty { "Música Local" }
    }
}

fun formatSeconds(seconds: Int): String {
    val m = seconds / 60
    val s = seconds % 60
    return "%02d:%02d".format(m, s)
}


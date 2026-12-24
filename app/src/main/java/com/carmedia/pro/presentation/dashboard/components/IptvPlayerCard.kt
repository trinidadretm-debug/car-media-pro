package com.carmedia.pro.presentation.dashboard.components

import com.carmedia.pro.core.playback.togglePlayback
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.carmedia.pro.core.epg.EpgManager
import com.carmedia.pro.core.playback.MediaSourceType
import com.carmedia.pro.core.theme.*
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.presentation.iptv.IptvOrange
import com.carmedia.pro.presentation.iptv.IptvOrangeBorder
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    player: ExoPlayer,
    channels: List<IptvChannel>,
    currentChannel: IptvChannel? = null,
    activeSource: MediaSourceType,
    onSelectChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (IptvChannel) -> Unit,
    onOpenAddM3u: () -> Unit,
    onVisibleChannelsChange: (List<IptvChannel>) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val selectedChannel = currentChannel ?: channels.firstOrNull()
    var isPlaying by remember { mutableStateOf(player.isPlaying && activeSource == MediaSourceType.TV) }

    // Altura real del video (antes la barra mostraba siempre "HD 720p")
    var currentVideoHeight by remember { mutableStateOf(0) }

    // Proporción de aspecto del stream actual (ancho / alto)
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
            // Canales 4:3 se adaptan a 16:9 panorámico (FILL) sin recortar ni dejar barras laterales. Transmisiones verticales quedan en su proporción natural (FIT).
            if (currentVideoRatio < 1.05f) {
                AspectRatioFrameLayout.RESIZE_MODE_FIT
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_FILL
            }
        }
    }

    // Control de visibilidad translúcida con auto-ocultado tras 5 segundos de inactividad
    var showOverlay by remember { mutableStateOf(true) }
    var isPinned by remember { mutableStateOf(false) }
    var isInteracting by remember { mutableStateOf(false) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }

    fun refreshInteraction() {
        lastInteractionTime = System.currentTimeMillis()
    }

    // Filtros de búsqueda y categorías
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by rememberPersistedString("tv_category", "TODOS")
    var onlyFavorites by rememberPersistedBoolean("tv_only_favorites", false)

    // Sincronización del estado de reproducción
    DisposableEffect(player, activeSource) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                if (videoSize.height > 0) {
                    currentVideoRatio = videoSize.width.toFloat() / videoSize.height.toFloat()
                }
                currentVideoHeight = videoSize.height
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                if (activeSource == MediaSourceType.TV) {
                    isPlaying = playing
                }
            }
        }
        player.addListener(listener)
        if (player.videoSize.height > 0) {
            currentVideoRatio = player.videoSize.width.toFloat() / player.videoSize.height.toFloat()
        }
        currentVideoHeight = player.videoSize.height
        onDispose {
            player.removeListener(listener)
        }
    }

    // Auto-ocultado estable: Solo cuenta 5 segundos si el overlay está visible, no está anclado y no hay toques activos
    // y hay un canal puesto (sin canal, ocultar la lista dejaba la pantalla negra)
    LaunchedEffect(showOverlay, isPinned, isInteracting, currentChannel != null) {
        if (showOverlay && !isPinned && !isInteracting && currentChannel != null) {
            while (true) {
                delay(300L)
                if (!isPinned && !isInteracting) {
                    val idle = System.currentTimeMillis() - lastInteractionTime
                    if (idle >= 5000L) {
                        showOverlay = false
                        break
                    }
                }
            }
        }
    }

    // Categorías (países) presentes en la lista con su cantidad de canales, calculadas fuera del hilo principal
    // (~10.000 canales). Favoritos ya no es una categoría: es un botón aparte que se combina con el país elegido.
    // Los conteos salen de la misma lista que se muestra (sin duplicados país + nombre) y, con Favoritos activado,
    // cuentan solo los favoritos: antes "España (163)" con Favoritos encendido mostraba la lista vacía.
    // Con Favoritos se ocultan los países sin favoritos, salvo el elegido (que se ve con 0 para que se entienda).
    val categories by produceState(initialValue = listOf("TODOS" to channels.size), channels, onlyFavorites, selectedCategory) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val unique = channels
                .distinctBy { it.groupTitle.trim().lowercase() + "|" + it.name.trim().lowercase() }
            val shown = if (onlyFavorites) unique.filter { it.isFavorite } else unique
            val counts = shown.map { it.groupTitle.trim() }
                .filter { it.isNotEmpty() && it != "General" }
                .groupingBy { it }.eachCount()
                .toMutableMap()
            if (selectedCategory != "TODOS" && counts.keys.none { it.equals(selectedCategory, ignoreCase = true) }) {
                counts[selectedCategory] = 0
            }
            // Primero los países preferidos, en este orden; el resto, alfabético
            val preferred = listOf("República Dominicana", "Colombia", "Argentina", "México", "España")
            val rank = { name: String ->
                preferred.indexOfFirst { it.equals(name, ignoreCase = true) }.let { if (it < 0) preferred.size else it }
            }
            listOf("TODOS" to shown.size) + counts.toList().sortedWith(
                compareBy<Pair<String, Int>>({ rank(it.first) }, { it.first.lowercase() })
            )
        }
    }

    // Filtrado de canales: espera 250 ms tras la última tecla y filtra en segundo plano
    val filteredChannels by produceState(initialValue = channels, channels, searchQuery, selectedCategory, onlyFavorites) {
        if (searchQuery.isNotBlank()) delay(250L)
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        channels.filter { ch ->
            val matchesCategory = (selectedCategory == "TODOS" ||
                ch.groupTitle.equals(selectedCategory, ignoreCase = true)) &&
                (!onlyFavorites || ch.isFavorite)
            val matchesSearch = searchQuery.isBlank() ||
                    ch.name.contains(searchQuery, ignoreCase = true) ||
                    ch.groupTitle.contains(searchQuery, ignoreCase = true)
            matchesCategory && matchesSearch
        // Mismo nombre en otro país es otro canal: se deduplica por país + nombre
        }.distinctBy { it.groupTitle.trim().lowercase() + "|" + it.name.trim().lowercase() }
        }
    }

    // Siguiente/anterior recorre esta misma lista filtrada
    LaunchedEffect(filteredChannels) { onVisibleChannelsChange(filteredChannels) }

    // Contenedor principal
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. CAPA DE VIDEO EN VIVO O ESPERA
        Box(
            modifier = Modifier.fillMaxSize()
        ) {
            if (activeSource == MediaSourceType.TV && player.currentMediaItem != null) {
                AndroidView(
                    factory = { ctx ->
                        (android.view.LayoutInflater.from(ctx).inflate(
                            com.carmedia.pro.R.layout.view_car_video_player,
                            null
                        ) as PlayerView).apply {
                            this.player = player
                            useController = false
                            this.resizeMode = effectiveResizeMode
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    },
                    update = { playerView ->
                        if (playerView.player != player) {
                            playerView.player = player
                        }
                        playerView.resizeMode = effectiveResizeMode
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                // Pantalla de espera interactiva de TV
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF0A0D14)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(80.dp)
                                .clip(CircleShape)
                                .background(Color(0x22FF5722))
                                .border(1.5.dp, IptvOrange, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LiveTv,
                                contentDescription = null,
                                tint = IptvOrange,
                                modifier = Modifier.size(42.dp)
                            )
                        }

                        Text(
                            text = "CAR MEDIA IPTV PLAYER",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )

                        Text(
                            text = "Toque la pantalla para seleccionar un canal de la lista",
                            fontSize = 13.sp,
                            color = TextMuted
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (channels.isNotEmpty()) {
                                Button(
                                    onClick = {
                                        val first = channels.first()
                                        onSelectChannel(first)
                                        refreshInteraction()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = IptvOrange),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("REPRODUCIR PRIMER CANAL", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = onOpenAddM3u,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = IptvOrange),
                                border = BorderStroke(1.dp, IptvOrangeBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(imageVector = Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("AGREGAR LISTA M3U", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // 2. RECEPTOR DE TOQUE TRANSPARENTE EN TODA LA PANTALLA (Sobre el video)
        // Permite abrir el OSD si está cerrado, o cerrarlo inmediatamente tocando fuera del OSD si está abierto
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    showOverlay = !showOverlay
                    if (showOverlay) {
                        refreshInteraction()
                    }
                }
        )

        // 3. LISTA DE CANALES TRANSLÚCIDA A LA IZQUIERDA
        AnimatedVisibility(
            visible = showOverlay,
            enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut(),
            modifier = Modifier.align(Alignment.CenterStart)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(360.dp)
                    .padding(start = 8.dp, top = 8.dp, bottom = 80.dp)
                    .border(1.dp, Color(0x55FF5722), RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        refreshInteraction()
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                isInteracting = event.changes.any { it.pressed }
                                refreshInteraction()
                            }
                        }
                    },
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xDC0D1117) // Translúcido
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                ) {
                    // Cabecera de la lista
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LiveTv,
                                contentDescription = null,
                                tint = IptvOrange,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "CANALES IPTV",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Surface(
                                color = Color(0x33FF5722),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = "${filteredChannels.size}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = IptvOrange,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Botón de anclaje (Pin) para evitar que se oculte si el usuario navega
                            IconButton(
                                onClick = {
                                    isPinned = !isPinned
                                    refreshInteraction()
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPinned) Icons.Default.PushPin else Icons.Default.OutlinedFlag,
                                    contentDescription = "Fijar menú",
                                    tint = if (isPinned) IptvOrange else TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            IconButton(
                                onClick = onOpenAddM3u,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircleOutline,
                                    contentDescription = "Agregar M3U",
                                    tint = IptvOrange,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { showOverlay = false },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar menú",
                                    tint = TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Buscador de canales
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = {
                            searchQuery = it
                            refreshInteraction()
                        },
                        placeholder = { Text("Buscar canal...", fontSize = 12.sp, color = TextMuted) },
                        leadingIcon = {
                            Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Clear, contentDescription = null, tint = TextMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = IptvOrange,
                            unfocusedBorderColor = Color(0xFF262E3D),
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Categoría (país) en un selector desplegable + botón grande de Favoritos aparte
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ViewSelectorButton(
                            options = categories.map { (cat, count) ->
                                ViewOption(
                                    key = cat,
                                    label = if (cat == "TODOS") "Todos" else cat,
                                    icon = if (cat == "TODOS") Icons.Default.LiveTv else Icons.Default.Public,
                                    count = count
                                )
                            },
                            selectedKey = selectedCategory,
                            onSelect = {
                                selectedCategory = it
                                refreshInteraction()
                            },
                            accent = IptvOrange,
                            modifier = Modifier.weight(1f),
                            onOpenChange = { open ->
                                isInteracting = open
                                refreshInteraction()
                            }
                        )

                        Surface(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onlyFavorites = !onlyFavorites
                                    refreshInteraction()
                                },
                            color = if (onlyFavorites) StarYellow.copy(alpha = 0.22f) else Color(0xFF1B2230),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (onlyFavorites) StarYellow else Color(0xFF2A3446))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (onlyFavorites) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favoritos",
                                    tint = if (onlyFavorites) StarYellow else TextSecondary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = "Favoritos",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (onlyFavorites) StarYellow else TextPrimary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Lista de canales con centrado automático en canal activo
                    val listState = rememberLazyListState()
                    LaunchedEffect(selectedChannel?.id, filteredChannels) {
                        if (selectedChannel != null) {
                            val idx = filteredChannels.indexOfFirst { it.id == selectedChannel.id }
                            if (idx >= 0) {
                                com.carmedia.pro.core.util.centerOnItem(listState, idx)
                            }
                            refreshInteraction()
                        }
                    }

                    if (filteredChannels.isEmpty()) {
                        val placeName = if (selectedCategory == "TODOS") "" else " en $selectedCategory"
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = when {
                                    searchQuery.isNotBlank() -> "Sin resultados para \"$searchQuery\"$placeName"
                                    onlyFavorites -> "No tienes canales favoritos$placeName"
                                    else -> "No hay canales disponibles$placeName"
                                },
                                fontSize = 15.sp,
                                color = TextSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            if (onlyFavorites) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Surface(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            onlyFavorites = false
                                            refreshInteraction()
                                        },
                                    color = IptvOrange.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, IptvOrange)
                                ) {
                                    Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "VER TODOS LOS CANALES$placeName".uppercase(),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = IptvOrange
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(items = filteredChannels, key = { _, channel -> channel.id }) { index, channel ->
                                val isSelected = selectedChannel?.id == channel.id && activeSource == MediaSourceType.TV

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable {
                                            onSelectChannel(channel)
                                            refreshInteraction()
                                        },
                                    color = if (isSelected) Color(0x33FF5722) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp),
                                    border = if (isSelected) BorderStroke(1.dp, IptvOrange) else null
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            // Número de canal según ID asignado en la lista M3U
                                            Text(
                                                text = "${channel.orderIndex + 1}",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) IptvOrange else TextMuted,
                                                modifier = Modifier.width(34.dp)
                                            )

                                            // Logo del canal
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFF1E2533)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (!channel.logoUrl.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(context)
                                                            .data(channel.logoUrl)
                                                            .crossfade(true)
                                                            .build(),
                                                        contentDescription = channel.name,
                                                        contentScale = ContentScale.Fit,
                                                        modifier = Modifier.fillMaxSize().padding(2.dp)
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Default.LiveTv,
                                                        contentDescription = null,
                                                        tint = TextMuted,
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                }
                                            }

                                            // Información del canal
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = channel.name,
                                                    fontSize = 16.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (isSelected) IptvOrange else TextPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = channel.groupTitle,
                                                    fontSize = 13.sp,
                                                    color = TextMuted,
                                                    maxLines = 1
                                                )
                                            }
                                        }

                                        // Botón de Favorito
                                        IconButton(
                                            onClick = {
                                                onToggleFavorite(channel)
                                                refreshInteraction()
                                            },
                                            modifier = Modifier.size(42.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (channel.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                                contentDescription = "Favorito",
                                                tint = if (channel.isFavorite) Color(0xFFFFD54F) else TextMuted,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. BARRA EPG TRANSLÚCIDA EN LA PARTE INFERIOR
        AnimatedVisibility(
            visible = showOverlay,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .border(1.dp, Color(0x55FF5722), RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        refreshInteraction()
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                isInteracting = event.changes.any { it.pressed }
                                refreshInteraction()
                            }
                        }
                    },
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xDC0D1117) // Translúcido
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Izquierda: Canal actual y Logo (ocupa el espacio libre; los títulos largos se cortan con "…")
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1E2533)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!selectedChannel?.logoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(selectedChannel?.logoUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = selectedChannel?.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize().padding(2.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.LiveTv,
                                    contentDescription = null,
                                    tint = IptvOrange,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = selectedChannel?.name ?: "Seleccione un Canal",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TextPrimary,
                                    maxLines = 1
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(IptvOrange.copy(alpha = 0.2f))
                                        .border(0.5.dp, IptvOrange, RoundedCornerShape(4.dp))
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                ) {
                                    Text(
                                        text = when {
                                            currentVideoHeight >= 1000 -> "FHD ${currentVideoHeight}p"
                                            currentVideoHeight >= 700 -> "HD ${currentVideoHeight}p"
                                            currentVideoHeight > 0 -> "${currentVideoHeight}p"
                                            else -> "EN VIVO"
                                        },
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IptvOrange
                                    )
                                }
                            }
                            val epgContext = LocalContext.current
                            val epgVersion by EpgManager.version.collectAsState()
                            var epgMinuteTick by remember { mutableStateOf(0) }
                            LaunchedEffect(Unit) {
                                while (true) {
                                    delay(60_000)
                                    epgMinuteTick++
                                }
                            }
                            LaunchedEffect(selectedChannel?.id) {
                                selectedChannel?.let { EpgManager.request(epgContext, it) }
                            }
                            val nowNext = remember(selectedChannel?.id, epgVersion, epgMinuteTick) {
                                selectedChannel?.let { EpgManager.nowNext(it) }
                            }
                            val epgTimeFormat = remember { java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()) }
                            // Dos líneas (antes una sola de 11 sp y "Luego" casi nunca cabía): actual con horario y próximo
                            val nowProgram = nowNext?.now
                            val currentEpg = nowProgram?.let {
                                "${epgTimeFormat.format(java.util.Date(it.start))}–${epgTimeFormat.format(java.util.Date(it.stop))}  ${it.title}"
                            } ?: selectedChannel?.epgCurrentProgram ?: "Transmisión en vivo"
                            val nextEpg = nowNext?.next?.let { "${epgTimeFormat.format(java.util.Date(it.start))}  ${it.title}" }
                                ?: selectedChannel?.epgNextProgram
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("AHORA ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IptvOrange)
                                Text(
                                    text = currentEpg,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (nextEpg != null) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("LUEGO ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = TextMuted)
                                    Text(
                                        text = nextEpg,
                                        fontSize = 13.sp,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // Derecha: Controles de reproducción y aspecto
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Selector de aspecto (Auto 16:9 / Fill / Fit / Zoom)
                        OutlinedButton(
                            onClick = {
                                aspectMode = when (aspectMode) {
                                    "AUTO" -> "FILL"
                                    "FILL" -> "FIT"
                                    "FIT" -> "ZOOM"
                                    else -> "AUTO"
                                }
                                refreshInteraction()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, if (aspectMode == "AUTO") NeonCyan else Color(0xFF2C3549))
                        ) {
                            val modeLabel = when (aspectMode) {
                                "AUTO" -> if (currentVideoRatio < 1.05f) "MOV" else "16:9"
                                "FIT" -> "ORIG"
                                "ZOOM" -> "ZOOM"
                                else -> "LLENO"
                            }
                            Text(
                                modeLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (aspectMode == "AUTO") NeonCyan else TextPrimary
                            )
                        }

                        // Play / Pause
                        IconButton(
                            onClick = {
                                // Sin canal puesto puede estar sonando la radio: Play inicia el canal que se muestra
                                if (currentChannel == null) selectedChannel?.let(onSelectChannel) else player.togglePlayback()
                                refreshInteraction()
                            }
                        ) {
                            Icon(
                                imageVector = if (isPlaying && currentChannel != null) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = IptvOrange,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        // Favorito
                        currentChannel?.let { ch ->
                            IconButton(
                                onClick = {
                                    onToggleFavorite(ch)
                                    refreshInteraction()
                                }
                            ) {
                                Icon(
                                    imageVector = if (ch.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favorito",
                                    tint = if (ch.isFavorite) Color(0xFFFFD54F) else TextMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

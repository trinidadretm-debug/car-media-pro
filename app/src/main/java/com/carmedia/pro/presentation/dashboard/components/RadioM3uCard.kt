package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.carmedia.pro.core.theme.*
import com.carmedia.pro.data.model.Station

@Composable
fun RadioM3uCard(
    stations: List<Station>,
    currentPlayingTitle: String,
    isPlaying: Boolean,
    onSelectStation: (Station) -> Unit,
    onToggleFavorite: (Station) -> Unit,
    onAddM3uClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubtab by rememberPersistedString("radio_subtab", "CATEGORÍAS")
    var searchQuery by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .fillMaxHeight()
            .border(1.5.dp, NeonPurpleBorder, RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBackground),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
        ) {
            // Header with Title & Search Icon
            val favStations = remember(stations) { stations.count { it.isFavorite } }
            val radioViews = listOf(
                ViewOption("CATEGORÍAS", "Categorías", Icons.Default.Category, stations.size),
                ViewOption("FAVORITOS", "Favoritos", Icons.Default.Star, favStations, accent = StarYellow),
                ViewOption("PAÍSES", "Países", Icons.Default.Public)
            )

            // Cabecera: título + selector de vista (botón grande para la pantalla del coche) + buscar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "RADIO M3U",
                    color = NeonPurple,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    maxLines = 1
                )

                ViewSelectorButton(
                    options = radioViews,
                    selectedKey = selectedSubtab,
                    onSelect = { selectedSubtab = it },
                    accent = NeonPurple,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = { showSearchBar = !showSearchBar },
                    modifier = Modifier.size(42.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Buscar emisoras",
                        tint = if (searchQuery.isNotEmpty()) NeonPurple else TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // Expandable Search Bar
            if (showSearchBar || searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar emisora (ej: Primera, Cima, Z 101)...", fontSize = 11.sp, color = TextMuted) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Limpiar",
                                    tint = TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonPurple,
                        unfocusedBorderColor = NeonPurpleBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Station List with Search Filtering & Subtab filtering
            val filteredStations = remember(selectedSubtab, stations, searchQuery) {
                var list = when (selectedSubtab) {
                    "FAVORITOS" -> stations.filter { it.isFavorite }
                    else -> stations
                }
                if (searchQuery.isNotBlank()) {
                    list = list.filter {
                        it.name.contains(searchQuery, ignoreCase = true) ||
                        it.category.contains(searchQuery, ignoreCase = true) ||
                        it.country.contains(searchQuery, ignoreCase = true)
                    }
                }
                list
            }

            val listState = androidx.compose.foundation.lazy.rememberLazyListState()

            LaunchedEffect(currentPlayingTitle, filteredStations) {
                val index = filteredStations.indexOfFirst { it.name == currentPlayingTitle }
                if (index >= 0) {
                    com.carmedia.pro.core.util.centerOnItem(listState, index)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(
                    items = filteredStations,
                    key = { it.id }
                ) { station ->
                    val isCurrent = currentPlayingTitle == station.name
                    StationItemRow(
                        station = station,
                        isCurrentPlaying = isCurrent,
                        isPlaying = isPlaying && isCurrent,
                        onClick = { onSelectStation(station) },
                        onToggleFavorite = { onToggleFavorite(station) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Bottom Add M3U Button
            OutlinedButton(
                onClick = onAddM3uClicked,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, NeonPurpleBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonPurple)
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add M3U",
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "AGREGAR LISTA M3U",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Composable
fun StationItemRow(
    station: Station,
    isCurrentPlaying: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isCurrentPlaying) Color(0x26AB47BC) else Color(0x0AFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            // Station Logo
            Box(
                modifier = Modifier
                    .size(width = 62.dp, height = 46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0F1118))
                    .border(0.5.dp, Color(0x20FFFFFF), RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (!station.logoUrl.isNullOrEmpty()) {
                    AsyncImage(
                        model = station.logoUrl,
                        contentDescription = station.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(2.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Radio,
                        contentDescription = null,
                        tint = NeonPurple,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            Column {
                Text(
                    text = station.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1
                )
                Text(
                    text = "${station.country} • ${station.category}",
                    fontSize = 13.sp,
                    color = TextMuted,
                    maxLines = 1
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isCurrentPlaying && isPlaying) {
                LiveEqualizerWave()
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    imageVector = if (station.isFavorite) Icons.Default.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Favorite",
                    tint = if (station.isFavorite) StarYellow else TextMuted,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun LiveEqualizerWave() {
    val infiniteTransition = rememberInfiniteTransition(label = "eqWave")
    val scale1 by infiniteTransition.animateFloat(
        initialValue = 0.3f, targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(400, easing = LinearEasing), RepeatMode.Reverse), label = "s1"
    )
    val scale2 by infiniteTransition.animateFloat(
        initialValue = 0.8f, targetValue = 0.2f,
        animationSpec = infiniteRepeatable(tween(500, easing = LinearEasing), RepeatMode.Reverse), label = "s2"
    )
    val scale3 by infiniteTransition.animateFloat(
        initialValue = 0.2f, targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(350, easing = LinearEasing), RepeatMode.Reverse), label = "s3"
    )

    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.height(14.dp)
    ) {
        Box(modifier = Modifier.width(2.dp).height((14 * scale1).dp).background(NeonPurple))
        Box(modifier = Modifier.width(2.dp).height((14 * scale2).dp).background(NeonPurple))
        Box(modifier = Modifier.width(2.dp).height((14 * scale3).dp).background(NeonPurple))
    }
}

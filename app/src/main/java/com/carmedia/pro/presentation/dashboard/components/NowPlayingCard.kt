package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.carmedia.pro.core.playback.AudioSpectrumAnalyzer
import com.carmedia.pro.core.playback.NowPlayingState
import com.carmedia.pro.core.theme.*
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun NowPlayingCard(
    nowPlaying: NowPlayingState,
    isShuffle: Boolean = false,
    visualizerStyle: Int = 0,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit = {},
    onOpenEqualizer: () -> Unit,
    onCycleVisualizer: () -> Unit = {},
    onOpenMore: () -> Unit = {},
    onSelectRadio: () -> Unit = {},
    // Posición en su propio flujo: solo esta tarjeta se recompone cada 500 ms, no todo el Dashboard
    progressFlow: kotlinx.coroutines.flow.StateFlow<com.carmedia.pro.core.playback.PlaybackProgress>? = null,
    modifier: Modifier = Modifier
) {
    val playback = progressFlow?.collectAsState()?.value
    val positionMs = playback?.positionMs ?: nowPlaying.currentPositionMs
    val durationMs = playback?.durationMs?.takeIf { it > 0L } ?: nowPlaying.totalDurationMs

    val currentTheme = when (visualizerStyle) {
        1 -> MountainVisualizerTheme.LUMINOUS_WHITE
        2 -> MountainVisualizerTheme.BLUE_YELLOW
        3 -> MountainVisualizerTheme.GREEN_YELLOW_RED
        else -> MountainVisualizerTheme.NEON_MAGENTA
    }

    Card(
        modifier = modifier
            .fillMaxHeight()
            .border(1.5.dp, Brush.horizontalGradient(listOf(Color(0xFFFF4081), Color(0xFFE040FB), Color(0xFF00E5FF))), RoundedCornerShape(14.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131520)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header Row with Live Indicator and Visualizer Switcher Chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF4081))
                    )
                    Text(
                        text = "REPRODUCIENDO AHORA",
                        color = Color(0xFFFF4081),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp
                    )
                }

                // Interactive Chip to switch Visualizer Style
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF1E2235))
                        .border(1.dp, currentTheme.chipColor, RoundedCornerShape(6.dp))
                        .clickable(onClick = onCycleVisualizer)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Equalizer,
                        contentDescription = null,
                        tint = currentTheme.chipColor,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = currentTheme.displayName,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = currentTheme.chipColor
                    )
                }
            }

            // Artwork and Metadata Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Glow Artwork Box
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0D0F18))
                        .border(1.5.dp, Brush.verticalGradient(listOf(Color(0xFFE040FB), Color(0xFF00E5FF))), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (!nowPlaying.artworkUri.isNullOrEmpty()) {
                        AsyncImage(
                            model = nowPlaying.artworkUri,
                            contentDescription = nowPlaying.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Radio,
                            contentDescription = null,
                            tint = Color(0xFFE040FB),
                            modifier = Modifier.size(42.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = nowPlaying.title,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = nowPlaying.subtitle,
                        fontSize = 12.sp,
                        color = Color(0xFFCE93D8),
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0x33E040FB))
                                .border(1.dp, Color(0xFFE040FB), RoundedCornerShape(4.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                // Solo radio/TV son en vivo; música y video locales
                                text = if (nowPlaying.isLive) "LIVE" else "LOCAL",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFFE040FB)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0x2200E5FF))
                                .border(1.dp, Color(0x6600E5FF), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = nowPlaying.bitrate,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF80DEEA)
                            )
                        }
                    }
                }
            }

            // Interactive Dynamic Visualizer Canvas
            // En vivo (radio/TV) no hay avance: todo el gráfico brillante. En música/video se rellena según el progreso.
            val progress = if (nowPlaying.isLive || durationMs <= 0L) {
                1f
            } else {
                (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0.05f, 1f)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCycleVisualizer),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MountainSpectrumCanvas(
                    isPlaying = nowPlaying.isSounding,
                    progress = progress,
                    theme = currentTheme,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(66.dp)
                )

                // High-Contrast Time and Status Indicators
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (nowPlaying.isLive) {
                            if (positionMs > 0) formatTime(positionMs) else "00:00"
                        } else {
                            formatTime(positionMs)
                        },
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFECEFF1)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF4081))
                        )
                        Text(
                            text = if (nowPlaying.isPlaying && !nowPlaying.isSounding) "CONECTANDO…" else if (nowPlaying.isLive) "EN VIVO" else "REPRODUCIENDO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFFFF4081),
                            letterSpacing = 0.5.sp
                        )
                    }

                    Text(
                        text = if (nowPlaying.isLive) "DIRECTO" else formatTime(durationMs),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFECEFF1)
                    )
                }
            }

            // Automotive Player Controls (All in touch-friendly glowing circular pills)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                // Previous Button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1B1E2E))
                        .border(1.dp, Color(0xFF353B55), CircleShape)
                        .clickable(onClick = onPlayPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Previous",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Big Glowing Play/Pause Circle
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Brush.radialGradient(listOf(Color(0xFFE040FB), Color(0xFF8E24AA), Color(0xFF4A148C))))
                        .border(1.5.dp, Color(0xFFF48FB1), CircleShape)
                        .shadow(14.dp, CircleShape, spotColor = Color(0xFFE040FB))
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (nowPlaying.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                // Next Button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1B1E2E))
                        .border(1.dp, Color(0xFF353B55), CircleShape)
                        .clickable(onClick = onPlayNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Next",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                // Favorite Star Button (Vibrant Gold with active halo)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (nowPlaying.isFavorite) Color(0x33FFD700) else Color(0xFF1B1E2E))
                        .border(1.2.dp, if (nowPlaying.isFavorite) Color(0xFFFFD700) else Color(0xFF353B55), CircleShape)
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (nowPlaying.isFavorite) Icons.Default.Star else Icons.Outlined.StarOutline,
                        contentDescription = "Favorite",
                        tint = if (nowPlaying.isFavorite) Color(0xFFFFD700) else Color(0xFFB0BEC5),
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Shuffle Button (Vibrant Electric Cyan with active halo)
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isShuffle) Color(0x3300E5FF) else Color(0xFF1B1E2E))
                        .border(1.2.dp, if (isShuffle) Color(0xFF00E5FF) else Color(0xFF353B55), CircleShape)
                        .clickable(onClick = onToggleShuffle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (isShuffle) Color(0xFF00E5FF) else Color(0xFFB0BEC5),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Bottom Sub-Dock with 4 Distinct Vibrant Automotive Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DockPillButton(
                    title = "Radio",
                    icon = Icons.Default.Radio,
                    accentColor = Color(0xFFE040FB),
                    isSelected = true,
                    modifier = Modifier.weight(1f),
                    onClick = onSelectRadio
                )
                DockPillButton(
                    title = "Ecualizador",
                    icon = Icons.Default.Tune,
                    accentColor = Color(0xFF00E5FF),
                    isSelected = false,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenEqualizer
                )
                DockPillButton(
                    title = "Visualizador",
                    icon = Icons.Default.Equalizer,
                    accentColor = currentTheme.chipColor,
                    isSelected = true,
                    modifier = Modifier.weight(1f),
                    onClick = onCycleVisualizer
                )
                DockPillButton(
                    title = "Más",
                    icon = Icons.Default.MoreHoriz,
                    accentColor = Color(0xFFFFB300),
                    isSelected = false,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenMore
                )
            }
        }
    }
}

@Composable
private fun DockPillButton(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) accentColor.copy(alpha = 0.16f) else Color(0xFF181B28))
            .border(
                width = 1.dp,
                color = if (isSelected) accentColor else accentColor.copy(alpha = 0.35f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) Color.White else Color(0xFFCFD8DC),
            maxLines = 1
        )
    }
}

enum class MountainVisualizerTheme(
    val displayName: String,
    val chipColor: Color,
    val baselineColors: List<Color>
) {
    NEON_MAGENTA(
        displayName = "EQ MONTAÑA NEÓN",
        chipColor = Color(0xFFE040FB),
        baselineColors = listOf(Color(0xFF00E5FF), Color(0xFFE040FB), Color(0xFFFF4081))
    ),
    LUMINOUS_WHITE(
        displayName = "EQ BLANCO LUMÍNICO",
        chipColor = Color(0xFFFFFFFF),
        baselineColors = listOf(Color(0xFF80D8FF), Color(0xFFE0F7FA), Color(0xFFFFFFFF))
    ),
    BLUE_YELLOW(
        displayName = "EQ AZUL Y AMARILLO",
        chipColor = Color(0xFFFFD600),
        baselineColors = listOf(Color(0xFF0D47A1), Color(0xFF00B0FF), Color(0xFFFFD600))
    ),
    GREEN_YELLOW_RED(
        displayName = "EQ TRICOLOR",
        chipColor = Color(0xFF00E676),
        baselineColors = listOf(Color(0xFF00E676), Color(0xFFFFD600), Color(0xFFFF1744))
    );

    fun getDotColor(ratio: Float, isPlayed: Boolean): Color {
        return when (this) {
            NEON_MAGENTA -> {
                if (isPlayed) {
                    if (ratio > 0.72f) Color(0xFFFF4081)
                    else if (ratio > 0.35f) Color(0xFFE040FB)
                    else Color(0xFFAB47BC)
                } else {
                    if (ratio > 0.72f) Color(0x99FF4081)
                    else if (ratio > 0.35f) Color(0x77E040FB)
                    else Color(0x55AB47BC)
                }
            }
            LUMINOUS_WHITE -> {
                if (isPlayed) {
                    if (ratio > 0.68f) Color(0xFFFFFFFF)
                    else if (ratio > 0.30f) Color(0xFFE0F2FE)
                    else Color(0xFF90CAF9)
                } else {
                    if (ratio > 0.68f) Color(0xAAFFFFFF)
                    else if (ratio > 0.30f) Color(0x77E0F2FE)
                    else Color(0x5590CAF9)
                }
            }
            BLUE_YELLOW -> {
                if (isPlayed) {
                    if (ratio > 0.70f) Color(0xFFFFD600) // Puntas amarillas vibrantes
                    else if (ratio > 0.32f) Color(0xFF00B0FF) // Azul cian medio
                    else Color(0xFF0D47A1) // Azul base profundo
                } else {
                    if (ratio > 0.70f) Color(0x99FFD600)
                    else if (ratio > 0.32f) Color(0x7700B0FF)
                    else Color(0x550D47A1)
                }
            }
            GREEN_YELLOW_RED -> {
                if (isPlayed) {
                    if (ratio > 0.72f) Color(0xFFFF1744) // Puntas rojas deportivas
                    else if (ratio > 0.38f) Color(0xFFFFD600) // Medio amarillo brillante
                    else Color(0xFF00E676) // Verde neón base
                } else {
                    if (ratio > 0.72f) Color(0x99FF1744)
                    else if (ratio > 0.38f) Color(0x77FFD600)
                    else Color(0x5500E676)
                }
            }
        }
    }
}

// 1. Mountain Spectrum Canvas
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun MountainSpectrumCanvas(
    isPlaying: Boolean,
    progress: Float,
    theme: MountainVisualizerTheme = MountainVisualizerTheme.NEON_MAGENTA,
    modifier: Modifier = Modifier
) {
    // Reloj de animación que solo avanza mientras suena: en pausa no se piden fotogramas (antes
    // rememberInfiniteTransition redibujaba 72 barras a 60 fps aunque no hubiera audio).
    // Se lee únicamente dentro del Canvas, así cada fotograma solo redibuja, sin recomponer.
    val elapsedSec = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        val offsetNanos = (elapsedSec.floatValue * 1_000_000_000L).toLong()
        val start = withFrameNanos { it } - offsetNanos
        while (true) {
            withFrameNanos { now -> elapsedSec.floatValue = (now - start) / 1_000_000_000f }
        }
    }
    val twoPi = (2 * Math.PI).toFloat()
    fun phase(t: Float, periodSec: Float, easing: Easing = LinearEasing): Float =
        easing.transform((t % periodSec) / periodSec) * twoPi

    Canvas(modifier = modifier) {
        val t = elapsedSec.floatValue
        val wavePhase = phase(t, 1.3f)
        val bassPhase = phase(t, 0.48f, FastOutSlowInEasing)
        val flutterPhase = phase(t, 0.32f)

        val barCount = 72
        val width = size.width
        val height = size.height
        val bottomY = height - 5f
        val barSpacing = width / barCount.toFloat()
        val barWidth = (barSpacing * 0.64f).coerceAtLeast(2.4f)

        val dotHeight = 1.9.dp.toPx()
        val dotGap = 1.4.dp.toPx()
        val dotStep = dotHeight + dotGap

        val centerIndex = (barCount - 1) / 2f
        // Espectro real del audio que suena (graves a la izquierda); si no llega audio se usa la animación
        val realLevels = if (isPlaying && AudioSpectrumAnalyzer.isActive) AudioSpectrumAnalyzer.syncedLevels() else null

        for (i in 0 until barCount) {
            val normFromCenter = (i - centerIndex) / centerIndex
            val distFromCenter = kotlin.math.abs(normFromCenter)

            val mountainEnvelope = (1.0f - 0.72f * (distFromCenter * distFromCenter)).coerceIn(0.20f, 1.0f)
            val ridge = 0.86f + 0.15f * sin(i * 1.55f) + 0.10f * cos(i * 3.15f + 0.4f)

            val amp = if (realLevels != null) {
                val band = (i * realLevels.size / barCount).coerceIn(0, realLevels.size - 1)
                (0.06f + realLevels[band] * 0.99f).coerceIn(0.06f, 1.05f)
            } else if (isPlaying) {
                val bass = (sin(bassPhase) * 0.5f + 0.5f) * (1.0f - distFromCenter * 1.25f).coerceAtLeast(0f)
                val outwardWave = sin(wavePhase - distFromCenter * 6.28f * 1.3f) * 0.22f
                val flutter = (sin(flutterPhase + i * 2.1f) * 0.13f + cos(flutterPhase * 1.6f + i * 1.4f) * 0.10f) * (1.0f - distFromCenter * 0.35f)
                ((mountainEnvelope * ridge) * (0.60f + 0.40f * bass) + outwardWave + flutter).coerceIn(0.12f, 1.05f)
            } else {
                (mountainEnvelope * ridge * 0.35f).coerceIn(0.08f, 0.45f)
            }

            val barHeight = (bottomY * amp).coerceAtLeast(dotStep)
            val x = i * barSpacing + (barSpacing - barWidth) / 2f
            val isPlayed = x <= (width * progress)

            val dotsCount = (barHeight / dotStep).toInt().coerceAtLeast(1)

            for (d in 0 until dotsCount) {
                val dotY = bottomY - (d + 1) * dotStep
                val ratio = d.toFloat() / dotsCount.toFloat()

                val dotColor = theme.getDotColor(ratio, isPlayed)

                drawRoundRect(
                    color = dotColor,
                    topLeft = Offset(x, dotY),
                    size = Size(barWidth, dotHeight),
                    cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                )
            }
        }

        // Horizontal baseline
        drawLine(
            color = Color(0x33FFFFFF),
            start = Offset(0f, bottomY + 3f),
            end = Offset(width, bottomY + 3f),
            strokeWidth = 2.dp.toPx()
        )

        val playedWidth = (width * progress).coerceIn(0f, width)
        if (playedWidth > 0f) {
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = theme.baselineColors
                ),
                start = Offset(0f, bottomY + 3f),
                end = Offset(playedWidth, bottomY + 3f),
                strokeWidth = 2.5.dp.toPx()
            )
        }
    }
}

// 2. Cyberpunk Dynamic Neon Equalizer Bars
@Composable
fun CyberpunkBarsCanvas(
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cyberpunk_bars")

    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Canvas(modifier = modifier) {
        val barCount = 36
        val width = size.width
        val height = size.height
        val bottomY = height - 5f
        val barSpacing = width / barCount.toFloat()
        val barWidth = (barSpacing * 0.75f).coerceAtLeast(3.dp.toPx())

        for (i in 0 until barCount) {
            val freqRatio = i.toFloat() / barCount.toFloat()
            val dynamicWave = if (isPlaying) {
                sin(phase + i * 0.65f) * 0.3f + cos(phase * 1.5f + i * 1.2f) * 0.2f
            } else {
                0f
            }
            val baseAmp = if (isPlaying) {
                (0.35f + 0.45f * sin(freqRatio * 3.14f) + dynamicWave).coerceIn(0.15f, 0.95f)
            } else {
                0.15f
            }

            val barHeight = bottomY * baseAmp
            val x = i * barSpacing + (barSpacing - barWidth) / 2f
            val isPlayed = x <= (width * progress)

            // Multi-segment gradient from Cyan -> Yellow -> Hot Pink
            val barBrush = if (isPlayed) {
                Brush.verticalGradient(
                    colors = listOf(Color(0xFFFF1744), Color(0xFFFFD600), Color(0xFF00E5FF)),
                    startY = bottomY - barHeight,
                    endY = bottomY
                )
            } else {
                Brush.verticalGradient(
                    colors = listOf(Color(0x88FF1744), Color(0x88FFD600), Color(0x6600E5FF)),
                    startY = bottomY - barHeight,
                    endY = bottomY
                )
            }

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(x, bottomY - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )

            // Falling peak cap
            val peakY = (bottomY - barHeight - 3.dp.toPx()).coerceAtLeast(0f)
            drawRoundRect(
                color = if (isPlayed) Color.White else Color(0xAAFFFFFF),
                topLeft = Offset(x, peakY),
                size = Size(barWidth, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )
        }

        // Horizontal baseline
        drawLine(
            brush = Brush.horizontalGradient(listOf(Color(0xFF00E5FF), Color(0xFFFFD600), Color(0xFFFF1744))),
            start = Offset(0f, bottomY + 3f),
            end = Offset(width * progress, bottomY + 3f),
            strokeWidth = 2.dp.toPx()
        )
    }
}

// 3. Acoustic Sonic Pulse / Waveform Canvas
@Composable
fun PulseAcousticCanvas(
    isPlaying: Boolean,
    progress: Float,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "pulse_acoustic")

    val pulsePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulsePhase"
    )

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val centerY = height / 2f
        val bottomY = height - 5f

        // Draw animated harmonic sine waves
        val wavePoints = 80
        val step = width / wavePoints.toFloat()

        for (w in 0..2) {
            val waveAlpha = when (w) {
                0 -> 0.9f
                1 -> 0.6f
                else -> 0.35f
            }
            val waveColor = when (w) {
                0 -> Color(0xFF00E676)
                1 -> Color(0xFF00E5FF)
                else -> Color(0xFFE040FB)
            }

            var lastX = 0f
            var lastY = centerY

            for (p in 0..wavePoints) {
                val x = p * step
                val normX = x / width
                val envelope = sin(normX * 3.14159f) // Damps at edges, peaks at center

                val waveAmp = if (isPlaying) {
                    val osc1 = sin(pulsePhase * (1.2f + w * 0.4f) + normX * 8.0f)
                    val osc2 = cos(pulsePhase * 0.8f + normX * 14.0f) * 0.4f
                    (osc1 + osc2) * (height * 0.38f) * envelope
                } else {
                    sin(normX * 6.0f) * (height * 0.1f) * envelope
                }

                val currentY = centerY + waveAmp

                if (p > 0) {
                    drawLine(
                        color = waveColor.copy(alpha = waveAlpha),
                        start = Offset(lastX, lastY),
                        end = Offset(x, currentY),
                        strokeWidth = (2.2f - w * 0.5f).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }

                lastX = x
                lastY = currentY
            }
        }

        // Baseline progress line
        val playedWidth = (width * progress).coerceIn(0f, width)
        drawLine(
            brush = Brush.horizontalGradient(listOf(Color(0xFF00E676), Color(0xFF00E5FF), Color(0xFFE040FB))),
            start = Offset(0f, bottomY + 3f),
            end = Offset(playedWidth, bottomY + 3f),
            strokeWidth = 2.5.dp.toPx()
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}

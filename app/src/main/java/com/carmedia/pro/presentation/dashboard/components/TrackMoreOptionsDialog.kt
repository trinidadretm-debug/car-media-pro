package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.carmedia.pro.core.playback.MediaSourceType
import com.carmedia.pro.core.playback.NowPlayingState
import com.carmedia.pro.core.theme.*

@Composable
fun TrackMoreOptionsDialog(
    nowPlaying: NowPlayingState,
    repeatMode: Int, // 0: Normal / Bucle lista, 1: Repetir pista, 2: Sin bucle
    onSetRepeatMode: (Int) -> Unit,
    sleepTimerMinutesLeft: Int?,
    onSetSleepTimer: (Int?) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenExplorer: () -> Unit,
    onClearMusicLibrary: () -> Unit = {},
    onClearVideoLibrary: () -> Unit = {},
    songsCount: Int = 0,
    videosCount: Int = 0,
    onDismiss: () -> Unit
) {
    var confirmClearType by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xCC080A12))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .width(520.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.5.dp, Brush.horizontalGradient(listOf(Color(0xFFFF4081), Color(0xFF00E5FF), Color(0xFFE040FB))), RoundedCornerShape(18.dp))
                    .clickable(enabled = false) {}, // Prevent dismiss when tapping dialog content
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141724)),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(0x33FFB300))
                                    .border(1.dp, Color(0xFFFFB300), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = Color(0xFFFFB300),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column {
                                Text(
                                    text = "OPCIONES DE AUDIO Y REPRODUCCIÓN",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFB300),
                                    letterSpacing = 0.8.sp
                                )
                                Text(
                                    text = "Car Media Pro " + androidx.compose.ui.platform.LocalContext.current.let { it.packageManager.getPackageInfo(it.packageName, 0).versionName },
                                    fontSize = 11.sp,
                                    color = Color(0xFF90A4AE)
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF222638))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Currently Playing Track Summary Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1C2033))
                            .border(1.dp, Color(0xFF2E3450), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF0F111A))
                                .border(1.dp, Color(0x66E040FB), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!nowPlaying.artworkUri.isNullOrEmpty()) {
                                AsyncImage(
                                    model = nowPlaying.artworkUri,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = when (nowPlaying.sourceType) {
                                        MediaSourceType.RADIO -> Icons.Default.Radio
                                        MediaSourceType.TV -> Icons.Default.Tv
                                        MediaSourceType.VIDEO -> Icons.Default.PlayCircleOutline
                                        else -> Icons.Default.MusicNote
                                    },
                                    contentDescription = null,
                                    tint = Color(0xFFE040FB),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = nowPlaying.title,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = nowPlaying.subtitle,
                                fontSize = 11.sp,
                                color = Color(0xFFB0BEC5),
                                maxLines = 1
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "BITRATE: ${nowPlaying.bitrate}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF00E5FF)
                                )
                                Text(
                                    text = "•",
                                    fontSize = 10.sp,
                                    color = Color(0xFF546E7A)
                                )
                                Text(
                                    text = "ESTADO: " + if (nowPlaying.isPlaying) "ACTIVO" else "EN PAUSA",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (nowPlaying.isPlaying) Color(0xFF00E676) else Color(0xFFFFB300)
                                )
                            }
                        }
                    }

                    // Section 1: Repeat Mode
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "MODO DE REPETICIÓN",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFB388FF),
                            letterSpacing = 1.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RepeatOptionPill(
                                title = "Bucle Lista",
                                subtitle = "Continuo",
                                icon = Icons.Default.Repeat,
                                isSelected = repeatMode == 0,
                                activeColor = Color(0xFFE040FB),
                                modifier = Modifier.weight(1f),
                                onClick = { onSetRepeatMode(0) }
                            )

                            RepeatOptionPill(
                                title = "Repetir Pista",
                                subtitle = "1 sola canción",
                                icon = Icons.Default.RepeatOne,
                                isSelected = repeatMode == 1,
                                activeColor = Color(0xFF00E5FF),
                                modifier = Modifier.weight(1f),
                                onClick = { onSetRepeatMode(1) }
                            )

                            RepeatOptionPill(
                                title = "Sin Repetición",
                                subtitle = "Detener al final",
                                icon = Icons.Default.ArrowForward,
                                isSelected = repeatMode == 2,
                                activeColor = Color(0xFFFFB300),
                                modifier = Modifier.weight(1f),
                                onClick = { onSetRepeatMode(2) }
                            )
                        }
                    }

                    // Section 2: Sleep Timer
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "TEMPORIZADOR DE APAGADO (SLEEP)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00E5FF),
                                letterSpacing = 1.sp
                            )

                            if (sleepTimerMinutesLeft != null) {
                                Text(
                                    text = "Apaga en ${sleepTimerMinutesLeft} min",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFFB300)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TimerOptionPill(
                                title = "Off",
                                isSelected = sleepTimerMinutesLeft == null,
                                modifier = Modifier.weight(1f),
                                onClick = { onSetSleepTimer(null) }
                            )
                            TimerOptionPill(
                                title = "15m",
                                isSelected = sleepTimerMinutesLeft != null && sleepTimerMinutesLeft <= 15,
                                modifier = Modifier.weight(1f),
                                onClick = { onSetSleepTimer(15) }
                            )
                            TimerOptionPill(
                                title = "30m",
                                isSelected = sleepTimerMinutesLeft != null && sleepTimerMinutesLeft in 16..30,
                                modifier = Modifier.weight(1f),
                                onClick = { onSetSleepTimer(30) }
                            )
                            TimerOptionPill(
                                title = "45m",
                                isSelected = sleepTimerMinutesLeft != null && sleepTimerMinutesLeft in 31..45,
                                modifier = Modifier.weight(1f),
                                onClick = { onSetSleepTimer(45) }
                            )
                            TimerOptionPill(
                                title = "60m",
                                isSelected = sleepTimerMinutesLeft != null && sleepTimerMinutesLeft in 46..60,
                                modifier = Modifier.weight(1f),
                                onClick = { onSetSleepTimer(60) }
                            )
                        }
                    }

                    // Section 3: Quick Direct Actions
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ActionButton(
                            title = "Abrir Ecualizador DSP",
                            icon = Icons.Default.Tune,
                            accentColor = Color(0xFF00E5FF),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onDismiss()
                                onOpenEqualizer()
                            }
                        )

                        ActionButton(
                            title = "Explorar Almacenamiento / USB",
                            icon = Icons.Default.FolderOpen,
                            accentColor = Color(0xFF00E676),
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onDismiss()
                                onOpenExplorer()
                            }
                        )
                    }

                    // Section 4: Library Reset / Clean for New Scan
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "LIMPIAR BIBLIOTECA (PARA NUEVO ESCANEO)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFFF5252),
                            letterSpacing = 1.sp
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ActionButton(
                                title = "Vaciar Música ($songsCount)",
                                icon = Icons.Default.DeleteSweep,
                                accentColor = Color(0xFFFF5252),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    confirmClearType = "MUSIC"
                                }
                            )

                            ActionButton(
                                title = "Vaciar Videos ($videosCount)",
                                icon = Icons.Default.DeleteSweep,
                                accentColor = Color(0xFFFF7043),
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    confirmClearType = "VIDEO"
                                }
                            )
                        }
                    }
                }
            }

            // Confirmation Dialog for Clearing Libraries
            if (confirmClearType != null) {
                val isMusic = confirmClearType == "MUSIC"
                val count = if (isMusic) songsCount else videosCount
                val targetName = if (isMusic) "MÚSICA" else "VIDEOS"

                AlertDialog(
                    onDismissRequest = { confirmClearType = null },
                    title = {
                        Text(
                            text = "Vaciar Biblioteca de $targetName",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = Color.White
                        )
                    },
                    text = {
                        Text(
                            text = "Se eliminarán $count elementos de la lista de la aplicación para que puedas realizar un nuevo escaneo limpio.\n\n(Tus archivos en la memoria USB o almacenamiento NO se borrarán del disco).",
                            fontSize = 12.sp,
                            color = Color(0xFFCFD8DC)
                        )
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                if (isMusic) onClearMusicLibrary() else onClearVideoLibrary()
                                confirmClearType = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
                        ) {
                            Text(
                                text = "VACIAR $targetName",
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    },
                    dismissButton = {
                        OutlinedButton(
                            onClick = { confirmClearType = null }
                        ) {
                            Text("CANCELAR", color = Color.White)
                        }
                    },
                    containerColor = Color(0xFF1E2235),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    }
}

@Composable
private fun RepeatOptionPill(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isSelected: Boolean,
    activeColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (isSelected) activeColor.copy(alpha = 0.18f) else Color(0xFF191C2C)
    val border = if (isSelected) activeColor else Color(0xFF282D42)

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = if (isSelected) activeColor else Color(0xFF90A4AE),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) Color.White else Color(0xFFB0BEC5)
        )
        Text(
            text = subtitle,
            fontSize = 9.sp,
            color = if (isSelected) activeColor else Color(0xFF607D8B)
        )
    }
}

@Composable
private fun TimerOptionPill(
    title: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg = if (isSelected) Color(0x3300E5FF) else Color(0xFF191C2C)
    val border = if (isSelected) Color(0xFF00E5FF) else Color(0xFF282D42)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) Color(0xFF00E5FF) else Color(0xFFCFD8DC)
        )
    }
}

@Composable
private fun ActionButton(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = accentColor,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
    }
}

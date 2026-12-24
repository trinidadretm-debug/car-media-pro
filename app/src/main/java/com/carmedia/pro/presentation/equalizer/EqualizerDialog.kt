package com.carmedia.pro.presentation.equalizer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.carmedia.pro.core.playback.AudioEqualizerManager
import com.carmedia.pro.core.theme.*

@Composable
fun EqualizerDialog(
    equalizerManager: AudioEqualizerManager,
    audioSessionId: Int = 0,
    onDismiss: () -> Unit
) {
    var eqEnabled by remember { mutableStateOf(equalizerManager.isEnabled) }
    var selectedPreset by remember { mutableStateOf(equalizerManager.currentPresetName) }
    var bassBoostEnabled by remember { mutableStateOf(equalizerManager.bassBoostEnabled) }
    var loudnessEnabled by remember { mutableStateOf(equalizerManager.loudnessEnabled) }
    var outputBoostDb by remember { mutableStateOf(equalizerManager.outputBoostDb) }

    // Bandas reales del equipo (pueden cambiar al activar el DSP, cuando se crea el ecualizador)
    var frequencies by remember { mutableStateOf(equalizerManager.bandFrequenciesHz()) }
    val bandLevels = remember { mutableStateListOf<Float>().apply { addAll(equalizerManager.currentGains()) } }

    fun syncFromManager() {
        frequencies = equalizerManager.bandFrequenciesHz()
        bandLevels.clear()
        bandLevels.addAll(equalizerManager.currentGains())
        selectedPreset = equalizerManager.currentPresetName
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .wrapContentHeight()
                .border(1.dp, NeonPurpleBorder, RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF131622)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Title & Close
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
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = NeonPurple,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "CALIDAD DE AUDIO & ECUALIZADOR",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                            Text(
                                text = "Sonido digital directo para radio de coche",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                    }
                }

                // Master Toggle Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (eqEnabled) Color(0xFF1E1A33) else Color(0xFF161A26)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (eqEnabled) NeonPurple else Color(0xFF262C40)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = if (eqEnabled) NeonPurple else TextMuted,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = if (eqEnabled) "DSP ACTIVADO" else "MODO DIRECTO (Puro / Sin distorsión)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (eqEnabled) Color.White else TextPrimary
                                )
                                Text(
                                    text = if (eqEnabled)
                                        "Frecuencias modificadas por software"
                                    else
                                        "Audio 100% limpio a nivel del radio Android del coche",
                                    fontSize = 10.sp,
                                    color = if (eqEnabled) NeonPurple else TextSecondary
                                )
                            }
                        }

                        Switch(
                            checked = eqEnabled,
                            onCheckedChange = {
                                eqEnabled = it
                                equalizerManager.setEnabled(it, audioSessionId)
                                syncFromManager()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = NeonPurple,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = Color(0xFF262C40)
                            )
                        )
                    }
                }

                // Ganancia de salida: activa también en modo directo (no depende del DSP)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF161A26))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("GANANCIA DE SALIDA", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Text("Sube el nivel con limitador (sin recortes)", fontSize = 10.sp, color = TextSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AudioEqualizerManager.OUTPUT_BOOST_OPTIONS_DB.forEach { db ->
                            val isSelected = outputBoostDb == db
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) NeonPurple else Color(0xFF1A1E2D))
                                    .border(1.dp, if (isSelected) NeonPurple else Color(0xFF2B324A), RoundedCornerShape(14.dp))
                                    .clickable {
                                        outputBoostDb = db
                                        equalizerManager.setOutputBoost(db)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = if (db == 0) "0 dB" else "+$db dB",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) Color.White else TextSecondary
                                )
                            }
                        }
                    }
                }

                // Presets & Sliders container with alpha when disabled
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (eqEnabled) 1.0f else 0.45f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Presets Carousel
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "PRESET:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextSecondary
                        )

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(equalizerManager.presets) { preset ->
                                val isSelected = selectedPreset == preset.name
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isSelected && eqEnabled) NeonPurple else Color(0xFF1A1E2D))
                                        .border(
                                            1.dp,
                                            if (isSelected && eqEnabled) NeonPurple else Color(0xFF2B324A),
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable(enabled = eqEnabled) {
                                            equalizerManager.applyPreset(preset.name)
                                            syncFromManager()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = preset.name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected && eqEnabled) Color.White else TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Un control por banda real del ecualizador del equipo
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0C0E16))
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        frequencies.forEachIndexed { index, freq ->
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "%.0fdB".format(bandLevels.getOrElse(index) { 0f }),
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (eqEnabled) Color.White else TextMuted
                                )

                                Slider(
                                    value = bandLevels.getOrElse(index) { 0f },
                                    onValueChange = { newVal ->
                                        if (eqEnabled && index < bandLevels.size) {
                                            bandLevels[index] = newVal
                                            equalizerManager.setBandGain(index, newVal)
                                            selectedPreset = AudioEqualizerManager.CUSTOM
                                        }
                                    },
                                    enabled = eqEnabled,
                                    valueRange = -12f..12f,
                                    modifier = Modifier.height(100.dp),
                                    colors = SliderDefaults.colors(
                                        thumbColor = NeonPurple,
                                        activeTrackColor = NeonPurple,
                                        inactiveTrackColor = Color(0xFF1F2538)
                                    )
                                )

                                Text(
                                    text = if (freq >= 1000) String.format(java.util.Locale.US, "%.1fkHz", freq / 1000f).replace(".0k", "k") else "${freq}Hz",
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = TextMuted
                                )
                            }
                        }
                    }

                    // Enhancers (Bass Boost / Loudness)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Switch(
                                checked = bassBoostEnabled && eqEnabled,
                                onCheckedChange = {
                                    if (eqEnabled) {
                                        bassBoostEnabled = it
                                        equalizerManager.setBassBoost(it)
                                    }
                                },
                                enabled = eqEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = NeonPurple
                                )
                            )
                            Text("BASS BOOST", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Switch(
                                checked = loudnessEnabled && eqEnabled,
                                onCheckedChange = {
                                    if (eqEnabled) {
                                        loudnessEnabled = it
                                        equalizerManager.setLoudness(it)
                                    }
                                },
                                enabled = eqEnabled,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = NeonPurple
                                )
                            )
                            Text("LOUDNESS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
                        }

                        Button(
                            onClick = {
                                if (eqEnabled) {
                                    equalizerManager.applyPreset("Flat")
                                    syncFromManager()
                                }
                            },
                            enabled = eqEnabled,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2436)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("PLANO (0dB)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

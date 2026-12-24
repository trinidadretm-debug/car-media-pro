package com.carmedia.pro.presentation.vehicle

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.carmedia.pro.core.theme.*
import com.carmedia.pro.core.vehicle.VehicleControlManager
import com.carmedia.pro.core.vehicle.VehicleProfiles
import com.carmedia.pro.data.model.CanBusEvent

@Composable
fun VehicleControlDialog(
    vehicleControlManager: VehicleControlManager,
    canBusLogs: List<CanBusEvent>,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableStateOf("Mapeo Volante") }
    var isLearnMode by remember { mutableStateOf(vehicleControlManager.isLearnModeActive) }
    var activeProfile by remember { mutableStateOf(vehicleControlManager.getCurrentProfile()) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .height(420.dp)
                .border(1.dp, Color(0xFF26A69A), RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF131622)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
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
                            imageVector = Icons.Default.DirectionsCar,
                            contentDescription = null,
                            tint = Color(0xFF26A69A),
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "VEHICLE CONTROL MANAGER — CAN BUS & VOLANTE",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = TextMuted)
                    }
                }

                // Subtabs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf("Mapeo Volante", "Simulador CAN Bus", "Perfiles de Vehículo").forEach { tab ->
                        val isSelected = selectedTab == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSelected) Color(0xFF232A3D) else Color.Transparent)
                                .clickable { selectedTab = tab }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = tab,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isSelected) Color.White else TextSecondary
                            )
                        }
                    }
                }

                // Content Panes
                when (selectedTab) {
                    "Mapeo Volante" -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "ESTADO: Listo / Conectado",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = NeonGreen
                            )

                            Button(
                                onClick = {
                                    isLearnMode = !isLearnMode
                                    vehicleControlManager.isLearnModeActive = isLearnMode
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isLearnMode) Color(0xFFFF9100) else NeonPurple
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (isLearnMode) "ESCUCHANDO BOTÓN..." else "ACTIVAR MODO APRENDIZAJE",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(VehicleProfiles.defaultKeyMappings) { mapping ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0F121D))
                                        .border(1.dp, Color(0xFF293046), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = mapping.keyName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "Acción: ${mapping.assignedAction}",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = NeonCyan
                                    )
                                }
                            }
                        }
                    }

                    "Simulador CAN Bus" -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "CAN SPEED: 500 kbps (High Speed)",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = TextMuted
                            )
                            Button(
                                onClick = {
                                    vehicleControlManager.canBusAdapter.emitSampleCanPacket(
                                        id = 0x180,
                                        hexData = "02 4A 1B 00 FF",
                                        commandDescription = "SWC_NEXT_TRACK"
                                    )
                                },
                                shape = RoundedCornerShape(6.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1F2436))
                            ) {
                                Text("Emitir Ráfaga CAN", fontSize = 11.sp, color = Color.White)
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF08090F))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(canBusLogs) { log ->
                                Text(
                                    text = "[CAN ID 0x%03X] Data: %s -> %s".format(log.id, log.dataHex, log.decodedCommand ?: ""),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = NeonGreen
                                )
                            }
                        }
                    }

                    "Perfiles de Vehículo" -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(VehicleProfiles.profiles) { profile ->
                                val isSelected = activeProfile.id == profile.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) Color(0xFF192033) else Color(0xFF111420))
                                        .border(1.dp, if (isSelected) NeonCyan else Color(0xFF282F45), RoundedCornerShape(8.dp))
                                        .clickable {
                                            activeProfile = profile
                                            vehicleControlManager.setVehicleProfile(profile)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = profile.name,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = profile.protocol,
                                            fontSize = 10.sp,
                                            color = TextMuted
                                        )
                                    }

                                    if (isSelected) {
                                        Text(
                                            text = "ACTIVO",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = NeonCyan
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
}

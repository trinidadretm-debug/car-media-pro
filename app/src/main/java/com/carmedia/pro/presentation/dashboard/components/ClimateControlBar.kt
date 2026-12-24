package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carmedia.pro.core.theme.*
import com.carmedia.pro.presentation.ClimateState

@Composable
fun ClimateControlBar(
    climateState: ClimateState,
    onAdjustLeftTemp: (Float) -> Unit,
    onAdjustRightTemp: (Float) -> Unit,
    onCycleFanSpeed: () -> Unit,
    onToggleMute: () -> Unit,
    onVolumeChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(ClimateBackground)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // System Navigation (Home, Back, Apps)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = {}) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "Home",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = {}) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Back",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = {}) {
                Icon(
                    imageVector = Icons.Default.Apps,
                    contentDescription = "App Grid",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Dual-Zone Climate Center
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left Zone
            ClimateTempZone(
                temp = climateState.leftTemp,
                onTempDown = { onAdjustLeftTemp(-0.5f) },
                onTempUp = { onAdjustLeftTemp(0.5f) }
            )

            // Fan Speed
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onCycleFanSpeed)
                    .padding(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ModeFanOff,
                    contentDescription = "Fan",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = climateState.fanSpeed.toString(),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
            }

            // Air direction & Recirculation icons
            Icon(
                imageVector = Icons.Default.Autorenew,
                contentDescription = "Recirculation",
                tint = if (climateState.isRecirculationOn) NeonCyan else TextSecondary,
                modifier = Modifier.size(20.dp)
            )

            Icon(
                imageVector = Icons.Default.Air,
                contentDescription = "Airflow",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )

            // Right Zone
            ClimateTempZone(
                temp = climateState.rightTemp,
                onTempDown = { onAdjustRightTemp(-0.5f) },
                onTempUp = { onAdjustRightTemp(0.5f) }
            )
        }

        // Master Volume Right
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(onClick = onToggleMute) {
                Icon(
                    imageVector = if (climateState.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                    contentDescription = "Volume",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }

            Slider(
                value = if (climateState.isMuted) 0f else climateState.masterVolume,
                onValueChange = onVolumeChanged,
                modifier = Modifier.width(90.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.White,
                    inactiveTrackColor = Color(0x33FFFFFF)
                )
            )
        }
    }
}

@Composable
fun ClimateTempZone(
    temp: Float,
    onTempDown: () -> Unit,
    onTempUp: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Color(0x1AFFFFFF))
                .border(1.dp, Color(0x2AFFFFFF), CircleShape)
                .clickable(onClick = onTempDown),
            contentAlignment = Alignment.Center
        ) {
            Text("-", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }

        Text(
            text = "%.1f°C".format(temp),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.SansSerif,
            color = TextPrimary
        )

        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Color(0x1AFFFFFF))
                .border(1.dp, Color(0x2AFFFFFF), CircleShape)
                .clickable(onClick = onTempUp),
            contentAlignment = Alignment.Center
        ) {
            Text("+", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

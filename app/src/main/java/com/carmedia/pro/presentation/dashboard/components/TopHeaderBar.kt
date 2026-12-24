package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carmedia.pro.core.playback.MediaSourceType
import com.carmedia.pro.core.theme.*
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun TopHeaderBar(
    activeSource: MediaSourceType,
    onSourceSelected: (MediaSourceType) -> Unit,
    isNightMode: Boolean,
    onToggleNightMode: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenVehicleControl: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(CockpitDark)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Menu & Brand
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(onClick = onOpenVehicleControl) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Menu / Vehicle",
                    tint = TextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Row {
                Text(
                    text = "CAR ",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "MEDIA PRO",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = NeonPurple
                )
            }
        }

        // Center: Sources Navigation Tabs (TODO • RADIO • MÚSICA • VIDEOS)
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SourceNavTab(
                title = "TODO",
                isSelected = activeSource == MediaSourceType.ALL,
                accentColor = Color(0xFFFFD54F),
                icon = Icons.Default.Dashboard,
                onClick = { onSourceSelected(MediaSourceType.ALL) }
            )

            SourceNavTab(
                title = "RADIO",
                isSelected = activeSource == MediaSourceType.RADIO,
                accentColor = NeonPurple,
                icon = Icons.Default.Radio,
                onClick = { onSourceSelected(MediaSourceType.RADIO) }
            )

            SourceNavTab(
                title = "MÚSICA",
                isSelected = activeSource == MediaSourceType.MUSIC,
                accentColor = NeonCyan,
                icon = Icons.Default.MusicNote,
                onClick = { onSourceSelected(MediaSourceType.MUSIC) }
            )

            SourceNavTab(
                title = "VIDEOS",
                isSelected = activeSource == MediaSourceType.VIDEO,
                accentColor = NeonGreen,
                icon = Icons.Default.PlayArrow,
                onClick = { onSourceSelected(MediaSourceType.VIDEO) }
            )

            SourceNavTab(
                title = "TV",
                isSelected = activeSource == MediaSourceType.TV,
                accentColor = Color(0xFFFF5722),
                icon = Icons.Default.LiveTv,
                onClick = { onSourceSelected(MediaSourceType.TV) }
            )
        }

        // Right: Real Live Time of the Radio / Device with AM / PM
        var liveTime by remember {
            mutableStateOf(SimpleDateFormat("hh:mm", Locale.getDefault()).format(Date()))
        }
        var liveAmPm by remember {
            mutableStateOf(SimpleDateFormat("a", Locale.US).format(Date()).uppercase(Locale.US))
        }

        LaunchedEffect(Unit) {
            while (true) {
                val now = Date()
                liveTime = SimpleDateFormat("hh:mm", Locale.getDefault()).format(now)
                liveAmPm = SimpleDateFormat("a", Locale.US).format(now).uppercase(Locale.US)
                kotlinx.coroutines.delay(1000L)
            }
        }

        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(end = 8.dp)
        ) {
            Text(
                text = liveTime,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                color = TextPrimary
            )
            Text(
                text = liveAmPm,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.Monospace,
                color = NeonCyan,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
    }
}

@Composable
fun SourceNavTab(
    title: String,
    isSelected: Boolean,
    accentColor: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = if (isSelected) accentColor else TextSecondary,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = if (isSelected) TextPrimary else TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Box(
            modifier = Modifier
                .width(50.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (isSelected) accentColor else Color.Transparent)
        )
    }
}

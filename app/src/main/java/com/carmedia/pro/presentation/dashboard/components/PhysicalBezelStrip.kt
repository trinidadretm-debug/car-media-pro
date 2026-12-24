package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carmedia.pro.core.theme.*

@Composable
fun PhysicalBezelStrip(
    onVolDown: () -> Unit,
    onVolUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isHazardOn by remember { mutableStateOf(false) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(BezelBackground)
            .border(1.dp, Color(0x1AFFFFFF), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left VOL -, VOL +
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BezelTextButton("VOL —", onClick = onVolDown)
            BezelTextButton("VOL +", onClick = onVolUp)
        }

        // Center A/C, Vent, Hazard Triangle
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(BezelButtonBackground)
                    .border(1.dp, BezelButtonBorder, RoundedCornerShape(6.dp))
                    .clickable { }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Air,
                    contentDescription = "A/C",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }

            // Hazard Button (Red Triangle with glow)
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isHazardOn) HazardRed else Color(0xFF331111))
                    .border(1.dp, HazardRed, RoundedCornerShape(6.dp))
                    .clickable { isHazardOn = !isHazardOn }
                    .shadow(if (isHazardOn) 12.dp else 0.dp, spotColor = HazardRed)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = "Hazard Warning",
                    tint = if (isHazardOn) Color.White else HazardRed,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Right MAP, NAV, FAV, MEDIA, SETUP
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BezelTextButton("MAP", onClick = {})
            BezelTextButton("NAV", onClick = {})
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(BezelButtonBackground)
                    .border(1.dp, BezelButtonBorder, RoundedCornerShape(6.dp))
                    .clickable { }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = "Fav",
                    tint = TextSecondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            BezelTextButton("MEDIA", isSelected = true, onClick = {})
            BezelTextButton("SETUP", onClick = {})
        }
    }
}

@Composable
fun BezelTextButton(
    label: String,
    isSelected: Boolean = false,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) Color(0xFF261D33) else BezelButtonBackground)
            .border(1.dp, if (isSelected) NeonPurple else BezelButtonBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = if (isSelected) NeonPurple else TextSecondary
        )
    }
}

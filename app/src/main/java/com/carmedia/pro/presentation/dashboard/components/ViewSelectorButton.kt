package com.carmedia.pro.presentation.dashboard.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.carmedia.pro.core.theme.TextMuted
import com.carmedia.pro.core.theme.TextPrimary
import com.carmedia.pro.core.theme.TextSecondary

/** Una vista elegible en [ViewSelectorButton]. [accent] sustituye el color de la tarjeta (p. ej. amarillo en Favoritos). */
data class ViewOption(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val count: Int? = null,
    val accent: Color? = null
)

/**
 * Selector de vista compacto para la pantalla del coche: un solo botón grande que muestra la vista actual y abre un
 * menú con opciones grandes (ícono, nombre y cantidad). Sustituye a las filas de pestañas pequeñas.
 */
@Composable
fun ViewSelectorButton(
    options: List<ViewOption>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    accent: Color,
    modifier: Modifier = Modifier,
    /** Avisa al abrir/cerrar el menú (p. ej. para que un panel no se oculte solo mientras se elige). */
    onOpenChange: (Boolean) -> Unit = {}
) {
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(open) { onOpenChange(open) }
    val current = options.firstOrNull { it.key == selectedKey } ?: options.first()
    val currentAccent = current.accent ?: accent

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.10f))
                .border(1.dp, currentAccent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                .clickable { open = true }
                .padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(current.icon, contentDescription = null, tint = currentAccent, modifier = Modifier.size(22.dp))
            // Nombre + cantidad ocupan todo el espacio libre (antes lo compartían con un relleno y "Artistas" se cortaba)
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = current.label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                current.count?.let { Text(text = "($it)", fontSize = 13.sp, color = currentAccent, maxLines = 1, softWrap = false) }
            }
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Elegir vista",
                tint = TextSecondary,
                modifier = Modifier.size(28.dp)
            )
        }

        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(Color(0xFF161A26))
        ) {
            options.forEach { option ->
                val isSelected = option.key == current.key
                val itemAccent = option.accent ?: accent
                DropdownMenuItem(
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = option.label,
                                fontSize = 17.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) itemAccent else TextPrimary
                            )
                            option.count?.let { Text(text = "($it)", fontSize = 14.sp, color = TextMuted) }
                        }
                    },
                    leadingIcon = {
                        Icon(
                            option.icon,
                            contentDescription = null,
                            tint = if (isSelected) itemAccent else TextSecondary,
                            modifier = Modifier.size(26.dp)
                        )
                    },
                    onClick = {
                        open = false
                        onSelect(option.key)
                    },
                    modifier = Modifier
                        .height(56.dp)
                        .widthIn(min = 240.dp)
                        .background(if (isSelected) itemAccent.copy(alpha = 0.08f) else Color.Transparent)
                )
            }
        }
    }
}

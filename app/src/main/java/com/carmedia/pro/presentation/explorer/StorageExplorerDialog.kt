package com.carmedia.pro.presentation.explorer

import android.content.Context
import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.carmedia.pro.core.theme.*
import java.io.File

/**
 * Diálogo de exploración de almacenamiento y carpetas USB / Memoria interna.
 * Permite navegar directorios y cargar carpetas completas con todas sus subcarpetas.
 */
@Composable
fun StorageExplorerDialog(
    isVideo: Boolean,
    onImportDirectory: (File) -> Unit,
    onOpenSystemPicker: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accentColor = if (isVideo) NeonGreen else NeonCyan
    val titleText = if (isVideo) "EXPLORADOR DE VIDEOS (CARPETAS / USB)" else "EXPLORADOR DE MÚSICA (CARPETAS / USB)"

    // Directorios base detectados (Interno, USBs, Descargas, etc.)
    val quickLocations = remember { getStorageLocations(context) }
    var currentDirectory by remember { mutableStateOf(quickLocations.firstOrNull()?.file ?: Environment.getExternalStorageDirectory()) }

    // Listado de archivos y subdirectorios de la carpeta actual
    // Se lee en segundo plano: una carpeta de USB con miles de archivos congelaba la interfaz
    val fileList by produceState(initialValue = emptyList<File>(), currentDirectory) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val list = currentDirectory.listFiles() ?: emptyArray()
                list.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    val audioExtensions = remember { setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "wma", "opus") }
    val videoExtensions = remember { setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "flv", "3gp", "ts") }
    val targetExtensions = if (isVideo) videoExtensions else audioExtensions

    // Contar archivos multimedia en la carpeta actual y en sus subcarpetas
    val mediaFilesCount = remember(fileList, isVideo) {
        // Solo por extensión: isFile hace una llamada al sistema de archivos por cada elemento (lento en USB)
        fileList.count { it.extension.lowercase() in targetExtensions }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.90f)
                .border(1.5.dp, accentColor.copy(alpha = 0.8f), RoundedCornerShape(16.dp)),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F121C)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // 1. Cabecera principal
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
                                .clip(RoundedCornerShape(8.dp))
                                .background(accentColor.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isVideo) Icons.Default.VideoLibrary else Icons.Default.FolderSpecial,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = titleText,
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = "Seleccione una carpeta para cargar con todas sus subcarpetas y contenidos",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = TextMuted)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 2. Accesos directos a memorias y USBs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickLocations.forEach { loc ->
                        val isSelected = currentDirectory.absolutePath.startsWith(loc.file.absolutePath)
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) accentColor.copy(alpha = 0.25f) else Color(0xFF1E2333),
                            border = if (isSelected) BorderStroke(1.dp, accentColor) else BorderStroke(1.dp, Color(0xFF2D354D)),
                            modifier = Modifier.clickable {
                                if (loc.file.exists() && loc.file.canRead()) {
                                    currentDirectory = loc.file
                                }
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = loc.icon,
                                    contentDescription = null,
                                    tint = if (isSelected) accentColor else TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = loc.label,
                                    color = if (isSelected) Color.White else TextSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3. Barra de ruta actual (Breadcrumb) y navegación hacia arriba
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF161B28)),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = currentDirectory.absolutePath,
                                color = TextPrimary,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Botón de subir un nivel (..)
                        val parent = currentDirectory.parentFile
                        if (parent != null && parent.canRead()) {
                            TextButton(
                                onClick = { currentDirectory = parent },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Subir", tint = accentColor, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("SUBIR", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 4. BOTÓN PRINCIPAL DE ACCIÓN: Cargar carpeta actual con todas sus subcarpetas
                Button(
                    onClick = {
                        onImportDirectory(currentDirectory)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DriveFolderUpload,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "CARGAR ESTA CARPETA Y TODAS SUS SUBCARPETAS",
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 5. Lista de contenidos de la carpeta actual
                Text(
                    text = "CONTENIDO DE LA CARPETA (${fileList.size} ELEMENTOS, $mediaFilesCount ARCHIVOS MULTIMEDIA):",
                    color = TextMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )

                Spacer(modifier = Modifier.height(6.dp))

                if (fileList.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF090B10), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Carpeta vacía o sin permisos de lectura",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(Color(0xFF090B10), RoundedCornerShape(8.dp))
                            .padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(items = fileList, key = { it.absolutePath }) { file ->
                            val isDir = file.isDirectory
                            val isMedia = !isDir && file.extension.lowercase() in targetExtensions

                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isDir) Color(0xFF141926) else if (isMedia) Color(0xFF121E1C) else Color(0xFF0E1017),
                                border = if (isDir) BorderStroke(0.5.dp, Color(0xFF283248)) else null,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = isDir) {
                                        if (isDir && file.canRead()) {
                                            currentDirectory = file
                                        }
                                    }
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
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isDir -> Icons.Default.Folder
                                                isMedia && isVideo -> Icons.Default.PlayCircleOutline
                                                isMedia -> Icons.Default.Audiotrack
                                                else -> Icons.Default.InsertDriveFile
                                            },
                                            contentDescription = null,
                                            tint = when {
                                                isDir -> Color(0xFFFFB300)
                                                isMedia -> accentColor
                                                else -> TextMuted
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = file.name,
                                                color = if (isDir) TextPrimary else if (isMedia) Color.White else TextMuted,
                                                fontSize = 12.sp,
                                                fontWeight = if (isDir || isMedia) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isDir) "Carpeta / Toca para abrir" else "${formatFileSize(file.length())} • ${file.extension.uppercase()}",
                                                color = TextMuted,
                                                fontSize = 9.5.sp
                                            )
                                        }
                                    }

                                    // Botón directo para importar esa subcarpeta específica
                                    if (isDir) {
                                        OutlinedButton(
                                            onClick = {
                                                onImportDirectory(file)
                                                onDismiss()
                                            },
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.5f)),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = accentColor, modifier = Modifier.size(12.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("CARGAR CARPETA", color = accentColor, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 6. Pie con botón para abrir selector de sistema (con try/catch seguro)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onOpenSystemPicker,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Usar selector de archivos del sistema", color = TextSecondary, fontSize = 11.sp)
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextMuted),
                        border = BorderStroke(1.dp, Color(0xFF333B50))
                    ) {
                        Text("CANCELAR", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

private data class StorageLocation(
    val label: String,
    val file: File,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private fun getStorageLocations(context: Context): List<StorageLocation> {
    val list = mutableListOf<StorageLocation>()

    // 1. Memoria interna raíz
    val internal = Environment.getExternalStorageDirectory()
    if (internal.exists()) {
        list.add(StorageLocation("Memoria Interna", internal, Icons.Default.PhoneAndroid))
    }

    // 2. Carpetas habituales
    val music = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
    if (music.exists()) list.add(StorageLocation("Música", music, Icons.Default.LibraryMusic))

    val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
    if (movies.exists()) list.add(StorageLocation("Videos", movies, Icons.Default.VideoLibrary))

    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    if (downloads.exists()) list.add(StorageLocation("Descargas", downloads, Icons.Default.Download))

    val dcim = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM)
    if (dcim.exists()) list.add(StorageLocation("DCIM", dcim, Icons.Default.CameraAlt))

    // 3. Detección de Memorias USB / Almacenamiento OTG Externo
    try {
        val storageRoot = File("/storage")
        if (storageRoot.exists() && storageRoot.isDirectory) {
            val sub = storageRoot.listFiles() ?: emptyArray()
            for (f in sub) {
                if (f.isDirectory && f.canRead() && !f.name.equals("emulated", ignoreCase = true) && !f.name.equals("self", ignoreCase = true)) {
                    list.add(StorageLocation("USB: ${f.name}", f, Icons.Default.Usb))
                }
            }
        }
    } catch (e: Exception) { android.util.Log.w("CarMediaPro", "No se pudo listar almacenamiento externo", e) }

    try {
        val mnt = File("/mnt/media_rw")
        if (mnt.exists() && mnt.isDirectory) {
            val sub = mnt.listFiles() ?: emptyArray()
            for (f in sub) {
                if (f.isDirectory && f.canRead()) {
                    list.add(StorageLocation("USB /mnt: ${f.name}", f, Icons.Default.Usb))
                }
            }
        }
    } catch (e: Exception) { android.util.Log.w("CarMediaPro", "No se pudo listar almacenamiento externo", e) }

    return list
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> "%.2f GB".format(gb)
        mb >= 1.0 -> "%.1f MB".format(mb)
        kb >= 1.0 -> "%.0f KB".format(kb)
        else -> "$bytes B"
    }
}

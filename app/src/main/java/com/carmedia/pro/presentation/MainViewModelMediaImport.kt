package com.carmedia.pro.presentation

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.carmedia.pro.CarMediaApp
import com.carmedia.pro.core.parser.M3UParser
import com.carmedia.pro.core.playback.MediaSourceManager
import com.carmedia.pro.core.playback.MediaSourceType
import com.carmedia.pro.core.playback.NowPlayingState
import com.carmedia.pro.core.vehicle.VehicleControlManager
import com.carmedia.pro.data.model.CanBusEvent
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.data.model.VideoItem
import com.carmedia.pro.data.repository.MediaRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.net.URL
import android.content.Context
import android.media.AudioManager
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import kotlin.math.roundToInt

// Importación y escaneo de medios (USB, carpetas, selector del sistema, carátulas y duraciones).
// Separado de MainViewModel.kt para que sea más fácil de mantener; son extensiones del mismo ViewModel.

fun MainViewModel.normalizeMediaKey(uriStr: String): String {
    val trimmed = uriStr.trim()
    return try {
        if (trimmed.startsWith("file://", ignoreCase = true)) {
            val parsed = android.net.Uri.parse(trimmed).path ?: trimmed.substring(7)
            java.io.File(parsed).path.replace('\\', '/').lowercase()
        } else if (trimmed.startsWith("/")) {
            java.io.File(trimmed).path.replace('\\', '/').lowercase()
        } else {
            trimmed.lowercase()
        }
    } catch (e: Exception) {
        trimmed.lowercase()
    }
}

/**
 * Limpia duplicados que puedan existir previamente en la base de datos
 */
fun MainViewModel.deduplicateMediaDatabase() {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            // 1. Canciones: Eliminar pistas demo heredadas si existieran
            val allSongs = repository.getAllSongsSync()
            val demoSongIds = allSongs.filter {
                it.id in listOf("song_1", "song_2", "song_3", "song_4", "song_5") ||
                        it.audioUri.contains("soundhelix.com")
            }.map { it.id }
            if (demoSongIds.isNotEmpty()) {
                repository.deleteSongsByIds(demoSongIds)
            }

            val remainingSongs = repository.getAllSongsSync()
            val duplicateSongIds = mutableListOf<String>()
            val songGroups = remainingSongs.groupBy { normalizeMediaKey(it.audioUri) }
            for ((_, group) in songGroups) {
                if (group.size > 1) {
                    val best = group.sortedWith(
                        compareByDescending<Song> { it.isFavorite }
                            .thenByDescending { !it.albumArtUri.isNullOrBlank() }
                    ).first()
                    group.filter { it.id != best.id }.forEach { duplicateSongIds.add(it.id) }
                }
            }
            if (duplicateSongIds.isNotEmpty()) {
                repository.deleteSongsByIds(duplicateSongIds)
            }

            // 2. Videos: Eliminar duplicados
            val allVideos = repository.getAllVideosSync()
            val duplicateVideoIds = mutableListOf<String>()
            val videoGroups = allVideos.groupBy { normalizeMediaKey(it.videoUri) }
            for ((_, group) in videoGroups) {
                if (group.size > 1) {
                    val best = group.sortedWith(
                        compareByDescending<VideoItem> { !it.thumbnailUrl.isNullOrBlank() }
                    ).first()
                    group.filter { it.id != best.id }.forEach { duplicateVideoIds.add(it.id) }
                }
            }
            if (duplicateVideoIds.isNotEmpty()) {
                repository.deleteVideosByIds(duplicateVideoIds)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}

fun MainViewModel.clearMusicLibrary() {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            if (mediaSourceManager.nowPlaying.value.sourceType == MediaSourceType.MUSIC) {
                // ExoPlayer solo puede usarse desde el hilo principal
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    mediaSourceManager.stop()
                }
            }
            repository.clearSongs()
            importStatusMessage.value = "Biblioteca de música vaciada correctamente"
        } catch (e: Exception) {
            e.printStackTrace()
            importStatusMessage.value = "Error al vaciar biblioteca de música"
        }
    }
}

fun MainViewModel.clearVideoLibrary() {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            if (mediaSourceManager.nowPlaying.value.sourceType == MediaSourceType.VIDEO) {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                    mediaSourceManager.stop()
                }
            }
            repository.clearVideos()
            importStatusMessage.value = "Biblioteca de videos vaciada correctamente"
        } catch (e: Exception) {
            e.printStackTrace()
            importStatusMessage.value = "Error al vaciar biblioteca de videos"
        }
    }
}

/**
 * Importa una carpeta completa con todas sus subcarpetas y archivos contenidos
 * Omitiendo de forma estricta cualquier archivo que ya se encuentre cargado.
 */
fun MainViewModel.importMediaFromDirectory(directory: java.io.File, isVideo: Boolean, context: android.content.Context) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        isImporting.value = true
        importStatusMessage.value = "Escaneando carpeta y subcarpetas..."
        try {
            val audioExts = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "wma", "opus")
            val videoExts = setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "flv", "3gp", "ts")
            val exts = if (isVideo) videoExts else audioExts

            val matchedFiles = mutableListOf<java.io.File>()
            try {
                directory.walkTopDown()
                    .filter { it.isFile && it.extension.lowercase() in exts }
                    .forEach { matchedFiles.add(it) }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            if (isVideo) {
                val existingVideos = repository.getAllVideosSync()
                val existingKeys = existingVideos.map { normalizeMediaKey(it.videoUri) }.toMutableSet()
                var skippedCount = 0
                val newVideos = mutableListOf<VideoItem>()

                for (file in matchedFiles) {
                    try {
                        val uriStr = android.net.Uri.fromFile(file).toString()
                        val key = normalizeMediaKey(uriStr)
                        if (existingKeys.contains(key)) {
                            skippedCount++
                            continue
                        }
                        existingKeys.add(key)

                        val title = file.nameWithoutExtension
                        val durationText = getFastMediaDuration(file) ?: "03:00"

                        val thumbPath = try {
                            val bitmap = android.media.ThumbnailUtils.createVideoThumbnail(
                                file.absolutePath,
                                android.provider.MediaStore.Images.Thumbnails.MINI_KIND
                            )
                            if (bitmap != null) {
                                // Nombre por ruta completa (dos videos con igual nombre en carpetas distintas ya no
                                // comparten miniatura) y en filesDir, que el sistema no vacía como cacheDir
                                val thumbDir = java.io.File(context.filesDir, "video_thumbs").apply { if (!exists()) mkdirs() }
                                val thumbFile = java.io.File(thumbDir, "vthumb_${key.hashCode().toUInt()}.jpg")
                                java.io.FileOutputStream(thumbFile).use { out ->
                                    bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, out)
                                }
                                thumbFile.absolutePath
                            } else uriStr
                        } catch (e: Exception) {
                            uriStr
                        }

                        val deterministicId = "vid_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                        newVideos.add(
                            VideoItem(
                                id = deterministicId,
                                title = title,
                                durationText = durationText,
                                videoUri = uriStr,
                                thumbnailUrl = thumbPath,
                                channelOrSub = file.parentFile?.name ?: "USB / Local",
                                viewsText = "Local",
                                isRecommended = true
                            )
                        )
                    } catch (t: Throwable) {
                        t.printStackTrace()
                    }
                }

                if (newVideos.isNotEmpty()) {
                    repository.insertVideos(newVideos)
                    importStatusMessage.value = if (skippedCount > 0) {
                        "Se cargaron ${newVideos.size} videos nuevos ($skippedCount ya estaban cargados)"
                    } else {
                        "Se cargaron ${newVideos.size} videos de '${directory.name}' y sus subcarpetas"
                    }
                } else {
                    importStatusMessage.value = if (skippedCount > 0) {
                        "Todos los videos encontrados ($skippedCount) ya estaban cargados"
                    } else {
                        "No se encontraron videos en la carpeta seleccionada"
                    }
                }
            } else {
                val existingSongs = repository.getAllSongsSync()
                val existingKeys = existingSongs.map { normalizeMediaKey(it.audioUri) }.toMutableSet()
                var skippedCount = 0
                val newSongs = mutableListOf<Song>()
                val artDir = java.io.File(context.filesDir, "album_art").apply { if (!exists()) mkdirs() }
                val folderArtMap = mutableMapOf<String, String?>()

                for (file in matchedFiles) {
                    try {
                        val uriStr = android.net.Uri.fromFile(file).toString()
                        val key = normalizeMediaKey(uriStr)
                        if (existingKeys.contains(key)) {
                            skippedCount++
                            continue
                        }
                        existingKeys.add(key)

                        var title = file.nameWithoutExtension
                        var artist = file.parentFile?.name ?: "Desconocido"
                        var album = directory.name
                        var durationSec = 180
                        var artPath: String? = null

                        val retriever = android.media.MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(file.absolutePath)
                            val metaTitle = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
                            if (!metaTitle.isNullOrBlank()) title = metaTitle.trim()

                            val metaArtist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
                            if (!metaArtist.isNullOrBlank()) artist = metaArtist.trim()

                            val metaAlbum = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
                            if (!metaAlbum.isNullOrBlank()) album = metaAlbum.trim()

                            val durationStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                            val durMs = durationStr?.toLongOrNull() ?: 180000L
                            durationSec = (durMs / 1000L).toInt().coerceAtLeast(1)

                            val picture = retriever.embeddedPicture
                            if (picture != null) {
                                val hash = file.absolutePath.hashCode().toUInt()
                                val artFile = java.io.File(artDir, "art_$hash.jpg")
                                if (!artFile.exists() || artFile.length() == 0L) {
                                    artFile.writeBytes(picture)
                                }
                                artPath = artFile.absolutePath
                            }
                        } catch (e: Exception) {
                        } finally {
                            try { retriever.release() } catch (e: Exception) { /* liberar recursos: un fallo aquí no afecta */ }
                        }

                        // Si no tiene carátula integrada, buscar cover.jpg / folder.jpg en la carpeta contenedora
                        if (artPath == null) {
                            val parentPath = file.parent ?: ""
                            artPath = folderArtMap.getOrPut(parentPath) {
                                file.parentFile?.listFiles()?.firstOrNull { f ->
                                    f.isFile && f.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") &&
                                    (f.nameWithoutExtension.lowercase() in setOf("cover", "folder", "album", "front", "art", "albumart"))
                                }?.absolutePath
                            }
                        }

                        val deterministicId = "song_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                        newSongs.add(
                            Song(
                                id = deterministicId,
                                title = title,
                                artist = artist,
                                album = album,
                                durationSeconds = durationSec,
                                audioUri = uriStr,
                                albumArtUri = artPath,
                                genre = "USB / Local",
                                year = "Local"
                            )
                        )
                    } catch (t: Throwable) {
                        t.printStackTrace()
                    }
                }

                if (newSongs.isNotEmpty()) {
                    repository.insertSongs(newSongs)
                    importStatusMessage.value = if (skippedCount > 0) {
                        "Se cargaron ${newSongs.size} canciones nuevas ($skippedCount ya estaban cargadas)"
                    } else {
                        "Se cargaron ${newSongs.size} canciones con sus carátulas"
                    }
                } else {
                    importStatusMessage.value = if (skippedCount > 0) {
                        "Todas las canciones encontradas ($skippedCount) ya estaban cargadas"
                    } else {
                        "No se encontraron canciones en la carpeta seleccionada"
                    }
                }
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            importStatusMessage.value = "Error al escanear carpeta: ${t.message}"
        } finally {
            isImporting.value = false
        }
    }
}

/**
 * Guarda el permiso de lectura de lo elegido con el selector del sistema para que siga disponible al reiniciar.
 * Antes se ignoraba el fallo: los archivos aparecían en la lista pero luego no se podían reproducir (sin imagen ni sonido).
 */
private val PERMISSION_WARNING =
    ". Atención: Android no permitió guardar el acceso; al reiniciar la app pueden no reproducirse. " +
        "Use mejor las carpetas del explorador (Memoria Interna / USB)."

private fun MainViewModel.persistReadPermission(context: android.content.Context, uri: android.net.Uri): Boolean =
    try {
        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        true
    } catch (e: Exception) {
        android.util.Log.w("CarMediaPro", "No se pudo guardar el permiso de lectura de $uri", e)
        false
    }

/**
 * Importa desde selector de árbol de directorios del sistema (Storage Access Framework)
 * Omitiendo de forma estricta cualquier archivo que ya se encuentre cargado.
 */
fun MainViewModel.importFromTreeUri(treeUri: android.net.Uri, isVideo: Boolean, context: android.content.Context) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        isImporting.value = true
        importStatusMessage.value = "Escaneando carpeta del sistema..."
        try {
            val permissionSaved = persistReadPermission(context, treeUri)

            val rootDoc = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, treeUri)
            if (rootDoc != null && rootDoc.isDirectory) {
                val audioExts = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "wma", "opus")
                val videoExts = setOf("mp4", "mkv", "avi", "mov", "wmv", "webm", "flv", "3gp", "ts")
                val exts = if (isVideo) videoExts else audioExts

                val docFiles = mutableListOf<androidx.documentfile.provider.DocumentFile>()
                fun scanDoc(dir: androidx.documentfile.provider.DocumentFile) {
                    val children = dir.listFiles()
                    for (item in children) {
                        if (item.isDirectory) {
                            scanDoc(item)
                        } else if (item.isFile) {
                            val name = item.name ?: ""
                            val ext = name.substringAfterLast('.', "").lowercase()
                            if (ext in exts) {
                                docFiles.add(item)
                            }
                        }
                    }
                }
                scanDoc(rootDoc)

                if (isVideo) {
                    val existingVideos = repository.getAllVideosSync()
                    val existingKeys = existingVideos.map { normalizeMediaKey(it.videoUri) }.toMutableSet()
                    var skippedCount = 0
                    val newVideos = mutableListOf<VideoItem>()

                    for (doc in docFiles) {
                        val uriStr = doc.uri.toString()
                        val key = normalizeMediaKey(uriStr)
                        if (existingKeys.contains(key)) {
                            skippedCount++
                            continue
                        }
                        existingKeys.add(key)
                        val deterministicId = "vid_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                        newVideos.add(
                            VideoItem(
                                id = deterministicId,
                                title = (doc.name ?: "Video").substringBeforeLast('.'),
                                durationText = "03:00",
                                videoUri = uriStr,
                                thumbnailUrl = null,
                                channelOrSub = rootDoc.name ?: "USB / Carpeta",
                                viewsText = "Local",
                                isRecommended = true
                            )
                        )
                    }
                    if (newVideos.isNotEmpty()) {
                        repository.insertVideos(newVideos)
                        importStatusMessage.value = if (skippedCount > 0) {
                            "Se cargaron ${newVideos.size} videos nuevos ($skippedCount ya estaban cargados)"
                        } else {
                            "Se cargaron ${newVideos.size} videos de la carpeta"
                        }
                    } else {
                        importStatusMessage.value = if (skippedCount > 0) {
                            "Todos los videos encontrados ($skippedCount) ya estaban cargados"
                        } else {
                            "No se encontraron videos compatibles"
                        }
                    }
                } else {
                    val existingSongs = repository.getAllSongsSync()
                    val existingKeys = existingSongs.map { normalizeMediaKey(it.audioUri) }.toMutableSet()
                    var skippedCount = 0
                    val newSongs = mutableListOf<Song>()
                    val artDir = java.io.File(context.filesDir, "album_art").apply { if (!exists()) mkdirs() }

                    for (doc in docFiles) {
                        try {
                            val uriStr = doc.uri.toString()
                            val key = normalizeMediaKey(uriStr)
                            if (existingKeys.contains(key)) {
                                skippedCount++
                                continue
                            }
                            existingKeys.add(key)

                            var title = (doc.name ?: "Canción").substringBeforeLast('.')
                            var artist = rootDoc.name ?: "USB / Local"
                            var album = "Carpeta Local"
                            var durationSec = 180
                            var artPath: String? = null

                            val retriever = android.media.MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(context, doc.uri)
                                val metaTitle = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)
                                if (!metaTitle.isNullOrBlank()) title = metaTitle.trim()

                                val metaArtist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)
                                if (!metaArtist.isNullOrBlank()) artist = metaArtist.trim()

                                val metaAlbum = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)
                                if (!metaAlbum.isNullOrBlank()) album = metaAlbum.trim()

                                val durationStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                                val durMs = durationStr?.toLongOrNull() ?: 180000L
                                durationSec = (durMs / 1000L).toInt().coerceAtLeast(1)

                                val picture = retriever.embeddedPicture
                                if (picture != null) {
                                    val hash = doc.uri.toString().hashCode().toUInt()
                                    val artFile = java.io.File(artDir, "art_$hash.jpg")
                                    if (!artFile.exists() || artFile.length() == 0L) {
                                        artFile.writeBytes(picture)
                                    }
                                    artPath = artFile.absolutePath
                                }
                            } catch (e: Exception) {
                            } finally {
                                try { retriever.release() } catch (e: Exception) { /* liberar recursos: un fallo aquí no afecta */ }
                            }

                            val deterministicId = "song_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                            newSongs.add(
                                Song(
                                    id = deterministicId,
                                    title = title,
                                    artist = artist,
                                    album = album,
                                    durationSeconds = durationSec,
                                    audioUri = uriStr,
                                    albumArtUri = artPath,
                                    genre = "USB / Local",
                                    year = "Local"
                                )
                            )
                        } catch (t: Throwable) {
                            t.printStackTrace()
                        }
                    }

                    if (newSongs.isNotEmpty()) {
                        repository.insertSongs(newSongs)
                        importStatusMessage.value = if (skippedCount > 0) {
                            "Se cargaron ${newSongs.size} canciones nuevas ($skippedCount ya estaban cargadas)"
                        } else {
                            "Se cargaron ${newSongs.size} canciones de la carpeta"
                        }
                    } else {
                        importStatusMessage.value = if (skippedCount > 0) {
                            "Todas las canciones encontradas ($skippedCount) ya estaban cargadas"
                        } else {
                            "No se encontraron canciones compatibles"
                        }
                    }
                }
            }
            if (!permissionSaved) {
                importStatusMessage.value = (importStatusMessage.value ?: "") + PERMISSION_WARNING
            }
        } catch (t: Throwable) {
            t.printStackTrace()
            importStatusMessage.value = "Error al leer carpeta: ${t.message}"
        } finally {
            isImporting.value = false
        }
    }
}

fun MainViewModel.importSongsFromUris(uris: List<android.net.Uri>, context: android.content.Context) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        var permissionFailures = 0
        val existingSongs = repository.getAllSongsSync()
        val existingKeys = existingSongs.map { normalizeMediaKey(it.audioUri) }.toMutableSet()
        var skippedCount = 0
        val newSongs = mutableListOf<Song>()
        for (uri in uris) {
            try {
                val uriStr = uri.toString()
                val key = normalizeMediaKey(uriStr)
                if (existingKeys.contains(key)) {
                    skippedCount++
                    continue
                }
                existingKeys.add(key)

                if (!persistReadPermission(context, uri)) permissionFailures++

                var title = getFileNameFromUri(context, uri) ?: "Pista Musical"
                var artist = "Desconocido"
                var album = "Álbum Local"
                var durationSec = 180
                var artUri: String? = null

                try {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE) ?: title
                        artist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: artist
                        album = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: album
                        val durationStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                        durationSec = ((durationStr?.toLongOrNull() ?: 180000L) / 1000L).toInt()
                        artUri = extractAudioAlbumArt(retriever, context)
                    } finally {
                        try { retriever.release() } catch (e: Exception) { /* liberar recursos: un fallo aquí no afecta */ }
                    }
                } catch (t: Throwable) { }

                val deterministicId = "song_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                newSongs.add(
                    Song(
                        id = deterministicId,
                        title = title,
                        artist = artist,
                        album = album,
                        durationSeconds = durationSec,
                        audioUri = uriStr,
                        albumArtUri = artUri,
                        genre = "USB / Local",
                        year = "Local"
                    )
                )
            } catch (t: Throwable) {
                t.printStackTrace()
            }
        }

        if (newSongs.isNotEmpty()) {
            repository.insertSongs(newSongs)
            importStatusMessage.value = if (skippedCount > 0) {
                "Se cargaron ${newSongs.size} canciones nuevas ($skippedCount ya estaban cargadas)"
            } else {
                "Se cargaron ${newSongs.size} canciones"
            }
        } else if (skippedCount > 0) {
            importStatusMessage.value = "Todas las canciones seleccionadas ($skippedCount) ya estaban cargadas"
        }
        if (permissionFailures > 0) {
            importStatusMessage.value = (importStatusMessage.value ?: "") + PERMISSION_WARNING
        }
    }
}

fun MainViewModel.importVideosFromUris(uris: List<android.net.Uri>, context: android.content.Context) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        var permissionFailures = 0
        val existingVideos = repository.getAllVideosSync()
        val existingKeys = existingVideos.map { normalizeMediaKey(it.videoUri) }.toMutableSet()
        var skippedCount = 0
        val newVideos = mutableListOf<VideoItem>()
        for (uri in uris) {
            try {
                val uriStr = uri.toString()
                val key = normalizeMediaKey(uriStr)
                if (existingKeys.contains(key)) {
                    skippedCount++
                    continue
                }
                existingKeys.add(key)

                if (!persistReadPermission(context, uri)) permissionFailures++

                var title = getFileNameFromUri(context, uri) ?: "Video Local"
                var durationText = "03:00"

                try {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        title = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE) ?: title
                        val durationStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                        val durationMs = durationStr?.toLongOrNull() ?: 120000L
                        val minutes = durationMs / 1000 / 60
                        val seconds = (durationMs / 1000) % 60
                        durationText = "%02d:%02d".format(minutes, seconds)
                    } finally {
                        try { retriever.release() } catch (e: Exception) { /* liberar recursos: un fallo aquí no afecta */ }
                    }
                } catch (t: Throwable) { }

                val deterministicId = "vid_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                newVideos.add(
                    VideoItem(
                        id = deterministicId,
                        title = title,
                        durationText = durationText,
                        videoUri = uriStr,
                        thumbnailUrl = null,
                        channelOrSub = "USB / Almacenamiento",
                        viewsText = "Local",
                        isRecommended = true
                    )
                )
            } catch (t: Throwable) {
                t.printStackTrace()
            }
        }

        if (newVideos.isNotEmpty()) {
            repository.insertVideos(newVideos)
            importStatusMessage.value = if (skippedCount > 0) {
                "Se cargaron ${newVideos.size} videos nuevos ($skippedCount ya estaban cargados)"
            } else {
                "Se cargaron ${newVideos.size} videos"
            }
        } else if (skippedCount > 0) {
            importStatusMessage.value = "Todos los videos seleccionados ($skippedCount) ya estaban cargados"
        }
        if (permissionFailures > 0) {
            importStatusMessage.value = (importStatusMessage.value ?: "") + PERMISSION_WARNING
        }
    }
}

fun MainViewModel.scanDeviceAudio(context: android.content.Context) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val existingSongs = repository.getAllSongsSync()
        val existingKeys = existingSongs.map { normalizeMediaKey(it.audioUri) }.toMutableSet()
        val scannedSongs = mutableListOf<Song>()
        val projection = arrayOf(
            android.provider.MediaStore.Audio.Media._ID,
            android.provider.MediaStore.Audio.Media.TITLE,
            android.provider.MediaStore.Audio.Media.ARTIST,
            android.provider.MediaStore.Audio.Media.ALBUM,
            android.provider.MediaStore.Audio.Media.DURATION
        )
        val uri = android.provider.MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val selection = "${android.provider.MediaStore.Audio.Media.IS_MUSIC} != 0"
        try {
            context.contentResolver.query(uri, projection, selection, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Audio.Media.DURATION)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = android.content.ContentUris.withAppendedId(uri, id)
                    val uriStr = contentUri.toString()
                    val key = normalizeMediaKey(uriStr)
                    if (existingKeys.contains(key)) continue
                    existingKeys.add(key)

                    val title = cursor.getString(titleCol) ?: "Pista Musical"
                    val artist = cursor.getString(artistCol) ?: "Desconocido"
                    val album = cursor.getString(albumCol) ?: "Álbum Local"
                    val durationMs = cursor.getLong(durationCol)

                    val deterministicId = "song_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                    scannedSongs.add(
                        Song(
                            id = deterministicId,
                            title = title,
                            artist = artist,
                            album = album,
                            durationSeconds = (durationMs / 1000).toInt(),
                            audioUri = uriStr,
                            albumArtUri = null,
                            genre = "USB / Local",
                            year = "Local"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (scannedSongs.isNotEmpty()) {
            repository.insertSongs(scannedSongs)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                playSong(scannedSongs.first())
            }
        }
    }
}

fun MainViewModel.scanDeviceVideos(context: android.content.Context) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val existingVideos = repository.getAllVideosSync()
        val existingKeys = existingVideos.map { normalizeMediaKey(it.videoUri) }.toMutableSet()
        val scannedVideos = mutableListOf<VideoItem>()
        val projection = arrayOf(
            android.provider.MediaStore.Video.Media._ID,
            android.provider.MediaStore.Video.Media.TITLE,
            android.provider.MediaStore.Video.Media.DURATION,
            android.provider.MediaStore.Video.Media.DISPLAY_NAME
        )
        val uri = android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.TITLE)
                val durationCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DURATION)
                val nameCol = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val contentUri = android.content.ContentUris.withAppendedId(uri, id)
                    val uriStr = contentUri.toString()
                    val key = normalizeMediaKey(uriStr)
                    if (existingKeys.contains(key)) continue
                    existingKeys.add(key)

                    val title = cursor.getString(titleCol) ?: cursor.getString(nameCol) ?: "Video Local"
                    val durationMs = cursor.getLong(durationCol)
                    val minutes = durationMs / 1000 / 60
                    val seconds = (durationMs / 1000) % 60
                    val durationText = "%02d:%02d".format(minutes, seconds)

                    val deterministicId = "vid_" + java.util.UUID.nameUUIDFromBytes(key.toByteArray()).toString()
                    scannedVideos.add(
                        VideoItem(
                            id = deterministicId,
                            title = title,
                            durationText = durationText,
                            videoUri = uriStr,
                            thumbnailUrl = uriStr,
                            channelOrSub = "USB / Almacenamiento",
                            viewsText = "Local",
                            isRecommended = true
                        )
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (scannedVideos.isNotEmpty()) {
            repository.insertVideos(scannedVideos)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                playVideo(scannedVideos.first())
            }
        }
    }
}

private fun MainViewModel.extractVideoThumbnail(retriever: android.media.MediaMetadataRetriever, context: android.content.Context): String? {
    return try {
        val bitmap = retriever.getFrameAtTime(2000000, android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.frameAtTime
        if (bitmap != null) {
            val thumbFile = java.io.File(context.cacheDir, "thumb_${java.util.UUID.randomUUID()}.jpg")
            java.io.FileOutputStream(thumbFile).use { out ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, out)
            }
            thumbFile.absolutePath
        } else null
    } catch (e: Exception) {
        null
    }
}

private fun MainViewModel.extractAudioAlbumArt(retriever: android.media.MediaMetadataRetriever, context: android.content.Context, identifier: String? = null): String? {
    return try {
        val picture = retriever.embeddedPicture
        if (picture != null) {
            val artDir = java.io.File(context.filesDir, "album_art").apply { if (!exists()) mkdirs() }
            val fileName = if (!identifier.isNullOrEmpty()) "art_${identifier.hashCode().toUInt()}.jpg" else "art_${java.util.UUID.randomUUID()}.jpg"
            val artFile = java.io.File(artDir, fileName)
            if (!artFile.exists() || artFile.length() == 0L) {
                artFile.writeBytes(picture)
            }
            artFile.absolutePath
        } else null
    } catch (e: Exception) {
        null
    }
}

/**
 * Enriquecimiento automático en segundo plano para canciones existentes
 * que tengan carátula integrada en su archivo MP3/FLAC/M4A pero no tengan albumArtUri
 */
internal fun MainViewModel.autoEnrichMissingAlbumArt(context: android.content.Context) {
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            // Las canciones ya revisadas sin carátula se recuerdan para no volver a leerlas en cada arranque
            val artPrefs = context.getSharedPreferences("carmedia_art_scan", Context.MODE_PRIVATE)
            val alreadyChecked = artPrefs.getStringSet("checked_ids", emptySet()).orEmpty()
            val missingSongs = repository.getSongsMissingAlbumArt().filter { it.id !in alreadyChecked }
            if (missingSongs.isEmpty()) return@launch

            val artDir = java.io.File(context.filesDir, "album_art").apply { if (!exists()) mkdirs() }
            val updatedSongs = mutableListOf<Song>()
            val checkedNow = alreadyChecked.toMutableSet()

            for (song in missingSongs) {
                checkedNow.add(song.id)
                try {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        val uri = android.net.Uri.parse(song.audioUri)
                        if (uri.scheme == "content") {
                            retriever.setDataSource(context, uri)
                        } else {
                            val path = if (uri.scheme == "file") uri.path ?: song.audioUri else song.audioUri
                            val f = java.io.File(path)
                            if (f.exists()) {
                                retriever.setDataSource(f.absolutePath)
                            } else {
                                // USB desconectado: se volverá a intentar cuando el archivo esté disponible
                                checkedNow.remove(song.id)
                                continue
                            }
                        }

                        var artPath: String? = null
                        val picture = retriever.embeddedPicture
                        if (picture != null) {
                            val hash = song.audioUri.hashCode().toUInt()
                            val artFile = java.io.File(artDir, "art_$hash.jpg")
                            if (!artFile.exists() || artFile.length() == 0L) {
                                artFile.writeBytes(picture)
                            }
                            artPath = artFile.absolutePath
                        } else {
                            val uri = android.net.Uri.parse(song.audioUri)
                            val path = if (uri.scheme == "file") uri.path ?: song.audioUri else song.audioUri
                            val file = java.io.File(path)
                            if (file.exists()) {
                                val folderArt = file.parentFile?.listFiles()?.firstOrNull { f ->
                                    f.isFile && f.extension.lowercase() in setOf("jpg", "jpeg", "png", "webp") &&
                                    (f.nameWithoutExtension.lowercase() in setOf("cover", "folder", "album", "front", "art", "albumart"))
                                }
                                artPath = folderArt?.absolutePath
                            }
                        }

                        val metaArtist = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                        val metaAlbum = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
                        val metaTitle = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()

                        if (artPath != null || !metaArtist.isNullOrEmpty() || !metaAlbum.isNullOrEmpty()) {
                            updatedSongs.add(
                                song.copy(
                                    title = if (!metaTitle.isNullOrEmpty() && song.title == "Canción") metaTitle else song.title,
                                    artist = if (!metaArtist.isNullOrEmpty() && (song.artist == "Local" || song.artist == "USB / Local" || song.artist == "Desconocido")) metaArtist else song.artist,
                                    album = if (!metaAlbum.isNullOrEmpty() && (song.album == "Carpeta Local" || song.album == "Local" || song.album == "Álbum Local")) metaAlbum else song.album,
                                    albumArtUri = artPath ?: song.albumArtUri
                                )
                            )
                        }
                    } finally {
                        try { retriever.release() } catch (e: Exception) { /* liberar recursos: un fallo aquí no afecta */ }
                    }
                } catch (e: Exception) { android.util.Log.w("CarMediaPro", "No se pudo leer metadatos de ${song.audioUri}", e) }
            }

            if (updatedSongs.isNotEmpty()) {
                repository.insertSongs(updatedSongs)
            }
            artPrefs.edit().putStringSet("checked_ids", checkedNow).apply()
        } catch (t: Throwable) {
            t.printStackTrace()
        }
    }
}

private fun MainViewModel.getFileNameFromUri(context: android.content.Context, uri: android.net.Uri): String? {
    var name: String? = null
    if (uri.scheme == "content") {
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) {
                    name = it.getString(index)
                }
            }
        }
    }
    return name ?: uri.lastPathSegment
}

private fun MainViewModel.getFastMediaDuration(file: java.io.File): String? {
    return try {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            val durationStr = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
            val durationMs = durationStr?.toLongOrNull() ?: 180000L
            val minutes = durationMs / 1000 / 60
            val seconds = (durationMs / 1000) % 60
            "%02d:%02d".format(minutes, seconds)
        } finally {
            try { retriever.release() } catch (e: Exception) { /* liberar recursos: un fallo aquí no afecta */ }
        }
    } catch (t: Throwable) {
        null
    }
}

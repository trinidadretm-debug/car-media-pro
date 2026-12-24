package com.carmedia.pro.core.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.carmedia.pro.CarMediaApp
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.presentation.MainActivity
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Servicio multimedia único: expone el ExoPlayer compartido de la app mediante una MediaLibrarySession.
 * - Notificación multimedia en primer plano (gestionada por Media3) para reproducir en segundo plano.
 * - Botones multimedia (Bluetooth, volante, pantalla de bloqueo).
 * - Árbol navegable para Android Auto / Automotive OS (Radio, Música, Favoritos).
 */
@UnstableApi
class MediaPlaybackService : MediaLibraryService() {

    private var mediaSession: MediaLibrarySession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()
        val app = application as CarMediaApp

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val session = MediaLibrarySession.Builder(this, app.mediaSourceManager.player, LibraryCallback(app))
            .setSessionActivity(sessionActivity)
            .build()
        mediaSession = session
        // La UI no usa MediaController, así que se registra la sesión explícitamente para que
        // Media3 publique la notificación y promueva el servicio a primer plano al reproducir.
        addSession(session)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    // Cerrar la app desde recientes detiene la reproducción (con "Inicio" sigue sonando en segundo plano)
    override fun onTaskRemoved(rootIntent: Intent?) {
        mediaSession?.player?.run {
            pause()
            stop()
        }
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        // El reproductor pertenece al proceso (CarMediaApp); solo se libera la sesión
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private inner class LibraryCallback(private val app: CarMediaApp) : MediaLibrarySession.Callback {

        private val stationDao get() = app.database.stationDao()
        private val songDao get() = app.database.songDao()

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> =
            SettableFuture.create<LibraryResult<MediaItem>>().apply {
                set(LibraryResult.ofItem(folderItem(ROOT_ID, "Car Media Pro"), params))
            }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> = future {
            val item = resolvePlayable(mediaId)
            if (item != null) LibraryResult.ofItem(item, null)
            else LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
            val children: List<MediaItem>? = when (parentId) {
                ROOT_ID -> listOf(
                    folderItem(RADIO_ID, "Radio"),
                    folderItem(MUSIC_ID, "Música"),
                    folderItem(FAVORITES_ID, "Favoritos")
                )
                RADIO_ID -> stationDao.getAllStationsSync().map { stationItem(it) }
                MUSIC_ID -> songDao.getAllSongsSync().sortedBy { it.title.lowercase() }.map { songItem(it) }
                FAVORITES_ID -> stationDao.getAllStationsSync().filter { it.isFavorite }.map { stationItem(it) } +
                        songDao.getAllSongsSync().filter { it.isFavorite }.map { songItem(it) }
                else -> null
            }
            if (children == null) {
                LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE)
            } else {
                val safeSize = pageSize.coerceAtLeast(1)
                val from = (page.coerceAtLeast(0).toLong() * safeSize).coerceAtMost(children.size.toLong()).toInt()
                val to = (from.toLong() + safeSize).coerceAtMost(children.size.toLong()).toInt()
                LibraryResult.ofItemList(ImmutableList.copyOf(children.subList(from, to)), params)
            }
        }

        // Android Auto envía solo el mediaId: se resuelve a un MediaItem reproducible con URI
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> = future {
            mediaItems.mapNotNull { requested ->
                resolvePlayable(requested.mediaId)
                    ?: requested.takeIf { it.localConfiguration != null }
            }.toMutableList()
        }

        private suspend fun resolvePlayable(mediaId: String): MediaItem? = when {
            mediaId.startsWith(MEDIA_ID_STATION_PREFIX) ->
                stationDao.getStationById(mediaId.removePrefix(MEDIA_ID_STATION_PREFIX))?.let { stationItem(it) }
            mediaId.startsWith(MEDIA_ID_SONG_PREFIX) ->
                songDao.getSongById(mediaId.removePrefix(MEDIA_ID_SONG_PREFIX))?.let { songItem(it) }
            else -> null
        }
    }

    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        serviceScope.launch {
            try {
                result.set(block())
            } catch (t: Throwable) {
                result.setException(t)
            }
        }
        return result
    }

    private fun folderItem(id: String, title: String): MediaItem =
        MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()

    private fun stationItem(station: Station): MediaItem =
        MediaItem.Builder()
            .setMediaId(MEDIA_ID_STATION_PREFIX + station.id)
            .setUri(station.streamUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist(station.category)
                    .setArtworkUri(remoteArtwork(station.logoUrl))
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .build()
            )
            .build()

    private fun songItem(song: Song): MediaItem =
        MediaItem.Builder()
            .setMediaId(MEDIA_ID_SONG_PREFIX + song.id)
            .setUri(song.audioUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(song.title)
                    .setArtist(song.artist)
                    .setAlbumTitle(song.album)
                    .setArtworkUri(remoteArtwork(song.albumArtUri))
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .build()
            )
            .build()

    // Android Auto no puede leer rutas privadas de la app; solo se envían carátulas http(s)
    private fun remoteArtwork(uri: String?): Uri? =
        uri?.takeIf { it.startsWith("http://") || it.startsWith("https://") }?.let { Uri.parse(it) }

    companion object {
        private const val ROOT_ID = "root"
        private const val RADIO_ID = "folder_radio"
        private const val MUSIC_ID = "folder_music"
        private const val FAVORITES_ID = "folder_favorites"
    }
}

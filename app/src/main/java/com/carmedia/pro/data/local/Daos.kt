package com.carmedia.pro.data.local

import androidx.room.*
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.data.model.VideoItem
import kotlinx.coroutines.flow.Flow

@Dao
interface StationDao {
    @Query("SELECT * FROM stations ORDER BY orderIndex ASC")
    fun getAllStations(): Flow<List<Station>>

    @Query("SELECT * FROM stations WHERE isFavorite = 1")
    fun getFavoriteStations(): Flow<List<Station>>

    @Query("SELECT * FROM stations ORDER BY orderIndex ASC")
    suspend fun getAllStationsSync(): List<Station>

    @Query("SELECT * FROM stations WHERE id = :id LIMIT 1")
    suspend fun getStationById(id: String): Station?

    @Query("SELECT * FROM stations WHERE country = :country")
    fun getStationsByCountry(country: String): Flow<List<Station>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStations(stations: List<Station>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStation(station: Station)

    @Update
    suspend fun updateStation(station: Station)

    @Delete
    suspend fun deleteStation(station: Station)

    @Query("DELETE FROM stations")
    suspend fun clearStations()

    @Query("SELECT id FROM stations WHERE isFavorite = 1")
    suspend fun getFavoriteStationIds(): List<String>

    @Query("SELECT COUNT(*) FROM stations")
    suspend fun getStationCount(): Int
}

@Dao
interface SongDao {
    @Query("SELECT * FROM songs ORDER BY title ASC")
    fun getAllSongs(): Flow<List<Song>>

    @Query("SELECT * FROM songs WHERE isFavorite = 1")
    fun getFavoriteSongs(): Flow<List<Song>>

    @Query("SELECT * FROM songs WHERE title LIKE '%' || :query || '%' OR artist LIKE '%' || :query || '%'")
    fun searchSongs(query: String): Flow<List<Song>>

    @Query("SELECT * FROM songs WHERE albumArtUri IS NULL OR albumArtUri = ''")
    suspend fun getSongsMissingAlbumArt(): List<Song>

    @Query("SELECT * FROM songs")
    suspend fun getAllSongsSync(): List<Song>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getSongById(id: String): Song?

    @Query("SELECT audioUri FROM songs")
    suspend fun getAllAudioUris(): List<String>

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteSongsByIds(ids: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSongs(songs: List<Song>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSong(song: Song)

    @Update
    suspend fun updateSong(song: Song)

    @Query("DELETE FROM songs")
    suspend fun clearSongs()

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun getSongCount(): Int
}

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos ORDER BY id DESC")
    fun getAllVideos(): Flow<List<VideoItem>>

    @Query("SELECT * FROM videos ORDER BY id DESC")
    fun getPlaylistVideos(): Flow<List<VideoItem>>

    @Query("SELECT * FROM videos ORDER BY id DESC")
    fun getRecommendedVideos(): Flow<List<VideoItem>>

    @Query("SELECT * FROM videos")
    suspend fun getAllVideosSync(): List<VideoItem>

    @Query("SELECT videoUri FROM videos")
    suspend fun getAllVideoUris(): List<String>

    @Query("DELETE FROM videos WHERE id IN (:ids)")
    suspend fun deleteVideosByIds(ids: List<String>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(videos: List<VideoItem>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideo(video: VideoItem)

    @Query("UPDATE videos SET durationText = :durationText WHERE videoUri = :videoUri")
    suspend fun updateVideoDuration(videoUri: String, durationText: String)

    @Query("DELETE FROM videos WHERE id LIKE 'rec%' OR id LIKE 'v%' OR isRecommended = 1")
    suspend fun clearSampleVideos()

    @Query("DELETE FROM videos")
    suspend fun clearVideos()

    @Query("SELECT COUNT(*) FROM videos")
    suspend fun getVideoCount(): Int
}

@Dao
interface IptvDao {
    @Query("SELECT * FROM iptv_channels ORDER BY orderIndex ASC")
    fun getAllChannels(): Flow<List<IptvChannel>>

    @Query("SELECT * FROM iptv_channels WHERE isFavorite = 1 ORDER BY orderIndex ASC")
    fun getFavoriteChannels(): Flow<List<IptvChannel>>

    @Query("SELECT * FROM iptv_channels WHERE groupTitle = :group ORDER BY orderIndex ASC")
    fun getChannelsByGroup(group: String): Flow<List<IptvChannel>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<IptvChannel>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannel(channel: IptvChannel)

    @Update
    suspend fun updateChannel(channel: IptvChannel)

    @Query("DELETE FROM iptv_channels")
    suspend fun clearChannels()

    @Query("SELECT COUNT(*) FROM iptv_channels")
    suspend fun getChannelCount(): Int

    @Query("SELECT COUNT(*) FROM iptv_channels WHERE httpReferrer IS NOT NULL")
    suspend fun getChannelsWithReferrerCount(): Int

    @Query("SELECT id FROM iptv_channels WHERE isFavorite = 1")
    suspend fun getFavoriteChannelIds(): List<String>

    @Query("SELECT * FROM iptv_channels WHERE id = :id LIMIT 1")
    suspend fun getChannelById(id: String): IptvChannel?

    @Query("SELECT * FROM iptv_channels WHERE streamUrl = :url LIMIT 1")
    suspend fun getChannelByUrl(url: String): IptvChannel?

    // Canales importados por el usuario llevan el prefijo "tvu_" y sobreviven a la recarga de la lista integrada
    @Query("DELETE FROM iptv_channels WHERE id NOT LIKE 'tvu\\_%' ESCAPE '\\'")
    suspend fun clearBundledChannels()

    @Query("SELECT COALESCE(MAX(orderIndex), -1) FROM iptv_channels")
    suspend fun getMaxOrderIndex(): Int

    // "país|nombre": al recargar la lista, un favorito no debe marcar los canales homónimos de otros países
    @Query("SELECT groupTitle || '|' || name FROM iptv_channels WHERE isFavorite = 1")
    suspend fun getFavoriteChannelKeys(): List<String>

    @Query("SELECT DISTINCT epgId FROM iptv_channels WHERE epgUrl = :url AND epgId IS NOT NULL")
    suspend fun getEpgIdsForUrl(url: String): List<String>
}

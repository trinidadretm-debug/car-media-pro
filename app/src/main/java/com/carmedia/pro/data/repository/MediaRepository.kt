package com.carmedia.pro.data.repository

import com.carmedia.pro.data.local.CarMediaDatabase
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.data.model.VideoItem
import kotlinx.coroutines.flow.Flow

class MediaRepository(private val database: CarMediaDatabase) {

    fun getAllStations(): Flow<List<Station>> = database.stationDao().getAllStations()

    fun getFavoriteStations(): Flow<List<Station>> = database.stationDao().getFavoriteStations()

    suspend fun insertStations(stations: List<Station>) {
        database.stationDao().insertStations(stations)
    }

    suspend fun toggleStationFavorite(station: Station) {
        database.stationDao().updateStation(station.copy(isFavorite = !station.isFavorite))
    }

    fun getAllSongs(): Flow<List<Song>> = database.songDao().getAllSongs()

    fun searchSongs(query: String): Flow<List<Song>> = database.songDao().searchSongs(query)

    suspend fun insertSongs(songs: List<Song>) {
        database.songDao().insertSongs(songs)
    }

    suspend fun getAllSongsSync(): List<Song> = database.songDao().getAllSongsSync()

    suspend fun getAllAudioUris(): List<String> = database.songDao().getAllAudioUris()

    suspend fun deleteSongsByIds(ids: List<String>) = database.songDao().deleteSongsByIds(ids)

    suspend fun getSongsMissingAlbumArt(): List<Song> = database.songDao().getSongsMissingAlbumArt()

    suspend fun toggleSongFavorite(song: Song) {
        database.songDao().updateSong(song.copy(isFavorite = !song.isFavorite))
    }

    fun getPlaylistVideos(): Flow<List<VideoItem>> = database.videoDao().getPlaylistVideos()

    fun getRecommendedVideos(): Flow<List<VideoItem>> = database.videoDao().getRecommendedVideos()

    suspend fun insertVideos(videos: List<VideoItem>) {
        database.videoDao().insertVideos(videos)
    }

    suspend fun getAllVideosSync(): List<VideoItem> = database.videoDao().getAllVideosSync()
    suspend fun getAllVideoUris(): List<String> = database.videoDao().getAllVideoUris()

    suspend fun deleteVideosByIds(ids: List<String>) = database.videoDao().deleteVideosByIds(ids)

    suspend fun clearSongs() = database.songDao().clearSongs()

    suspend fun clearVideos() = database.videoDao().clearVideos()

    // IPTV Channels
    fun getAllIptvChannels(): Flow<List<IptvChannel>> = database.iptvDao().getAllChannels()

    fun getFavoriteIptvChannels(): Flow<List<IptvChannel>> = database.iptvDao().getFavoriteChannels()

    fun getIptvChannelsByGroup(group: String): Flow<List<IptvChannel>> = database.iptvDao().getChannelsByGroup(group)

    suspend fun insertIptvChannels(channels: List<IptvChannel>) {
        channels.chunked(250).forEach { chunk ->
            database.iptvDao().insertChannels(chunk)
        }
    }

    suspend fun toggleIptvFavorite(channel: IptvChannel) {
        database.iptvDao().updateChannel(channel.copy(isFavorite = !channel.isFavorite))
    }

    suspend fun findIptvChannel(id: String, streamUrl: String): IptvChannel? =
        database.iptvDao().getChannelById(id) ?: database.iptvDao().getChannelByUrl(streamUrl)

    suspend fun getIptvMaxOrderIndex(): Int = database.iptvDao().getMaxOrderIndex()

    suspend fun getFavoriteStationIds(): Set<String> = database.stationDao().getFavoriteStationIds().toSet()

    suspend fun getFavoriteIptvChannelIds(): Set<String> = database.iptvDao().getFavoriteChannelIds().toSet()

    suspend fun clearIptvChannels() {
        database.iptvDao().clearChannels()
    }
}

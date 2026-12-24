package com.carmedia.pro.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "stations")
data class Station(
    @PrimaryKey val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String?,
    val country: String = "Internacional",
    val category: String = "Pop",
    val bitrate: String = "128 kbps",
    val isFavorite: Boolean = false,
    val groupTitle: String = "General",
    val orderIndex: Int = 0
)

@Entity(tableName = "songs")
data class Song(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Int,
    val audioUri: String,
    val albumArtUri: String? = null,
    val isFavorite: Boolean = false,
    val genre: String = "General",
    val year: String = ""
)

@Entity(tableName = "videos")
data class VideoItem(
    @PrimaryKey val id: String,
    val title: String,
    val durationText: String,
    val videoUri: String,
    val thumbnailUrl: String? = null,
    val channelOrSub: String = "",
    val viewsText: String = "",
    val isRecommended: Boolean = false
)

@Entity(tableName = "iptv_channels")
data class IptvChannel(
    @PrimaryKey val id: String,
    val name: String,
    val streamUrl: String,
    val logoUrl: String? = null,
    val groupTitle: String = "General",
    val tvgId: String? = null,
    val tvgName: String? = null,
    val epgCurrentProgram: String? = null,
    val epgNextProgram: String? = null,
    val isFavorite: Boolean = false,
    val orderIndex: Int = 0,
    val httpReferrer: String? = null,
    val httpUserAgent: String? = null,
    // Guía XMLTV real: archivo de la guía e id del canal dentro de ella
    val epgId: String? = null,
    val epgUrl: String? = null
)

data class EqualizerPreset(
    val name: String,
    val bandGains: List<Float> // 10 bands (-12dB to +12dB)
)

data class CanBusEvent(
    val id: Int,
    val dataHex: String,
    val timestamp: Long = System.currentTimeMillis(),
    val decodedCommand: String? = null
)

data class SteeringWheelKeyMapping(
    val keyName: String, // e.g. "VOL+", "VOL-", "NEXT", "PREV", "MODE"
    val assignedAction: String, // e.g. "VOLUME_UP", "NEXT_TRACK"
    val keyCode: Int = 0
)

data class VehicleProfile(
    val id: String,
    val name: String,
    val protocol: String,
    val canSpeedKbps: Int = 500,
    val isDefault: Boolean = false
)

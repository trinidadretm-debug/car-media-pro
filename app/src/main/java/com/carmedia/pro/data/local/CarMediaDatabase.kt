package com.carmedia.pro.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.carmedia.pro.data.model.IptvChannel
import com.carmedia.pro.data.model.Song
import com.carmedia.pro.data.model.Station
import com.carmedia.pro.data.model.VideoItem

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Station::class, Song::class, VideoItem::class, IptvChannel::class],
    version = 5,
    exportSchema = false
)
abstract class CarMediaDatabase : RoomDatabase() {

    abstract fun stationDao(): StationDao
    abstract fun songDao(): SongDao
    abstract fun videoDao(): VideoDao
    abstract fun iptvDao(): IptvDao

    companion object {
        @Volatile
        private var INSTANCE: CarMediaDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE iptv_channels ADD COLUMN httpReferrer TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE iptv_channels ADD COLUMN httpUserAgent TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE iptv_channels ADD COLUMN epgId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE iptv_channels ADD COLUMN epgUrl TEXT DEFAULT NULL")
            }
        }

        fun getDatabase(context: Context): CarMediaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    CarMediaDatabase::class.java,
                    "car_media_pro.db"
                )
                .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                // Solo se borra la base si viene de versiones muy antiguas sin migración (1-2) o si se instala
                // una versión anterior encima. Antes se borraba ante CUALQUIER cambio sin migración: favoritos,
                // listas importadas y música. Al subir "version" hay que añadir su Migration aquí.
                .fallbackToDestructiveMigrationFrom(1, 2)
                .fallbackToDestructiveMigrationOnDowngrade()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

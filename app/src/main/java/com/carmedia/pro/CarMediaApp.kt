package com.carmedia.pro

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.carmedia.pro.core.playback.MediaSourceManager
import com.carmedia.pro.data.local.CarMediaDatabase
import com.carmedia.pro.data.local.SampleDataProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CarMediaApp : Application(), coil.ImageLoaderFactory {

    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    
    val database by lazy { CarMediaDatabase.getDatabase(this) }

    // Único ExoPlayer del proceso: lo comparten la UI (MainViewModel) y MediaPlaybackService.
    // Debe crearse por primera vez en el hilo principal (Activity o Service).
    val mediaSourceManager by lazy { MediaSourceManager(this) }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(coil.decode.VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("car_image_cache"))
                    .maxSizeBytes(150L * 1024 * 1024)
                    .build()
            }
            .crossfade(150)
            .respectCacheHeaders(false)
            .build()
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        
        // Populate initial database with curated real sample data if empty
        applicationScope.launch {
            SampleDataProvider.populateInitialDataIfEmpty(this@CarMediaApp, database)
        }
    }

    companion object {
        lateinit var instance: CarMediaApp
            private set

        fun getAppContext(): Context = instance.applicationContext
    }
}

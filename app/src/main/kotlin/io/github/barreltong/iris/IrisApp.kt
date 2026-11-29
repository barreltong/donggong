package io.github.barreltong.iris

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.barreltong.iris.core.HitomiImageFetcher
import io.github.barreltong.iris.data.DbManager

class IrisApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        DbManager.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(HitomiImageFetcher.UriFactory())
                add(HitomiImageFetcher.StringFactory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}

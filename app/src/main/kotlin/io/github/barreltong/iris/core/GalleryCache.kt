package io.github.barreltong.iris.core

import android.content.Context
import io.github.barreltong.iris.data.GalleryImage
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Stores compressed originals only; Coil decodes just the pages on screen. */
object GalleryCache {
    private var instance: ImageFileCache? = null
    @Synchronized private fun cache(context: Context): ImageFileCache = instance ?: run {
        val app = context.applicationContext
        ImageFileCache(File(app.cacheDir, "gallery_images"),
            limit = { capacityMB(app) * 1024 * 1024 },
            download = { IrisBridge.fetchBytes(it) }).also { instance = it }
    }
    fun key(image: GalleryImage) = if (image.hash.isNotBlank()) "image:${image.hash}" else image.url
    fun capacityMB(context: Context) = context.getSharedPreferences("gallery_cache", Context.MODE_PRIVATE)
        .getLong("limit_mb", 1024L)
    fun begin(context: Context, images: List<GalleryImage>): String = cache(context).begin(images.map(::key))
    suspend fun end(context: Context, session: String) = cache(context).end(session)
    suspend fun clear(context: Context) = cache(context).clear()
    suspend fun invalidate(context: Context, key: String) = cache(context).invalidate(key)
    suspend fun fetch(context: Context, url: String, key: String) = cache(context).fetch(url, key)
    suspend fun capacity(context: Context, mb: Long) = withContext(Dispatchers.IO) {
        require(mb in listOf(512L, 1024L, 2048L, 4096L, 8192L))
        context.getSharedPreferences("gallery_cache", Context.MODE_PRIVATE).edit().putLong("limit_mb", mb).apply()
        cache(context).trim()
    }
    suspend fun prefetch(context: Context, image: GalleryImage, session: String): Boolean {
        if (image.url.isBlank()) return true
        return try { cache(context).fetch(image.url, key(image), session); true }
        catch (e: CancellationException) { throw e }
        catch (_: ImageFileCache.CacheFull) { false }
        catch (_: IOException) {
            val fresh = if (image.hash.isNotBlank()) IrisBridge.resolveImageUrl(image.hash, true) else ""
            if (fresh.isNotBlank()) {
                try { cache(context).fetch(fresh, key(image), session) }
                catch (e: CancellationException) { throw e }
                catch (_: ImageFileCache.CacheFull) { return false }
                catch (_: IOException) { /* Skip an unavailable page without stopping other pages. */ }
            }
            true
        }
    }
}

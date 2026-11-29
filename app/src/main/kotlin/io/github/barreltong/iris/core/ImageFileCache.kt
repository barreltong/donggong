package io.github.barreltong.iris.core

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** File cache shared by visible pages and background downloads, independent of Android UI. */
internal class ImageFileCache(
    private val directory: File,
    private val limit: () -> Long,
    private val freeSpace: () -> Long = { directory.usableSpace },
    private val reserve: Long = 100L * 1024 * 1024,
    private val download: suspend (String) -> ByteArray
) {
    private val lock = Any()
    private val flights = Array(64) { Mutex() }
    private val protected = mutableMapOf<String, Set<String>>()
    private var generation = 0
    private var bytes: Long? = null
    private fun filename(key: String): String {
        val hex = "0123456789abcdef"
        return buildString {
            MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).forEach {
                val byte = it.toInt() and 255
                append(hex[byte ushr 4]); append(hex[byte and 15])
            }
        }
    }
    fun begin(keys: List<String>): String = synchronized(lock) {
        UUID.randomUUID().toString().also { id -> protected[id] = keys.map(::filename).toSet() }
    }
    suspend fun end(session: String) = withContext(Dispatchers.IO) {
        synchronized(lock) { protected.remove(session); trimLocked() }
    }
    suspend fun trim() = withContext(Dispatchers.IO) { synchronized(lock) { trimLocked() } }
    suspend fun invalidate(key: String) = withContext(Dispatchers.IO) {
        synchronized(lock) { File(directory, filename(key)).delete(); bytes = null }
    }
    suspend fun clear() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            generation++; protected.clear()
            directory.listFiles()?.forEach { it.delete() }
            bytes = null
        }
    }
    // Called under lock on an I/O dispatcher. Keep active reader files while evicting older ones.
    private fun trimLocked(reserving: Long = 0) {
        val files = directory.listFiles().orEmpty().filter { it.isFile }
        var total = files.sumOf { it.length() }
        val target = if (total + reserving > limit()) (limit() * 4 / 5 - reserving).coerceAtLeast(0) else total
        val kept = protected.values.flatten().toHashSet()
        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= target) break
            val size = file.length()
            if (file.name !in kept && file.delete()) total -= size
        }
        bytes = total
    }

    suspend fun fetch(url: String, key: String, session: String? = null): ByteArray = withContext(Dispatchers.IO) {
        val flight = flights[(key.hashCode() and Int.MAX_VALUE) % flights.size]
        flight.withLock {
            currentCoroutineContext().ensureActive()
            val version: Int
            val file: File
            synchronized(lock) {
                if (session != null && session !in protected) throw CancellationException()
                directory.mkdirs()
                version = generation
                file = File(directory, filename(key))
                if (file.isFile) {
                    val data = file.readBytes()
                    if (data.isNotEmpty()) { file.setLastModified(System.currentTimeMillis()); return@withContext data }
                }
                if (session != null && freeSpace() < reserve) throw CacheFull()
            }
            val data = download(url)
            currentCoroutineContext().ensureActive()
            if (data.isEmpty()) throw IOException("Empty image")
            synchronized(lock) {
                if (generation != version || (session != null && session !in protected)) throw CancellationException()
                if (bytes == null || bytes!! + data.size > limit()) trimLocked(data.size.toLong())
                if (bytes!! + data.size > limit() || freeSpace() < reserve + data.size) {
                    if (session != null) throw CacheFull()
                } else {
                    val temporary = File(file.parentFile, file.name + ".tmp")
                    try {
                        temporary.writeBytes(data)
                        if (!temporary.renameTo(file)) throw IOException("Cannot commit image")
                        bytes = bytes!! + data.size
                    } catch (e: IOException) {
                        if (session != null) throw CacheFull()
                    } finally { temporary.delete() }
                }
            }
            data
        }
    }

    class CacheFull : IOException()
}

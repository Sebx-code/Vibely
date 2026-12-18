package com.sebxcode.vibely.data

import kotlin.time.TimeSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Confined to the UI coroutine, like the surrounding profile state. Never caches proofs. */
internal class SessionImageCache(
    private val limit: Int = 3 * 1024 * 1024,
    private val time: TimeSource = TimeSource.Monotonic
) {
    private data class Entry(val bytes: ByteArray, val inserted: kotlin.time.TimeMark)
    private val images = linkedMapOf<Pair<String,String>,Entry>()
    private var size = 0

    // Four lanes bound concurrent transfers without retaining a lock per URL.
    private val lanes = Array(4) { Mutex() }
    private var epoch = 0L

    suspend fun load(user: String, path: String, download: suspend () -> ByteArray): ByteArray {
        val start = epoch
        get(user, path)?.let { return it }
        return lanes[path.hashCode() and 3].withLock {
            check(start == epoch) { "Session changed" }
            get(user, path) ?: download().also {
                check(start == epoch) { "Session changed" }
                put(user, path, it)
            }
        }
    }

    fun get(user: String, path: String): ByteArray? {
        val key = user to path
        val item = images.remove(key) ?: return null
        if (item.inserted.elapsedNow().inWholeSeconds >= 60) {
            size -= item.bytes.size
            return null
        }
        images[key] = item
        return item.bytes
    }

    fun put(user: String, path: String, data: ByteArray) {
        if (!path.startsWith("/api/photos/") || data.size !in 1..limit) return
        val key = user to path
        size -= images.remove(key)?.bytes?.size ?: 0
        while (size + data.size > limit) {
            size -= images.remove(images.keys.first())!!.bytes.size
        }
        images[key] = Entry(data,time.markNow())
        size += data.size
    }

    fun clear() { epoch++; images.clear(); size=0 }
}

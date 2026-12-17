package com.sebxcode.vibely.data

import kotlin.time.TimeSource

/** Confined to the UI coroutine, like the surrounding profile state. Never caches proofs. */
internal class SessionImageCache(
    private val limit: Int = 3 * 1024 * 1024,
    private val time: TimeSource = TimeSource.Monotonic
) {
    private data class Entry(val bytes: ByteArray, val inserted: kotlin.time.TimeMark)
    private val images = linkedMapOf<Pair<String,String>,Entry>()
    private var size = 0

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

    fun clear() { images.clear(); size=0 }
}

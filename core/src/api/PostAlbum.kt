package com.sebxcode.vibely.api

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PostPhoto(val path: String, val alt: String? = null)

@Serializable
data class AlbumHeader(val post: NewPost, val sizes: List<Int>, val descriptions: List<String>) {
    fun checkSizes() {
        require(sizes.size in 2..4 && descriptions.size == sizes.size)
        require(sizes.all { it in 1..5*1024*1024 } && sizes.sum() <= MAX_ALBUM_BYTES)
        require(descriptions.all { it.length <= 300 && '\u0000' !in it })
    }
}

const val MAX_ALBUM_BYTES = 12 * 1024 * 1024
const val MAX_ALBUM_HEADER = 16 * 1024

// A single UTF-8 JSON line gives the ordered lengths of the binary images that follow.
fun packAlbum(post: NewPost, photos: List<ByteArray>, descriptions: List<String>): ByteArray {
    val header = AlbumHeader(post,photos.map { it.size },descriptions)
    header.checkSizes()
    val prefix = (Json.encodeToString(header) + "\n").encodeToByteArray()
    require(prefix.size <= MAX_ALBUM_HEADER)
    val bytes = ByteArray(prefix.size + header.sizes.sum())
    prefix.copyInto(bytes)
    var offset = prefix.size
    for (photo in photos) {
        photo.copyInto(bytes,offset)
        offset += photo.size
    }
    return bytes
}

fun unpackAlbum(bytes: ByteArray): Pair<AlbumHeader,List<ByteArray>> {
    val start = bytes.indexOf(10.toByte()) + 1
    require(start in 2..MAX_ALBUM_HEADER)
    val header = Json.decodeFromString<AlbumHeader>(bytes.decodeToString(0,start-1))
    header.checkSizes()
    require(bytes.size == start + header.sizes.sum())
    var offset = start
    return header to header.sizes.map { length ->
        bytes.copyOfRange(offset,offset+length).also { offset += length }
    }
}

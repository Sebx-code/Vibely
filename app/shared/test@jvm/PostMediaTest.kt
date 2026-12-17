package com.sebxcode.vibely

import kotlin.test.*
import kotlinx.serialization.json.Json
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.data.isPickedMp4

class PostMediaTest {
    @Test fun albumPreservesOrderMultilineCaptionAndBinaryData() {
        val post = NewPost("Douala\nLa nuit",true)
        val descriptions = listOf("Vue 1","Vue 2 + 🌙")
        val images = listOf(byteArrayOf(10,0,-1),byteArrayOf(0,10))
        val data = packAlbum(post,images,descriptions)
        val (header,decoded) = unpackAlbum(data)
        assertEquals(post,header.post)
        assertEquals(descriptions,header.descriptions)
        images.forEachIndexed { index, image -> assertContentEquals(image,decoded[index]) }
        assertFailsWith<IllegalArgumentException> { unpackAlbum(data + 1.toByte()) }
        assertFailsWith<IllegalArgumentException> { packAlbum(post,List(5){images.first()},List(5){""}) }
        assertFailsWith<IllegalArgumentException> { packAlbum(post,images,listOf("", "a".repeat(301))) }
    }

    @Test fun oldPostsAndCommentsStillDecode() {
        val post = Json.decodeFromString<CommunityPost>("""{"id":"a","text":"Salut","author":"Jean","publishedAt":1}""")
        assertTrue(post.extraPhotos.isEmpty())
        assertNull(post.videoPath)
        assertNull(post.target)
        assertEquals(NewComment("Test"),Json.decodeFromString<NewComment>("""{"text":"Test"}"""))
    }

    @Test fun videoPickerRejectsTruncatedAndUnrelatedFiles() {
        assertFalse(isPickedMp4(ByteArray(7)))
        assertFalse(isPickedMp4(ByteArray(32)))
        assertTrue(isPickedMp4(ByteArray(4)+"ftypisom0000".encodeToByteArray()))
    }
}

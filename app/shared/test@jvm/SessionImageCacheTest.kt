package com.sebxcode.vibely

import kotlin.test.*
import kotlinx.coroutines.*
import kotlin.time.TestTimeSource
import kotlin.time.Duration.Companion.seconds
import com.sebxcode.vibely.data.SessionImageCache

class SessionImageCacheTest {
    @Test fun isolationExpiryAndEviction() {
        val time = TestTimeSource()
        val cache = SessionImageCache(4,time)
        val path = "/api/photos/post/a"
        cache.put("alice",path,byteArrayOf(1,2))
        cache.put("alice","/api/admin/proof",byteArrayOf(3))
        assertNull(cache.get("alice","/api/admin/proof"))
        assertNull(cache.get("bob",path))
        assertNotNull(cache.get("alice",path))
        cache.put("alice",path+"2",byteArrayOf(3,4,5))
        assertNull(cache.get("alice",path))
        time += 60.seconds
        assertNull(cache.get("alice",path+"2"))
        cache.put("alice",path,byteArrayOf(6))
        cache.clear()
        assertNull(cache.get("alice",path))
    }

    @Test fun concurrentReadersShareOneTransferAndLogoutRejectsStaleResults() = runBlocking {
        val cache = SessionImageCache()
        val path = "/api/photos/post/42"
        var calls = 0
        val readers = List(8) {
            async { cache.load("a",path) { calls++; yield(); byteArrayOf(42) } }
        }
        readers.awaitAll().forEach { assertContentEquals(byteArrayOf(42), it) }
        assertEquals(1,calls)
        assertFailsWith<IllegalStateException> {
            cache.load("b",path) { cache.clear(); byteArrayOf(7) }
        }
        assertNull(cache.get("b",path))
        assertNull(cache.get("a",path))
    }
}

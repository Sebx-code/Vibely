package com.sebxcode.vibely

import kotlin.test.*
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
}

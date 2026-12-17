package com.sebxcode.vibely.server.controller

import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import kotlin.test.*
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.module
import com.sebxcode.vibely.server.service.eligibleForDiscovery
import com.sebxcode.vibely.server.utils.PhotoStorage

class ApplicationTest {
    @Test fun rootAndHealthDoNotNeedFirebaseCredentials() = testApplication {
        application { module() }
        assertEquals("Vibely API is running",client.get("/").bodyAsText())
        assertEquals(HttpStatusCode.OK,client.get("/health").status)
    }
    @Test fun protectedRoutesRejectMissingTokensBeforeDatabaseAccess() = testApplication {
        application {module()}
        for(path in listOf("/api/users/me","/api/discovery","/api/conversations","/api/matches","/api/subscriptions/me","/api/photos/sample-id")) {
            assertEquals(HttpStatusCode.Unauthorized,client.get(path).status,path)
        }
        assertEquals(HttpStatusCode.Unauthorized,client.post("/api/swipes").status)
        assertEquals(HttpStatusCode.Unauthorized,client.post("/api/help").status)
        assertEquals(HttpStatusCode.Unauthorized,client.post("/api/recommendations").status)
        assertEquals(HttpStatusCode.Unauthorized,client.post("/api/users/me/photos/upload").status)
        assertEquals(HttpStatusCode.Unauthorized,client.put("/api/users/me/photos/sample-id/primary").status)
    }
    @Test fun browserPreflightAllowsLocalFrontendAndAuthorization() = testApplication {
        application {module()}
        val response=client.options("/api/swipes") {
            header(HttpHeaders.Origin,"http://localhost:8081")
            header(HttpHeaders.AccessControlRequestMethod,"POST")
            header(HttpHeaders.AccessControlRequestHeaders,"authorization,content-type")
        }
        assertEquals(HttpStatusCode.OK,response.status)
        assertEquals("http://localhost:8081",response.headers[HttpHeaders.AccessControlAllowOrigin])
        val rejected=client.options("/api/swipes") {
            header(HttpHeaders.Origin,"https://untrusted.example")
            header(HttpHeaders.AccessControlRequestMethod,"POST")
        }
        assertNull(rejected.headers[HttpHeaders.AccessControlAllowOrigin])
    }
    @Test fun discoveryKeepsPreferencesOptionalAndRequiresActiveAdults() {
        val me=User(uid="a",birthDate="1998-01-01",gender="Homme",interestedIn=listOf("Femme"),latitude=48.85,longitude=2.35)
        val other=User(uid="b",birthDate="2000-01-01",gender="Femme",interestedIn=listOf("Homme"),latitude=48.86,longitude=2.35)
        assertTrue(eligibleForDiscovery(me,other))
        assertFalse(eligibleForDiscovery(me,other.copy(isActive=false)))
        assertFalse(eligibleForDiscovery(me,other.copy(birthDate="2020-01-01")))
        assertTrue(eligibleForDiscovery(me,other.copy(latitude=null)))
        assertTrue(eligibleForDiscovery(me,other.copy(latitude=0.0)))
        assertTrue(eligibleForDiscovery(me,other.copy(interestedIn=listOf("Femme"))))
        val different = other.copy(minAge=60, gender="Autre", interestedIn=listOf("Autre"), latitude=null)
        assertTrue(eligibleForDiscovery(me, different))
        assertTrue(com.sebxcode.vibely.server.service.preferenceScore(me,other,2.0) >
            com.sebxcode.vibely.server.service.preferenceScore(me,different,null))
        assertFalse(eligibleForDiscovery(me,me))

    }

    @Test fun discoveryAcceptsCitiesStoredWithIntegerCoordinates() {
        val fields = mapOf("birthDate" to "1998-01-01", "latitude" to 4L, "longitude" to 9L)
        val me = User.fromMap(fields, "a")
        val other = User.fromMap(fields + ("longitude" to 9.01), "b")
        assertTrue(eligibleForDiscovery(me, other))
        assertNull(com.sebxcode.vibely.server.service.discoveryDistance(me, User.fromMap(fields - "latitude", "b")))
    }

    @Test fun photoStorageValidatesMagicBytesSafeIdsAndRoundtrip() {
        val pngBytes = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00)
        val jpgBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val invalidBytes = "not-an-image".encodeToByteArray()

        assertEquals("png", PhotoStorage.detectImageFormat(pngBytes)?.extension)
        assertEquals("jpg", PhotoStorage.detectImageFormat(jpgBytes)?.extension)
        assertNull(PhotoStorage.detectImageFormat(invalidBytes))

        assertTrue(PhotoStorage.isSafeId("photo_123-abc"))
        assertFalse(PhotoStorage.isSafeId("../secret"))
        assertFalse(PhotoStorage.isSafeId("a/b"))
        assertFalse(PhotoStorage.isSafeId(""))

        val tempDir = Files.createTempDirectory("vibely-photo-test")
        try {
            val format = PhotoStorage.detectImageFormat(pngBytes)!!
            PhotoStorage.save("test-photo-1", pngBytes, format, tempDir)
            val loaded = PhotoStorage.load("test-photo-1", tempDir)
            assertNotNull(loaded)
            assertContentEquals(pngBytes, loaded.bytes)
            assertEquals(ContentType.Image.PNG, loaded.contentType)
            PhotoStorage.delete("test-photo-1", tempDir)
            assertNull(PhotoStorage.load("test-photo-1", tempDir))
        } finally {
            tempDir.toFile().deleteRecursively()
        }
    }
}

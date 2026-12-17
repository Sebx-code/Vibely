package com.sebxcode.vibely

import java.util.Base64
import kotlinx.coroutines.*
import kotlin.test.*
import com.sebxcode.vibely.api.StudentStatus
import com.sebxcode.vibely.data.*
import com.sebxcode.vibely.live.LiveState
import com.sebxcode.vibely.ui.Destination
import org.junit.jupiter.api.Assumptions.assumeTrue

class StudentVerificationE2ETest {
    @Test fun mobileClientSubmitsThenParticipatesAfterConsoleApproval() = runBlocking {
        assumeTrue(System.getenv("STUDENT_REVIEW_E2E") == "1", "Requires local verification emulators and console")
        val localSupabase = System.getenv("VIBELY_STACK_E2E")=="1"
        val api = if (localSupabase) VibelyApi(ConnectionConfig("http://127.0.0.1:8082","",null,true))
            else VibelyApi(ConnectionConfig("http://127.0.0.1:18892", "demo-key", "http://127.0.0.1:19399"))
        try {
            val state = LiveState(api, this)
            state.login(System.getenv("REVIEW_TEST_EMAIL"), System.getenv("REVIEW_TEST_PASSWORD"), false)
            withTimeout(60000) { while (state.busy) delay(50) }
            assertEquals(StudentStatus.UNVERIFIED, state.verification?.status, state.error)
            if (localSupabase) {
                assertTrue(state.canReadFeed)
                assertFalse(state.canParticipate)
                assertNull(state.error)
            }
            val photo = PickedPhoto(Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAEElEQVR4nGPYqeMJRAwQCgAi1gS5CuzTzwAAAABJRU5ErkJggg=="), "image/png", "attestation-fictive.png")
            for (decision in listOf(StudentStatus.REJECTED, StudentStatus.APPROVED)) {
                state.verification = api.submitProof(photo)
                assertEquals(StudentStatus.PENDING, state.verification?.status)
                withTimeout(90000) {
                    while (state.verification?.status == StudentStatus.PENDING) {
                        delay(if (localSupabase) 1400L else 300L)
                        state.loadAccount()
                    }
                }
                assertEquals(decision, state.verification?.status)
                if (localSupabase) {
                    assertTrue(state.canReadFeed)
                    assertEquals(decision == StudentStatus.APPROVED, state.canParticipate)
                }
                if (decision == StudentStatus.REJECTED) assertEquals(if (localSupabase) "Date illisible" else "Année illisible", state.verification?.reason)
            }
            assertEquals(Destination.Feed, state.destination)
            val post = api.publish("Bonjour depuis le client mobile")
            state.loadAccount()
            assertTrue(state.feed.any { it.id == post.id })
            if (localSupabase) {
                val alt = "Façade à Douala + entrée côté rue"
                val picture = api.publishPhoto("Visite", photo, alt, sensitive = true)
                assertEquals(alt, api.getPost(picture.id).imageAlt)
                assertTrue(picture.sensitive)
                state.loadAccount()
                state.changeBookmark(picture)
                assertTrue(state.feed.first { it.id == picture.id }.saved)
                state.savedPosts = api.savedFeed()
                assertEquals(picture.id, state.savedPosts.single().id)
                state.reactTo(picture)
                assertTrue(state.savedPosts.single().reacted)
                assertTrue(api.getPost(picture.id).reacted)
                state.changeBookmark(state.savedPosts.single())
                assertTrue(api.savedFeed().isEmpty())
                assertFalse(state.feed.first { it.id == picture.id }.saved)
            }
        } finally { api.close() }
    }
}

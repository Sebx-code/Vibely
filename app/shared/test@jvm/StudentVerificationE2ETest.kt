package org.example.tinder

import java.util.Base64
import kotlinx.coroutines.*
import kotlin.test.*
import org.example.tinder.api.StudentStatus
import org.example.tinder.data.*
import org.example.tinder.live.LiveState
import org.example.tinder.ui.Destination
import org.junit.jupiter.api.Assumptions.assumeTrue

class StudentVerificationE2ETest {
    @Test fun mobileClientSubmitsThenReadsFeedAfterConsoleApproval() = runBlocking {
        assumeTrue(System.getenv("STUDENT_REVIEW_E2E") == "1", "Requires local verification emulators and console")
        val api = TinderApi(ConnectionConfig("http://127.0.0.1:18892", "demo-key", "http://127.0.0.1:19399"))
        try {
            val state = LiveState(api, this)
            state.login(System.getenv("REVIEW_TEST_EMAIL"), System.getenv("REVIEW_TEST_PASSWORD"), false)
            withTimeout(30000) { while (state.busy) delay(50) }
            assertEquals(StudentStatus.UNVERIFIED, state.verification?.status)
            val photo = PickedPhoto(Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAIAAAD91JpzAAAAEElEQVR4nGPYqeMJRAwQCgAi1gS5CuzTzwAAAABJRU5ErkJggg=="), "image/png", "attestation-fictive.png")
            for (decision in listOf(StudentStatus.REJECTED, StudentStatus.APPROVED)) {
                state.verification = api.submitProof(photo)
                assertEquals(StudentStatus.PENDING, state.verification?.status)
                withTimeout(90000) {
                    while (state.verification?.status == StudentStatus.PENDING) {
                        delay(300)
                        state.loadAccount()
                    }
                }
                assertEquals(decision, state.verification?.status)
                if (decision == StudentStatus.REJECTED) assertEquals("Année illisible", state.verification?.reason)
            }
            assertEquals(Destination.Feed, state.destination)
            val post = api.publish("Bonjour depuis le client mobile")
            state.loadAccount()
            assertTrue(state.feed.any { it.id == post.id })
        } finally { api.close() }
    }
}

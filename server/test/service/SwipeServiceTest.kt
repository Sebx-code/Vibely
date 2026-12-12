package org.example.tinder.server.service

import kotlin.test.*
import kotlinx.coroutines.runBlocking
import org.example.tinder.server.exception.ConflictException
import org.example.tinder.server.exception.ForbiddenException
import org.example.tinder.server.exception.ValidationException
import org.example.tinder.server.repository.RecordedSwipe
import org.example.tinder.server.repository.SwipeState
import org.example.tinder.server.repository.SwipeTransaction
import org.example.tinder.server.request.SwipeRequest

class SwipeServiceTest {
    private val available = SwipeState(true,true,false,null,"LIKE",null)
    private fun service(state: SwipeState) = SwipeService(SwipeTransaction { _, _, _, decide ->
        RecordedSwipe("swipe", if (decide(state)) "match" else null)
    })

    @Test fun reciprocalLikesButNeverDislikesCreateMatches() = runBlocking {
        assertTrue(service(available).swipe("A", SwipeRequest("B","SUPER_LIKE")).matched)
        assertFalse(service(available).swipe("A", SwipeRequest("B","DISLIKE")).matched)
        assertFalse(service(available.copy(reciprocalDirection=null)).swipe("A", SwipeRequest("B","LIKE")).matched)
    }

    @Test fun selfBlockAndConflictingRepeatsAreRejected() = runBlocking {
        assertFailsWith<ValidationException> { service(available).swipe("A", SwipeRequest("A","LIKE")) }
        assertFailsWith<ForbiddenException> { service(available.copy(blocked=true)).swipe("A", SwipeRequest("B","LIKE")) }
        assertFailsWith<ConflictException> { service(available.copy(previousDirection="DISLIKE")).swipe("A", SwipeRequest("B","LIKE")) }
        Unit
    }
}

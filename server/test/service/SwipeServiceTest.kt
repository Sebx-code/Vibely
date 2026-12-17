package com.sebxcode.vibely.server.service

import kotlin.test.*
import kotlinx.coroutines.runBlocking
import com.sebxcode.vibely.server.exception.ConflictException
import com.sebxcode.vibely.server.exception.ForbiddenException
import com.sebxcode.vibely.server.exception.ValidationException
import com.sebxcode.vibely.server.repository.RecordedSwipe
import com.sebxcode.vibely.server.repository.SwipeState
import com.sebxcode.vibely.server.repository.SwipeTransaction
import com.sebxcode.vibely.server.request.SwipeRequest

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

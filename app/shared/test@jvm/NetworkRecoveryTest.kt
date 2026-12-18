package com.sebxcode.vibely

import com.sebxcode.vibely.data.*
import io.ktor.http.HttpMethod
import kotlinx.coroutines.*
import kotlin.test.*

class NetworkRecoveryTest {
    @Test fun retryIsBoundedAndDoesNotReplayWrites() = runBlocking {
        for (method in listOf(HttpMethod.Get,HttpMethod.Post,HttpMethod.Put,HttpMethod.Delete)) {
            var calls = 0
            val result = recoverRead(method,{true},{ it == 503 },{}) { calls++; 503 }
            assertEquals(503,result)
            assertEquals(if (method == HttpMethod.Get) 2 else 1,calls)
        }
    }

    @Test fun interruptedReadRecoversUnlessSignedOutOrCancelled() = runBlocking {
        var calls = 0
        assertEquals(200,recoverRead(HttpMethod.Get,{true},{false},{}) {
            if (++calls == 1) throw java.io.IOException()
            200
        })
        assertEquals(2,calls)
        assertFailsWith<ApiFailure> {
            recoverRead(HttpMethod.Get,{false},{true},{}) { calls++; 503 }
        }
        assertEquals(3,calls)
        assertFailsWith<CancellationException> {
            recoverRead<Int>(HttpMethod.Get,{true},{false},{}) { calls++; throw CancellationException() }
        }
        assertEquals(4,calls)
    }
}

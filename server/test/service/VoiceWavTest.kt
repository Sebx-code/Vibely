package com.sebxcode.vibely.server.service

import kotlin.test.*
import com.sebxcode.vibely.api.VOICE_MAX_PCM_BYTES
import com.sebxcode.vibely.api.VOICE_SAMPLE_RATE
import com.sebxcode.vibely.api.VoiceWav

class VoiceWavTest {
    @Test fun normalizesUnknownChunksAndKeepsTheOriginalSamples() {
        val wav = VoiceWav.encode(ByteArray(VOICE_SAMPLE_RATE * 2) { it.toByte() })
        val metadata = byteArrayOf('L'.code.toByte(), 'I'.code.toByte(), 'S'.code.toByte(), 'T'.code.toByte(),
            3, 0, 0, 0, 4, 5, 6, 0)
        val extended = wav.copyOfRange(0, 36) + metadata + wav.copyOfRange(36, wav.size)
        val length = extended.size - 8
        repeat(4) { extended[4 + it] = (length shr it * 8).toByte() }
        assertContentEquals(wav, VoiceWav.normalize(extended))
        assertEquals(1000, VoiceWav.durationMillis(wav))
    }

    @Test fun rejectsUnsupportedFormatsMalformedChunksAndAudioOutsideTheLimits() {
        assertFailsWith<IllegalArgumentException> { VoiceWav.encode(ByteArray(2)) }
        assertFailsWith<IllegalArgumentException> { VoiceWav.encode(ByteArray(VOICE_MAX_PCM_BYTES + 2)) }
        val longest = VoiceWav.encode(ByteArray(VOICE_MAX_PCM_BYTES))
        assertEquals(60_000, VoiceWav.durationMillis(VoiceWav.normalize(longest)))
        assertFailsWith<IllegalArgumentException> { VoiceWav.normalize(longest.copyOf(longest.size - 1)) }
        val tampered = VoiceWav.encode(ByteArray(VOICE_SAMPLE_RATE * 2))
        tampered[22] = 2
        assertFailsWith<IllegalArgumentException> { VoiceWav.normalize(tampered) }
        tampered[22] = 1
        tampered[43] = 0xff.toByte()
        assertFailsWith<IllegalArgumentException> { VoiceWav.normalize(tampered) }
    }
}

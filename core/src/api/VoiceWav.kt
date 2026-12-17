package com.sebxcode.vibely.api

const val VOICE_SAMPLE_RATE = 16_000
const val VOICE_MAX_SECONDS = 60
const val VOICE_MAX_PCM_BYTES = VOICE_SAMPLE_RATE * 2 * VOICE_MAX_SECONDS
const val VOICE_MAX_UPLOAD_BYTES = VOICE_MAX_PCM_BYTES + 4096
private const val WAV_HEADER_BYTES = 44
private const val MIN_PCM_BYTES = VOICE_SAMPLE_RATE * 2 / 4

/** Mono 16-bit little-endian PCM. This keeps validation and playback identical across platforms. */
object VoiceWav {
    fun encode(pcm: ByteArray, offset: Int = 0, length: Int = pcm.size): ByteArray {
        require(offset >= 0 && length in MIN_PCM_BYTES..VOICE_MAX_PCM_BYTES && length % 2 == 0)
        require(offset <= pcm.size - length)
        return ByteArray(WAV_HEADER_BYTES + length).apply {
            putTag(0, "RIFF")
            putInt(4, size - 8)
            putTag(8, "WAVE")
            putTag(12, "fmt ")
            putInt(16, 16)
            putShort(20, 1)
            putShort(22, 1)
            putInt(24, VOICE_SAMPLE_RATE)
            putInt(28, VOICE_SAMPLE_RATE * 2)
            putShort(32, 2)
            putShort(34, 16)
            putTag(36, "data")
            putInt(40, length)
            pcm.copyInto(this, WAV_HEADER_BYTES, offset, offset + length)
        }
    }

    /** Validate the RIFF chunks and rewrite the stream with only its PCM samples. */
    fun normalize(wav: ByteArray): ByteArray {
        require(wav.size in WAV_HEADER_BYTES..VOICE_MAX_UPLOAD_BYTES)
        require(wav.hasTag(0, "RIFF") && wav.int(4) == wav.size - 8 && wav.hasTag(8, "WAVE"))
        var formatSeen = false
        var sampleOffset = -1
        var sampleSize = 0
        var index = 12
        while (index < wav.size) {
            require(index <= wav.size - 8)
            val chunkSize = wav.int(index + 4)
            val chunkStart = index + 8
            require(chunkSize in 0..(wav.size - chunkStart))
            when {
                wav.hasTag(index, "fmt ") -> {
                    require(!formatSeen && chunkSize >= 16)
                    require(wav.short(chunkStart) == 1 && wav.short(chunkStart + 2) == 1)
                    require(wav.int(chunkStart + 4) == VOICE_SAMPLE_RATE && wav.int(chunkStart + 8) == VOICE_SAMPLE_RATE * 2)
                    require(wav.short(chunkStart + 12) == 2 && wav.short(chunkStart + 14) == 16)
                    formatSeen = true
                }
                wav.hasTag(index, "data") -> {
                    require(sampleOffset < 0 && formatSeen)
                    sampleOffset = chunkStart
                    sampleSize = chunkSize
                }
            }
            index = chunkStart + chunkSize + chunkSize % 2
            require(index <= wav.size)
        }
        require(formatSeen && sampleOffset >= 0)
        return encode(wav, sampleOffset, sampleSize)
    }

    /** Read the duration of a canonical WAV returned by [encode] or [normalize]. */
    fun durationMillis(wav: ByteArray): Int = (wav.size - WAV_HEADER_BYTES) * 1000 / (VOICE_SAMPLE_RATE * 2)

    private fun ByteArray.putTag(index: Int, tag: String) {
        tag.forEachIndexed { offset, char -> this[index + offset] = char.code.toByte() }
    }

    private fun ByteArray.hasTag(index: Int, tag: String): Boolean =
        tag.indices.all { this[index + it] == tag[it].code.toByte() }

    private fun ByteArray.putShort(index: Int, value: Int) {
        this[index] = value.toByte()
        this[index + 1] = (value ushr 8).toByte()
    }

    private fun ByteArray.putInt(index: Int, value: Int) {
        putShort(index, value)
        putShort(index + 2, value ushr 16)
    }

    private fun ByteArray.short(index: Int): Int =
        (this[index].toInt() and 0xff) or ((this[index + 1].toInt() and 0xff) shl 8)

    private fun ByteArray.int(index: Int): Int = short(index) or (short(index + 2) shl 16)
}

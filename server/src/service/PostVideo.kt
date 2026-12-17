package com.sebxcode.vibely.server.service

import java.nio.ByteBuffer

internal const val MAX_POST_VIDEO = 10 * 1024 * 1024

/** Inspect bounded ISO BMFF boxes without decoding untrusted video in the API process. */
internal fun validateAndScrubPostVideo(bytes: ByteArray) {
    require(bytes.size in 32..MAX_POST_VIDEO)
    val input = ByteBuffer.wrap(bytes)
    fun tag(offset: Int) = String(bytes,offset,4,Charsets.ISO_8859_1)
    var remaining = 4096
    fun boxes(start: Int, end: Int, visit: (String,Int,Int) -> Unit) {
        var offset = start
        while (offset < end) {
            require(--remaining >= 0 && end-offset >= 8)
            val size = input.getInt(offset)
            require(size in 8..(end-offset))
            val type = tag(offset+4)
            if (type in setOf("udta","meta","uuid","free","skip","loci","©xyz","XMP ")) {
                // Preserve chunk offsets while removing user data and padding in place.
                input.putInt(offset+4, 0x66726565) // free
                bytes.fill(0,offset+8,offset+size)
            } else visit(type,offset+8,offset+size)
            offset += size
        }
    }
    require(tag(4) == "ftyp" && input.getInt(0) >= 16)
    var data = false
    var video = false
    boxes(0,bytes.size) { type, begin, end ->
        when (type) {
            "ftyp" -> require(end-begin >= 8 && tag(begin) in setOf("isom","iso2","iso4","iso5","iso6","mp41","mp42","avc1","M4V ","MSNV","dash"))
            "mdat" -> data = data || end > begin
            "moov" -> boxes(begin,end) { child, a, b ->
                if (child == "trak") boxes(a,b) { track,c,d ->
                    if (track == "mdia") {
                        var handler: String? = null
                        boxes(c,d) { media,e,f ->
                            if (media == "hdlr") {
                                require(handler == null && f-e >= 12)
                                handler = tag(e+8)
                            }
                        }
                        require(handler == "vide" || handler == "soun")
                        if (handler == "vide") video = true
                    }
                }
            }
        }
    }
    require(data && video)
}

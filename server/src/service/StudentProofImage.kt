package com.sebxcode.vibely.server.service

import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.ImageIO
import javax.imageio.stream.MemoryCacheImageInputStream
import kotlin.math.ceil
import kotlin.math.max

/** Decode with subsampling, strip source metadata and store a bounded, single-frame JPEG. */
internal fun studentProofJpeg(input: ByteArray): ByteArray =
    privateJpeg(input, "Recadrez la photo sur le justificatif.")

internal fun privateJpeg(input: ByteArray, sizeError: String): ByteArray {
    require(input.size in 1..5 * 1024 * 1024)
    try {
        MemoryCacheImageInputStream(input.inputStream()).use { stream ->
            val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull()
                ?: throw IllegalArgumentException("Choisissez une image JPEG ou PNG.")
            try {
                require(reader.formatName.lowercase() in setOf("jpeg", "png")) { "Choisissez une image JPEG ou PNG." }
                reader.input = stream
                val width = reader.getWidth(0)
                val height = reader.getHeight(0)
                require(width > 0 && height > 0 && width.toLong() * height <= 50_000_000) { "Dimensions invalides." }
                val sample = ceil(max(width, height) / 1600.0).toInt().coerceAtLeast(1)
                val params = reader.defaultReadParam.apply { setSourceSubsampling(sample, sample, 0, 0) }
                val image = reader.read(0, params)
                val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
                val graphics = rgb.createGraphics()
                try { graphics.drawImage(image, 0, 0, Color.WHITE, null) } finally { graphics.dispose() }
                return ByteArrayOutputStream().use { out ->
                    ImageIO.write(rgb, "jpg", out)
                    require(out.size() <= 950_000) { sizeError }
                    out.toByteArray()
                }
            } finally { reader.dispose() }
        }
    } catch (e: IOException) { throw IllegalArgumentException("Image illisible.") }
}

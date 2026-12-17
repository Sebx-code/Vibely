package com.sebxcode.vibely.server.utils

import io.ktor.http.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

data class ImageFormat(val extension: String, val contentType: ContentType)
data class StoredPhoto(val bytes: ByteArray, val contentType: ContentType)

object PhotoStorage {
    const val MAX_PHOTO_BYTES = 5 * 1024 * 1024

    private val SAFE_ID = Regex("[A-Za-z0-9_-]{1,128}")

    private val formats = listOf(
        ImageFormat("jpg", ContentType.Image.JPEG),
        ImageFormat("png", ContentType.Image.PNG),
        ImageFormat("webp", ContentType("image", "webp")),
        ImageFormat("gif", ContentType.Image.GIF)
    )

    fun rootDir(): Path {
        val configured = System.getenv("UPLOAD_DIR")?.takeIf { it.isNotBlank() } ?: "uploads/photos"
        return Paths.get(configured).toAbsolutePath().normalize()
    }

    fun isSafeId(id: String): Boolean = SAFE_ID.matches(id)

    /** Detects supported image formats strictly from file header magic bytes. */
    fun detectImageFormat(bytes: ByteArray): ImageFormat? {
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return formats[0] // JPEG
        }
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return formats[1] // PNG
        }
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return formats[2] // WebP
        }
        if (bytes.size >= 6 &&
            bytes[0] == 'G'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()
        ) {
            return formats[3] // GIF
        }
        return null
    }

    fun save(photoId: String, bytes: ByteArray, format: ImageFormat, baseDir: Path = rootDir()): Path {
        require(isSafeId(photoId)) { "Invalid photo identifier" }
        require(bytes.isNotEmpty() && bytes.size <= MAX_PHOTO_BYTES) { "Invalid photo size" }
        val dir = baseDir.toAbsolutePath().normalize()
        Files.createDirectories(dir)
        // Clean up any prior extension just in case
        delete(photoId, dir)
        val target = dir.resolve("$photoId.${format.extension}").normalize()
        require(target.parent == dir) { "Invalid storage target" }
        Files.write(target, bytes)
        return target
    }

    fun load(photoId: String, baseDir: Path = rootDir()): StoredPhoto? {
        if (!isSafeId(photoId)) return null
        val dir = baseDir.toAbsolutePath().normalize()
        for (format in formats) {
            val target = dir.resolve("$photoId.${format.extension}").normalize()
            if (target.parent == dir && Files.isRegularFile(target)) {
                return StoredPhoto(Files.readAllBytes(target), format.contentType)
            }
        }
        return null
    }

    fun delete(photoId: String, baseDir: Path = rootDir()) {
        if (!isSafeId(photoId)) return
        val dir = baseDir.toAbsolutePath().normalize()
        if (!Files.isDirectory(dir)) return
        for (format in formats) {
            val target = dir.resolve("$photoId.${format.extension}").normalize()
            if (target.parent == dir) {
                Files.deleteIfExists(target)
            }
        }
    }
}

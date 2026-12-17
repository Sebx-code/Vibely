package com.sebxcode.vibely.server.service

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.sebxcode.vibely.server.dto.ApiSuccess
import com.sebxcode.vibely.server.dto.PhotoResponse
import com.sebxcode.vibely.server.exception.ConflictException
import com.sebxcode.vibely.server.exception.ResourceNotFoundException
import com.sebxcode.vibely.server.mapper.toResponse
import com.sebxcode.vibely.server.models.UserPhoto
import com.sebxcode.vibely.server.repository.BlockRepository
import com.sebxcode.vibely.server.repository.UserRepository
import com.sebxcode.vibely.server.request.AddPhotoRequest
import com.sebxcode.vibely.server.utils.PhotoStorage
import com.sebxcode.vibely.server.utils.StoredPhoto
import com.sebxcode.vibely.server.utils.canViewProfile

class PhotoService(private val userRepo: UserRepository, private val blockRepo: BlockRepository) {
    private fun normalize(photos: List<UserPhoto>): List<UserPhoto> {
        val primary = photos.firstOrNull { it.isPrimary } ?: photos.minByOrNull { it.displayOrder }
        return photos.map { it.copy(isPrimary = it.id == primary?.id) }
    }

    private suspend fun addToAlbum(id: String, photo: UserPhoto): UserPhoto {
        val photos = userRepo.mutatePhotos(photo.userId) { current ->
            if (current.size >= 6) throw ConflictException("Maximum 6 photos.")
            val other = if (photo.isPrimary) current.map { it.copy(isPrimary = false) } else current
            normalize(other + photo.copy(id = id))
        }
        return photos.single { it.id == id }
    }

    suspend fun addPhoto(uid: String, request: AddPhotoRequest): PhotoResponse {
        val photo = addToAlbum(userRepo.newPhotoId(),
            UserPhoto(
                userId = uid,
                storagePath = request.storagePath,
                displayOrder = request.displayOrder,
                isPrimary = request.isPrimary
            )
        )
        return photo.toResponse()
    }

    suspend fun upload(uid: String, bytes: ByteArray, displayOrder: Int, isPrimary: Boolean): PhotoResponse {
        val format = PhotoStorage.detectImageFormat(bytes)
            ?: throw IllegalArgumentException("Format d'image non supporté. Utilisez JPEG, PNG, WebP ou GIF.")

        val photoId = userRepo.newPhotoId()
        withContext(Dispatchers.IO) { PhotoStorage.save(photoId, bytes, format) }
        val photo = try {
            addToAlbum(
                photoId,
                UserPhoto(
                    id = photoId,
                    userId = uid,
                    storagePath = "/api/photos/$photoId",
                    displayOrder = displayOrder,
                    isPrimary = isPrimary
                )
            )
        } catch (e: Throwable) {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { PhotoStorage.delete(photoId) }
            throw e
        }
        return photo.toResponse()
    }

    suspend fun setPrimary(uid: String, photoId: String): ApiSuccess {
        userRepo.mutatePhotos(uid) { current ->
            if (current.none { it.id == photoId }) throw ResourceNotFoundException("Photo introuvable.")
            current.map { it.copy(isPrimary = it.id == photoId) }
        }
        return ApiSuccess("Primary photo updated")
    }

    suspend fun photos(uid: String): List<PhotoResponse> {
        val photos = userRepo.getUserPhotos(uid)
        return photos.map(UserPhoto::toResponse)
    }

    suspend fun deletePhoto(uid: String, photoId: String): ApiSuccess {
        userRepo.mutatePhotos(uid) { current ->
            if (current.none { it.id == photoId }) throw ResourceNotFoundException("Photo introuvable.")
            normalize(current.filterNot { it.id == photoId })
        }
        withContext(Dispatchers.IO) { PhotoStorage.delete(photoId) }
        return ApiSuccess("Photo deleted")
    }

    suspend fun readPhoto(uid: String, photoId: String): StoredPhoto {
        val photo=userRepo.getPhoto(photoId) ?: throw ResourceNotFoundException("Photo not found")
        val owner=userRepo.getUser(photo.userId) ?: throw ResourceNotFoundException("Photo not found")
        if(!canViewProfile(uid,owner.uid,owner.isActive,blockRepo.isBlocked(uid,owner.uid)))
            throw ResourceNotFoundException("Photo unavailable")
        val stored = withContext(Dispatchers.IO) { PhotoStorage.load(photoId) }
            ?: throw ResourceNotFoundException("Photo not found")
        return stored
    }
}

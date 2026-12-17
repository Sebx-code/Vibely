package com.sebxcode.vibely.server.routes

import io.ktor.http.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.models.UserPhoto
import com.sebxcode.vibely.server.plugins.authenticateFirebase
import com.sebxcode.vibely.server.plugins.authenticateStudent
import com.sebxcode.vibely.server.repositories.UserRepository
import com.sebxcode.vibely.server.repositories.AccountDeletion
import com.sebxcode.vibely.server.repositories.BlockRepository
import com.sebxcode.vibely.server.utils.canViewProfile
import com.sebxcode.vibely.server.utils.AgeUtil
import com.sebxcode.vibely.server.utils.PhotoStorage

fun Route.userRoutes() {
    val userRepo = UserRepository()

    route("/api/users") {

        // POST /api/users - Create profile (after Firebase Auth signup)
        post {
            val uid = authenticateFirebase() ?: return@post
            val request = call.receive<CreateUserRequest>()

            require(request.displayName.isNotBlank() && request.displayName.length <= 100) { "Invalid display name" }
            require((request.bio?.length ?: 0) <= 500) { "Biography too long" }
            require(AgeUtil.isAtLeast18(request.birthDate)) {
                "User must be at least 18 years old"
            }
            require(request.minAge >= 18) { "Minimum age must be at least 18" }
            require(request.maxAge >= request.minAge) { "Max age must be >= min age" }
            require(request.maxDistanceKm > 0) { "Max distance must be > 0" }
            request.latitude?.let {
                require(it in -90.0..90.0) { "Latitude must be between -90 and 90" }
            }
            request.longitude?.let {
                require(it in -180.0..180.0) { "Longitude must be between -180 and 180" }
            }

            val existing = userRepo.getUser(uid)
            check(existing == null) { "Profile already exists for this user" }

            val user = User(
                uid = uid,
                displayName = request.displayName,
                birthDate = request.birthDate,
                gender = request.gender,
                bio = request.bio,
                latitude = request.latitude,
                longitude = request.longitude,
                interestedIn = request.interestedIn,
                minAge = request.minAge,
                maxAge = request.maxAge,
                maxDistanceKm = request.maxDistanceKm
            )
            userRepo.createUser(user)

            call.respond(HttpStatusCode.Created, ApiSuccess("Profile created for $uid"))
        }

        // GET /api/users/me - Get own profile
        get("/me") {
            val uid = authenticateFirebase() ?: return@get
            val user = userRepo.getUser(uid)
                ?: throw NoSuchElementException("Profile not found")

            val photos = userRepo.getUserPhotos(uid)
            val interests = userRepo.getInterests(uid)

            call.respond(UserProfileResponse(
                uid = user.uid,
                displayName = user.displayName,
                birthDate = user.birthDate,
                gender = user.gender,
                bio = user.bio,
                latitude = user.latitude,
                longitude = user.longitude,
                interestedIn = user.interestedIn,
                minAge = user.minAge,
                maxAge = user.maxAge,
                maxDistanceKm = user.maxDistanceKm,
                isActive = user.isActive,
                isVerified = user.isVerified,
                photos = photos.map { PhotoResponse(it.id, it.storagePath, it.displayOrder, it.isPrimary) },
                interests = interests
            ))
        }

        // PUT /api/users/me - Update own profile
        put("/me") {
            val uid = authenticateFirebase() ?: return@put
            val request = call.receive<UpdateUserRequest>()

            val current = userRepo.getUser(uid) ?: throw NoSuchElementException("Profile not found")
            require((request.maxAge ?: current.maxAge) >= (request.minAge ?: current.minAge)) { "Invalid age range" }
            require(request.displayName?.let { it.isNotBlank() && it.length <= 100 } != false) { "Invalid display name" }
            require((request.bio?.length ?: 0) <= 500) { "Biography too long" }
            val updates = mutableMapOf<String, Any?>()
            request.displayName?.let { updates["displayName"] = it }
            request.gender?.let { updates["gender"] = it }
            request.bio?.let { updates["bio"] = it }
            request.latitude?.let {
                require(it in -90.0..90.0) { "Latitude must be between -90 and 90" }
                updates["latitude"] = it
            }
            request.longitude?.let {
                require(it in -180.0..180.0) { "Longitude must be between -180 and 180" }
                updates["longitude"] = it
            }
            if (request.clearLocation) {
                updates["latitude"] = null
                updates["longitude"] = null
            }
            request.interestedIn?.let { updates["interestedIn"] = it }
            request.minAge?.let {
                require(it >= 18) { "Min age must be at least 18" }
                updates["minAge"] = it
            }
            request.maxAge?.let { updates["maxAge"] = it }
            request.maxDistanceKm?.let {
                require(it > 0) { "Max distance must be > 0" }
                updates["maxDistanceKm"] = it
            }
            request.isActive?.let { updates["isActive"] = it }

            userRepo.updateUser(uid, updates)
            call.respond(ApiSuccess("Profile updated"))
        }

        // GET /api/users/{uid} - Public profile (safe fields only - rule #6)
        get("/{uid}") {
            val callerUid = authenticateStudent() ?: return@get
            val targetUid = call.parameters["uid"]
                ?: throw IllegalArgumentException("Missing uid parameter")

            val user = userRepo.getUser(targetUid)
                ?: throw NoSuchElementException("User not found")

            if(!canViewProfile(callerUid,targetUid,user.isActive,BlockRepository().isBlocked(callerUid,targetUid)))
                throw NoSuchElementException("Profile unavailable")
            val photos = userRepo.getUserPhotos(targetUid)
            val interests = userRepo.getInterests(targetUid)
            val age = AgeUtil.calculateAge(user.birthDate)

            // Rule #6: Never expose birthDate, lat/lng, or private preferences
            call.respond(UserResponse(
                uid = user.uid,
                displayName = user.displayName,
                age = age,
                gender = user.gender,
                bio = user.bio,
                photos = photos.map { PhotoResponse(it.id, it.storagePath, it.displayOrder, it.isPrimary) },
                interests = interests,
                isVerified = user.isVerified
            ))
        }

        // DELETE /api/users/me - Delete own account
        delete("/me") {
            val uid = authenticateFirebase(deletion=true) ?: return@delete
            AccountDeletion().delete(uid)
            call.respond(ApiSuccess("Account deleted"))
        }

        // ---- Photos ----

        // POST /api/users/me/photos
        post("/me/photos") {
            val uid = authenticateFirebase() ?: return@post
            val request = call.receive<AddPhotoRequest>()
            require(request.storagePath.isNotBlank() && request.storagePath.length <= 2048) { "Invalid photo path" }
            require(request.displayOrder in 0..100) { "Invalid photo order" }
            check(userRepo.getUser(uid) != null) { "Create your profile first" }
            check(userRepo.getUserPhotos(uid).size < 6) { "Maximum 6 photos" }
            val photo = userRepo.addPhoto(
                UserPhoto(
                    userId = uid,
                    storagePath = request.storagePath,
                    displayOrder = request.displayOrder,
                    isPrimary = request.isPrimary
                )
            )
            call.respond(HttpStatusCode.Created, PhotoResponse(photo.id, photo.storagePath, photo.displayOrder, photo.isPrimary))
        }

        // POST /api/users/me/photos/upload - Upload image bytes directly from device
        post("/me/photos/upload") {
            val uid = authenticateFirebase() ?: return@post
            val displayOrder = (call.request.queryParameters["displayOrder"]?.toIntOrNull() ?: 0)
            require(displayOrder in 0..100) { "Invalid photo order" }
            val isPrimary = call.request.queryParameters["isPrimary"]?.toBooleanStrictOrNull() ?: false

            val packet = call.receiveChannel().readBuffer(PhotoStorage.MAX_PHOTO_BYTES.toLong() + 1L)
            val bytes = packet.readByteArray()
            require(bytes.isNotEmpty()) { "Empty photo file" }
            if (bytes.size > PhotoStorage.MAX_PHOTO_BYTES) {
                call.respond(
                    HttpStatusCode.PayloadTooLarge,
                    ApiError("payload_too_large", "La photo dépasse la taille maximale de 5 Mo.")
                )
                return@post
            }

            val format = PhotoStorage.detectImageFormat(bytes)
                ?: throw IllegalArgumentException("Format d'image non supporté. Utilisez JPEG, PNG, WebP ou GIF.")

            val existingUser = userRepo.getUser(uid)
            check(existingUser != null) { "Create your profile first" }
            val existingPhotos = userRepo.getUserPhotos(uid)
            check(existingPhotos.size < 6) { "Maximum 6 photos" }

            val photoId = userRepo.newPhotoId()
            val shouldBePrimary = isPrimary || existingPhotos.isEmpty()
            PhotoStorage.save(photoId, bytes, format)
            val photo = try {
                userRepo.addPhotoWithId(
                    photoId,
                    UserPhoto(
                        id = photoId,
                        userId = uid,
                        storagePath = "/api/photos/$photoId",
                        displayOrder = displayOrder,
                        isPrimary = shouldBePrimary
                    )
                )
            } catch (e: Throwable) {
                PhotoStorage.delete(photoId)
                throw e
            }
            call.respond(HttpStatusCode.Created, PhotoResponse(photo.id, photo.storagePath, photo.displayOrder, photo.isPrimary))
        }

        // PUT /api/users/me/photos/{photoId}/primary - Set one of user's photos as primary
        put("/me/photos/{photoId}/primary") {
            val uid = authenticateFirebase() ?: return@put
            val photoId = call.parameters["photoId"]
                ?: throw IllegalArgumentException("Missing photoId")
            val photos = userRepo.getUserPhotos(uid)
            if (photos.none { it.id == photoId }) {
                throw NoSuchElementException("Photo not found")
            }
            userRepo.setPrimaryPhoto(uid, photoId)
            call.respond(ApiSuccess("Primary photo updated"))
        }

        // GET /api/users/me/photos
        get("/me/photos") {
            val uid = authenticateFirebase() ?: return@get
            val photos = userRepo.getUserPhotos(uid)
            call.respond(photos.map { PhotoResponse(it.id, it.storagePath, it.displayOrder, it.isPrimary) })
        }

        // DELETE /api/users/me/photos/{photoId}
        delete("/me/photos/{photoId}") {
            val uid = authenticateFirebase() ?: return@delete
            val photoId = call.parameters["photoId"]
                ?: throw IllegalArgumentException("Missing photoId")
            require(userRepo.getUserPhotos(uid).any { it.id == photoId }) { "Photo not found" }
            userRepo.deletePhoto(photoId)
            PhotoStorage.delete(photoId)
            call.respond(ApiSuccess("Photo deleted"))
        }

        // ---- Interests ----

        // PUT /api/users/me/interests
        put("/me/interests") {
            val uid = authenticateFirebase() ?: return@put
            val interests = call.receive<List<String>>()
            require(interests.size <= 20 && interests.all { it.isNotBlank() && it.length <= 80 }) { "Invalid interests" }
            userRepo.setInterests(uid, interests.distinct())
            call.respond(ApiSuccess("Interests updated"))
        }
    }

    // GET /api/photos/{photoId} - Serve uploaded photo bytes to authenticated users
    get("/api/photos/{photoId}") {
        val uid=authenticateFirebase() ?: return@get
        val photoId = call.parameters["photoId"]
            ?: throw IllegalArgumentException("Missing photoId")
        require(PhotoStorage.isSafeId(photoId)) { "Invalid photoId" }
        val photo=userRepo.getPhoto(photoId) ?: throw NoSuchElementException("Photo not found")
        if (uid != photo.userId && !com.sebxcode.vibely.server.service.StudentCommunityService().approved(uid)) {
            throw SecurityException("Vérifiez votre statut étudiant.")
        }
        val owner=userRepo.getUser(photo.userId) ?: throw NoSuchElementException("Photo not found")
        if(!canViewProfile(uid,owner.uid,owner.isActive,BlockRepository().isBlocked(uid,owner.uid)))
            throw NoSuchElementException("Photo unavailable")
        val stored = PhotoStorage.load(photoId)
            ?: throw NoSuchElementException("Photo not found")
        call.response.header(HttpHeaders.CacheControl, "private, no-store")
        call.respondBytes(stored.bytes, stored.contentType)
    }
}

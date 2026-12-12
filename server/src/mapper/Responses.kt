package org.example.tinder.server.mapper

import org.example.tinder.server.dto.MessageResponse
import org.example.tinder.server.dto.PhotoResponse
import org.example.tinder.server.dto.UserProfileResponse
import org.example.tinder.server.dto.UserResponse
import org.example.tinder.server.models.Message
import org.example.tinder.server.models.User
import org.example.tinder.server.models.UserPhoto
import org.example.tinder.server.utils.AgeUtil
import org.example.tinder.server.utils.TimestampUtil

fun UserPhoto.toResponse() = PhotoResponse(id, storagePath, displayOrder, isPrimary)

fun User.toPublic(photos: List<UserPhoto>, interests: List<String>) = UserResponse(
    uid, displayName, AgeUtil.calculateAge(birthDate), gender, bio, photos.map(UserPhoto::toResponse), interests, isVerified
)

fun User.toPrivate(photos: List<UserPhoto>, interests: List<String>) = UserProfileResponse(
    uid, displayName, birthDate, gender, bio, latitude, longitude, interestedIn, minAge, maxAge, maxDistanceKm,
    isActive, isVerified, photos.map(UserPhoto::toResponse), interests
)

fun Message.toResponse() = MessageResponse(id, conversationId, senderId, messageType.name, content,
    TimestampUtil.toIsoStringNonNull(sentAt), TimestampUtil.toIsoString(readAt))

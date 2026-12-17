package com.sebxcode.vibely.server.mapper

import com.sebxcode.vibely.server.dto.MessageResponse
import com.sebxcode.vibely.server.dto.PhotoResponse
import com.sebxcode.vibely.server.dto.UserProfileResponse
import com.sebxcode.vibely.server.dto.UserResponse
import com.sebxcode.vibely.server.models.Message
import com.sebxcode.vibely.server.models.User
import com.sebxcode.vibely.server.models.UserPhoto
import com.sebxcode.vibely.server.utils.AgeUtil
import com.sebxcode.vibely.server.utils.TimestampUtil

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

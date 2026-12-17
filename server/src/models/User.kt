package com.sebxcode.vibely.server.models

import com.google.cloud.Timestamp

data class User(
    val uid: String = "",
    val displayName: String = "",
    val birthDate: String = "",       // "YYYY-MM-DD"
    val gender: String? = null,
    val bio: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val interestedIn: List<String> = emptyList(),
    val minAge: Int = 18,
    val maxAge: Int = 99,
    val maxDistanceKm: Int = 50,
    val isActive: Boolean = true,
    val isVerified: Boolean = false,
    val createdAt: Timestamp? = null
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "uid" to uid,
        "displayName" to displayName,
        "birthDate" to birthDate,
        "gender" to gender,
        "bio" to bio,
        "latitude" to latitude,
        "longitude" to longitude,
        "interestedIn" to interestedIn,
        "minAge" to minAge,
        "maxAge" to maxAge,
        "maxDistanceKm" to maxDistanceKm,
        "isActive" to isActive,
        "isVerified" to isVerified,
        "createdAt" to (createdAt ?: Timestamp.now())
    )

    companion object {
        fun fromMap(map: Map<String, Any?>, uid: String): User = User(
            uid = uid,
            displayName = map["displayName"] as? String ?: "",
            birthDate = map["birthDate"] as? String ?: "",
            gender = map["gender"] as? String,
            bio = map["bio"] as? String,
            latitude = (map["latitude"] as? Number)?.toDouble(),
            longitude = (map["longitude"] as? Number)?.toDouble(),
            interestedIn = (map["interestedIn"] as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
            minAge = (map["minAge"] as? Long)?.toInt() ?: 18,
            maxAge = (map["maxAge"] as? Long)?.toInt() ?: 99,
            maxDistanceKm = (map["maxDistanceKm"] as? Long)?.toInt() ?: 50,
            isActive = map["isActive"] as? Boolean ?: true,
            isVerified = map["isVerified"] as? Boolean ?: false,
            createdAt = map["createdAt"] as? Timestamp
        )
    }
}

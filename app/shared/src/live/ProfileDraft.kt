package com.sebxcode.vibely.live
import androidx.compose.runtime.*
import com.sebxcode.vibely.api.UserProfileResponse
import com.sebxcode.vibely.data.CityResult
class ProfileDraft(me: UserProfileResponse?) {
    var name by mutableStateOf(me?.displayName.orEmpty())
    var birth by mutableStateOf(me?.birthDate.orEmpty())
    var birthDay by mutableStateOf(me?.birthDate?.split('-')?.getOrNull(2).orEmpty())
    var birthMonth by mutableStateOf(me?.birthDate?.split('-')?.getOrNull(1)?.toIntOrNull() ?: 1)
    var birthYear by mutableStateOf(me?.birthDate?.split('-')?.getOrNull(0).orEmpty())
    var bio by mutableStateOf(me?.bio.orEmpty())
    var gender by mutableStateOf(me?.gender.orEmpty())

    val selectedInterests = mutableStateListOf<String>().apply { addAll(me?.interests.orEmpty()) }
    var customInterest by mutableStateOf("")

    val interestedGenders = mutableStateListOf<String>().apply { addAll(me?.interestedIn.orEmpty()) }

    var cityQuery by mutableStateOf("")
    var cities by mutableStateOf<List<CityResult>>(emptyList())
    var city by mutableStateOf<CityResult?>(null)
    var clearLoc by mutableStateOf(false)
    var searched by mutableStateOf(false)

    var ageRange by mutableStateOf((me?.minAge ?: 18).toFloat()..(me?.maxAge ?: 99).toFloat())
    var distance by mutableStateOf((me?.maxDistanceKm ?: 50).toFloat())
    var visible by mutableStateOf(me?.isActive ?: true)
    var saved by mutableStateOf(false)

}

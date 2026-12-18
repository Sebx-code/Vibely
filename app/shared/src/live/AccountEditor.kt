package com.sebxcode.vibely.live

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.data.ApiFailure
import com.sebxcode.vibely.data.CityResult
import com.sebxcode.vibely.data.rememberPhotoPicker
import com.sebxcode.vibely.ui.*
import kotlin.time.Clock

internal val defaultInterestCatalog = mapOf(
    "Musique" to "Music", "Voyages" to "Travel", "Sport" to "Sports",
    "Café" to "Coffee", "Art" to "Art", "Nature" to "Nature",
    "Cinéma" to "Movies", "Cuisine" to "Cooking", "Photographie" to "Photography",
    "Lecture" to "Reading", "Sorties" to "Going out", "Jeux vidéo" to "Video games"
)

private val monthNamesFr = listOf(
    "Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
    "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"
)
private val monthNamesEn = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

private val genderOptions = listOf("Femme", "Homme", "Non-binaire")

@Composable
fun AccountEditor(state: LiveState, create: Boolean) {
    val me = state.me
    val draft=state.profileDraft ?: ProfileDraft(me).also {state.profileDraft=it}
    var name by draft::name
    var birth by draft::birth
    var birthDay by draft::birthDay
    var birthMonth by draft::birthMonth
    var birthYear by draft::birthYear
    var bio by draft::bio
    var gender by draft::gender
    var customInterest by draft::customInterest
    var cityQuery by draft::cityQuery
    var cities by draft::cities
    var city by draft::city
    var clearLoc by draft::clearLoc
    var searched by draft::searched
    var ageRange by draft::ageRange
    var distance by draft::distance
    var visible by draft::visible
    var saved by draft::saved
    val selectedInterests=draft.selectedInterests
    val interestedGenders=draft.interestedGenders
    var showUrlInput by remember { mutableStateOf(false) }
    var photoUrl by remember { mutableStateOf("") }
    var deleteAccount by remember {mutableStateOf(false)}
    var deletePhoto by remember { mutableStateOf<PhotoResponse?>(null) }
    var uploadingPhoto by remember { mutableStateOf(false) }

    val syncBirthDate: () -> Unit = {
        val d = birthDay.trim().padStart(2, '0')
        val m = birthMonth.toString().padStart(2, '0')
        val y = birthYear.trim()
        birth = if (y.length == 4 && d.length == 2) "$y-$m-$d" else ""
    }

    val lat = if (clearLoc) null else city?.latitude ?: me?.latitude
    val lon = if (clearLoc) null else city?.longitude ?: me?.longitude
    val todayEpochDays = (Clock.System.now().epochSeconds + 3600) / 86400 // Douala, UTC+1
    val birthValid = !create || isEligibleBirthDate(birth, todayEpochDays)
    val pendingCitySearch = cityQuery.isNotBlank() && cityQuery != city?.label
    val valid = name.trim().length in 2..60 && (state.api.isVibely || gender.isNotBlank()) && birthValid && !pendingCitySearch
    val english = LocalEnglish.current
    val tooManyPhotos = t("Tu peux ajouter jusqu’à 6 photos.", "You can add up to 6 photos.")
    val photoUploaded = t("Photo importée.", "Photo uploaded.")
    val primaryPhotoChanged = t("Photo principale mise à jour.", "Main photo updated.")
    val photoDeleted = t("Photo supprimée.", "Photo deleted.")
    val photoError = t(
        "Choisis une image JPEG, PNG ou WebP de 5 Mo maximum, puis réessaie.",
        "Choose a JPEG, PNG or WebP image up to 5 MB and try again."
    )
    val profileSaved = t("Profil enregistré.", "Profile saved.")
    val interestLimit = t("Maximum 20 centres d’intérêt de 80 caractères.", "Use up to 20 interests of 80 characters each.")

    val pickPhoto = rememberPhotoPicker(
        onPicked = { picked ->
            if (picked == null || state.busy) return@rememberPhotoPicker
            val photos = state.me?.photos.orEmpty()
            if (photos.size >= 6) {
                state.error = tooManyPhotos
                return@rememberPhotoPicker
            }
            uploadingPhoto = true
            state.action {
                try {
                    val nextOrder = (photos.maxOfOrNull { it.displayOrder } ?: -1) + 1
                    state.api.uploadPhoto(picked.bytes, picked.mimeType, nextOrder, photos.isEmpty())
                    state.me = state.api.me()
                    state.notice = photoUploaded
                } finally {
                    uploadingPhoto = false
                }
            }
        },
        onError = { msg -> state.error = if (english && state.api.isVibely) photoError else msg }
    )

    val page = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
    Box(if (create) page.safeDrawingPadding() else page, contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxSize().imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (create) {
                Text(t("Fais les présentations", "Introduce yourself"), style = MaterialTheme.typography.headlineMedium)
                ProfileInfo(
                    "shield",
                    t("Vibely est réservé aux 18–35 ans.", "Vibely is for people aged 18–35."),
                    t(
                        "Indique la date de ton justificatif pour confirmer que tu as l’âge requis. Elle reste privée et tu ne pourras plus la modifier.",
                        "Enter the date on your ID to confirm you’re eligible. It stays private and you won’t be able to change it."
                    )
                )
                Feedback(state)
            } else {
                val avatarName = me?.displayName ?: name
                val primaryPhoto = me?.photos?.firstOrNull { it.isPrimary } ?: me?.photos?.firstOrNull()
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LivePhoto(primaryPhoto?.storagePath, avatarName, Modifier.size(96.dp), avatarSize = 96.dp)
                    Text(avatarName, style = MaterialTheme.typography.headlineMedium)
                }
            }

            if (create && state.api.isVibely) {
                SectionCard(t("Confidentialité et données", "Privacy and data")) {
                    AccountDataControls(state)
                    VTextButton(
                        { deleteAccount = true }, Modifier.fillMaxWidth(),
                        enabled = !state.busy, destructive = true
                    ) { Text(t("Supprimer mon compte", "Delete my account")) }
                }
            }

            if (!create && state.api.isVibely) {
                SectionCard(t("Confidentialité et données", "Privacy and data")) {
                    ProfileInfo(
                        "lock",
                        t("Date de naissance privée", "Private date of birth"),
                        t("Ta date de naissance exacte reste privée.", "Your exact date of birth stays private.")
                    )
                    if (!state.canParticipate) {
                        VOutlinedButton({ state.showVerification = true }, Modifier.fillMaxWidth()) {
                            Text(
                                if (state.verification?.status == VerificationStatus.PENDING) {
                                    t("Suivre ma vérification", "Check verification status")
                                } else {
                                    t("Vérifier mon âge", "Verify my age")
                                }
                            )
                        }
                    }
                    val dataSaverLabel = t("Économie de données", "Data saver")
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(dataSaverLabel, style = MaterialTheme.typography.titleMedium)
                            Text(
                                t(
                                    "Charge les photos du fil à la demande et masque les images dans Explorer sur cet appareil.",
                                    "Load feed photos on demand and hide Explore images on this device."
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        VSwitch(
                            state.saveData, { state.saveData = it },
                            Modifier.semantics { contentDescription = dataSaverLabel }
                        )
                    }
                    AccountDataControls(state)
                    VTextButton(
                        { deleteAccount = true }, Modifier.fillMaxWidth(),
                        enabled = !state.busy, destructive = true
                    ) {
                        Text(t("Supprimer mon compte", "Delete my account"))
                    }
                }
            }

            SectionCard(t("Identité", "Identity")) {
                VField(
                    name,
                    { name = it.take(100); saved = false },
                    Modifier.fillMaxWidth(),
                    enabled = !state.busy,
                    label = { Text(t("Prénom", "First name")) },
                    singleLine = true
                )

                if (create) {
                    Text(t("Date de naissance", "Date of birth"), style = MaterialTheme.typography.titleMedium)
                    val singleColumn = LocalDensity.current.fontScale > 1.3f
                    val invalidDate = birthDay.isNotBlank() && birth.length == 10 && !birthValid
                    FlowRow(
                        Modifier.fillMaxWidth(),
                        maxItemsInEachRow = if (singleColumn) 1 else 3,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VField(
                            birthDay,
                            {
                                val digits = it.filter(Char::isDigit).take(2)
                                birthDay = digits
                                syncBirthDate()
                            },
                            Modifier.weight(1f),
                            enabled = !state.busy,
                            label = { Text(t("Jour", "Day")) },
                            singleLine = true,
                            isError = invalidDate,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        MonthSelect(birthMonth, !state.busy, Modifier.weight(1.4f)) { m ->
                            birthMonth = m
                            syncBirthDate()
                        }
                        VField(
                            birthYear,
                            {
                                val digits = it.filter(Char::isDigit).take(4)
                                birthYear = digits
                                syncBirthDate()
                            },
                            Modifier.weight(1.2f),
                            enabled = !state.busy,
                            label = { Text(t("Année", "Year")) },
                            singleLine = true,
                            isError = invalidDate,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                    }
                    if (invalidDate) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Glyph("info", MaterialTheme.colorScheme.error, Modifier.size(20.dp))
                            Text(
                                t(
                                    "Vérifie ta date de naissance. Tu dois avoir entre 18 et 35 ans inclus.",
                                    "Check your date of birth. You must be aged 18 to 35, inclusive."
                                ),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }

                if (!state.api.isVibely) ProfileSelect("Je m’identifie comme", gender, genderOptions, !state.busy) {
                    gender = it; saved = false
                }

                if (!state.api.isVibely) {
                    Text("Profils à voir en priorité", style = MaterialTheme.typography.labelLarge)
                    Text(
                        if (interestedGenders.isEmpty()) "Tout le monde" else interestedGenders.joinToString(", "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VFilterChip(
                            selected = interestedGenders.isEmpty(),
                            onClick = { interestedGenders.clear(); saved = false },
                            enabled = !state.busy,
                            label = { Text("Tout le monde") }
                        )
                        genderOptions.forEach { g ->
                            val isSelected = g in interestedGenders
                            VFilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) interestedGenders.remove(g) else interestedGenders.add(g)
                                    saved = false
                                },
                                enabled = !state.busy,
                                label = { Text(g) }
                            )
                        }
                    }
                }
            }

            if (!state.api.isVibely) SectionCard("Ma ville (facultatif)") {
                Text(
                    when {
                        clearLoc -> "Votre localisation sera supprimée à l’enregistrement."
                        city != null -> "Ville sélectionnée : ${city!!.label}"
                        me?.latitude != null -> "Votre zone est enregistrée. Recherchez une ville pour la modifier."
                        else -> "Ajoutez votre ville pour voir à quelle distance se trouvent les autres profils."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        cityQuery,
                        { cityQuery = it.take(100); cities = emptyList(); searched = false },
                        Modifier.weight(1f),
                        enabled = !state.busy,
                        label = { Text("Rechercher une ville") },
                        supportingText = if (pendingCitySearch) ({
                            Text(if (cities.isEmpty()) "Lancez la recherche puis choisissez votre ville." else "Sélectionnez un résultat pour enregistrer votre ville.")
                        }) else null,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    OutlinedButton(
                        { state.action { cities = state.api.searchCities(cityQuery); searched = true } },
                        enabled = !state.busy && cityQuery.trim().length >= 2,
                        shape = RoundedCornerShape(10.dp)
                    ) { Text("Chercher") }
                }
                cities.forEach { result ->
                    OutlinedCard(
                        onClick = {
                            city = result; cityQuery = result.label; cities = emptyList()
                            searched = false; clearLoc = false; saved = false
                        },
                        Modifier.fillMaxWidth(),
                        enabled = !state.busy
                    ) {
                        Text(result.label, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (searched && cities.isEmpty()) {
                    Text("Aucune ville trouvée. Essayez avec le pays (ex. Douala, Cameroun).", style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Recherche : Open-Meteo · Données : GeoNames", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (me?.latitude != null && !clearLoc) {
                        TextButton({ clearLoc = true; city = null; cityQuery = ""; cities = emptyList(); searched = false; saved = false }, enabled = !state.busy) {
                            Text("Retirer ma zone")
                        }
                    }
                }
            }

            if (create) {
                Text(
                    t("Tu pourras ajouter tes photos et ta bio plus tard.", "You can add photos and a bio later."),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!create) {
                val photos = me?.photos?.sortedWith(
                    compareByDescending<PhotoResponse> { it.isPrimary }.thenBy { it.displayOrder }
                ).orEmpty()
                SectionCard(t("Mes photos (${photos.size}/6)", "My photos (${photos.size}/6)")) {
                    Text(
                        t(
                            "Ajoute jusqu’à 6 photos (JPEG, PNG ou WebP, 5 Mo max.). Ta photo principale s’affiche en premier.",
                            "Add up to 6 photos (JPEG, PNG or WebP, up to 5 MB each). Your main photo appears first."
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uploadingPhoto) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(t("Import en cours…", "Uploading…"), style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    photos.chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { photo ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    val shape = RoundedCornerShape(14.dp)
                                    Box(
                                        Modifier.fillMaxWidth().aspectRatio(0.9f)
                                            .clip(shape)
                                            .border(
                                                if (photo.isPrimary) 2.dp else 1.dp,
                                                if (photo.isPrimary) MaterialTheme.vibe.focus else MaterialTheme.colorScheme.outlineVariant,
                                                shape
                                            )
                                    ) {
                                        LivePhoto(photo.storagePath, name, Modifier.fillMaxSize())
                                        val deleteLabel = t("Supprimer cette photo", "Delete this photo")
                                        IconButton(
                                            { deletePhoto = photo },
                                            Modifier.align(Alignment.TopEnd).padding(4.dp).size(48.dp)
                                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                                .semantics { contentDescription = deleteLabel },
                                            enabled = !state.busy
                                        ) { Glyph("close", MaterialTheme.colorScheme.onSurface) }
                                    }
                                    if (photo.isPrimary) {
                                        Row(
                                            Modifier.padding(vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Glyph("check", MaterialTheme.vibe.success, Modifier.size(20.dp))
                                            Text(t("Photo principale", "Main photo"), style = MaterialTheme.typography.bodyMedium)
                                        }
                                    } else {
                                        VTextButton(
                                            onClick = {
                                                state.action {
                                                    state.api.setPrimaryPhoto(photo.id)
                                                    state.me = state.api.me()
                                                    state.notice = primaryPhotoChanged
                                                }
                                            },
                                            enabled = !state.busy
                                        ) {
                                            Text(t("Choisir comme principale", "Make main photo"))
                                        }
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }

                    if (photos.size < 6) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            VOutlinedButton(
                                onClick = { pickPhoto() },
                                enabled = !state.busy,
                                modifier = Modifier.weight(1f)
                            ) { Text(t("Importer une photo", "Upload a photo")) }
                            if (!state.api.isVibely) TextButton(
                                onClick = { showUrlInput = !showUrlInput },
                                enabled = !state.busy
                            ) { Text(if (showUrlInput) "Masquer lien" else "Ajouter par lien") }
                        }
                        if (showUrlInput) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    photoUrl,
                                    { photoUrl = it },
                                    Modifier.weight(1f),
                                    enabled = !state.busy,
                                    label = { Text("Lien de la photo") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Button(
                                    onClick = {
                                        state.action {
                                            state.api.addPhoto(
                                                photoUrl.trim(),
                                                (photos.maxOfOrNull { it.displayOrder } ?: -1) + 1,
                                                photos.isEmpty()
                                            )
                                            state.me = state.api.me()
                                            photoUrl = ""
                                            showUrlInput = false
                                            state.notice = "Photo ajoutée."
                                        }
                                    },
                                    enabled = !state.busy && photoUrl.startsWith("https://"),
                                    shape = RoundedCornerShape(10.dp)
                                ) { Text("Ajouter") }
                            }
                        }
                    }
                }

                SectionCard(t("À propos", "About")) {
                    VField(
                        bio,
                        { bio = it.take(500); saved = false },
                        Modifier.fillMaxWidth(),
                        enabled = !state.busy,
                        label = { Text("Bio") },
                        minLines = 3,
                        supportingText = { Text("${bio.length}/500", style = MaterialTheme.typography.bodyMedium) }
                    )

                    Text(
                        t("Centres d’intérêt (${selectedInterests.size}/20)", "Interests (${selectedInterests.size}/20)"),
                        style = MaterialTheme.typography.titleMedium
                    )
                    val catalog = (defaultInterestCatalog.keys + selectedInterests).distinct()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        catalog.forEach { interest ->
                            val active = interest in selectedInterests
                            VFilterChip(
                                selected = active,
                                onClick = {
                                    if (active) {
                                        selectedInterests.remove(interest)
                                        saved = false
                                    } else if (selectedInterests.size < 20) {
                                        selectedInterests.add(interest)
                                        saved = false
                                    }
                                },
                                enabled = !state.busy,
                                label = {
                                    val label = if (english) defaultInterestCatalog[interest] ?: interest else interest
                                    Text(label, style = MaterialTheme.typography.bodyMedium)
                                }
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        VField(
                            customInterest,
                            { customInterest = it.take(48) },
                            Modifier.fillMaxWidth(),
                            enabled = !state.busy && selectedInterests.size < 20,
                            label = { Text(t("Autre intérêt", "Another interest")) },
                            singleLine = true
                        )
                        VOutlinedButton(
                            onClick = {
                                val cleaned = customInterest.trim()
                                if (cleaned.isNotEmpty() && cleaned !in selectedInterests && selectedInterests.size < 20) {
                                    selectedInterests.add(cleaned)
                                    customInterest = ""
                                    saved = false
                                }
                            },
                            enabled = !state.busy && customInterest.isNotBlank() && selectedInterests.size < 20
                        ) { Text(t("Ajouter", "Add")) }
                    }
                }

                if (!state.api.isVibely) {
                    SectionCard("Préférences de découverte") {
                        Text("Tranche d’âge : ${ageRange.start.toInt()}–${ageRange.endInclusive.toInt()} ans", style = MaterialTheme.typography.labelLarge)
                        RangeSlider(
                            ageRange,
                            { ageRange = it; saved = false },
                            valueRange = 18f..99f,
                            steps = 80,
                            enabled = !state.busy
                        )
                        Text("Distance souhaitée : ${distance.toInt()} km", style = MaterialTheme.typography.labelLarge)
                        Slider(
                            distance,
                            { distance = it; saved = false },
                            valueRange = 1f..200f,
                            steps = 198,
                            enabled = !state.busy
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Visible dans la découverte", style = MaterialTheme.typography.labelLarge)
                                Text("Désactive cette option pour mettre ton profil en pause.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            VSwitch(visible, { visible = it; saved = false }, enabled = !state.busy)
                        }
                    }
                }
            }

            val loading = state.busy && !uploadingPhoto
            VButton(
                modifier = Modifier.fillMaxWidth(),
                enabled = valid && !state.busy && !saved,
                onClick = {
                    val interests = selectedInterests.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                    val genders = interestedGenders.toList()
                    state.action {
                        require(interests.size <= 20 && interests.all { it.length <= 80 }) { interestLimit }
                        if (create) {
                            try {
                                state.api.createProfile(
                                    CreateUserRequest(
                                        name.trim(), birth, gender.ifBlank { null }, bio, lat, lon, genders,
                                        ageRange.start.toInt(), if (state.api.isVibely) 35 else ageRange.endInclusive.toInt(), distance.toInt()
                                    )
                                )
                            } catch (e: ApiFailure) {
                                if (e.status != 409) throw e
                                state.api.me()
                            }
                            state.me = state.api.me()
                            state.needsProfile = false
                        }
                        state.api.updateProfile(
                            UpdateUserRequest(
                                displayName = name.trim(),
                                gender = gender.ifBlank { null },
                                bio = bio,
                                latitude = lat,
                                longitude = lon,
                                interestedIn = genders,
                                minAge = ageRange.start.toInt(),
                                maxAge = if (state.api.isVibely) 35 else ageRange.endInclusive.toInt(),
                                maxDistanceKm = distance.toInt(),
                                clearLocation = clearLoc,
                                isActive = visible
                            )
                        )
                        state.api.interests(interests)
                        state.me = state.api.me()
                        saved = true
                        clearLoc = false
                        state.notice = profileSaved
                        state.loadAccount()
                    }
                }
            ) {
                if (loading) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                if (saved) {
                    Glyph("check", LocalContentColor.current, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    when {
                        create -> t("Créer mon profil", "Create my profile")
                        saved -> profileSaved
                        else -> t("Enregistrer", "Save changes")
                    },
                    textAlign = TextAlign.Center
                )
            }

            if (create) {
                VTextButton(
                    state::signOut,
                    Modifier.fillMaxWidth(),
                    enabled = !state.busy
                ) { Text(t("Se déconnecter", "Sign out")) }
            }
            if (!create && !state.api.isVibely) {
                VTextButton({ deleteAccount = true }, Modifier.fillMaxWidth(), enabled = !state.busy, destructive = true) {
                    Text("Supprimer mon compte")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (deleteAccount && state.api.isVibely) {
        DeleteVibelyAccountDialog(state) { deleteAccount = false }
    } else if (deleteAccount) {
        AlertDialog(
            onDismissRequest = { if (!state.busy) deleteAccount = false },
            modifier = Modifier.widthIn(max = 312.dp),
            shape = RoundedCornerShape(24.dp),
            title = { Text(t("Supprimer ton compte ?", "Delete your account?")) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        t(
                            "Ton compte, tes photos et tes échanges seront supprimés définitivement. Cette action est irréversible.",
                            "Your account, photos and messages will be permanently deleted. This can’t be undone."
                        )
                    )
                    Feedback(state)
                }
            },
            confirmButton = {
                VButton(
                    {
                        state.action {
                            state.api.deleteAccount()
                            state.signOut()
                            deleteAccount = false
                        }
                    },
                    enabled = !state.busy,
                    destructive = true
                ) { Text(t("Supprimer", "Delete")) }
            },
            dismissButton = {
                VTextButton({ deleteAccount = false }, enabled = !state.busy) { Text(t("Annuler", "Cancel")) }
            }
        )
    }
    deletePhoto?.let { photo ->
        AlertDialog(
            onDismissRequest = { if (!state.busy) deletePhoto = null },
            modifier = Modifier.widthIn(max = 312.dp),
            shape = RoundedCornerShape(24.dp),
            title = { Text(t("Supprimer cette photo ?", "Delete this photo?")) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(t("Cette photo sera retirée de ton profil.", "This photo will be removed from your profile."))
                    Feedback(state)
                }
            },
            confirmButton = {
                VButton(
                    {
                        state.action {
                            state.api.deletePhoto(photo.id)
                            state.me = state.api.me()
                            deletePhoto = null
                            state.notice = photoDeleted
                        }
                    },
                    enabled = !state.busy,
                    destructive = true
                ) { Text(t("Supprimer", "Delete")) }
            },
            dismissButton = {
                VTextButton({ deletePhoto = null }, enabled = !state.busy) { Text(t("Annuler", "Cancel")) }
            }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = VibeShape.card,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            content()
        }
    }
}

@Composable
private fun ProfileInfo(icon: String, title: String, description: String) {
    val colors = MaterialTheme.vibe
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = colors.infoContainer,
        contentColor = colors.onInfo
    ) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Glyph(icon, colors.onInfo)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun MonthSelect(selectedMonth: Int, enabled: Boolean, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val monthNames = if (LocalEnglish.current) monthNamesEn else monthNamesFr
    val fieldLabel = t("Mois", "Month")
    val selection = monthNames.getOrNull(selectedMonth - 1) ?: fieldLabel
    Box(modifier) {
        VOutlinedButton(
            { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .semantics { contentDescription = "$fieldLabel, $selection" },
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(selection, Modifier.weight(1f))
        }
        DropdownMenu(expanded && enabled, onDismissRequest = { expanded = false }) {
            monthNames.forEachIndexed { idx, label ->
                DropdownMenuItem(text = { Text(label) }, onClick = { onSelect(idx + 1); expanded = false })
            }
        }
    }
}

@Composable
private fun ProfileSelect(
    label: String,
    value: String,
    options: List<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(
                { expanded = true },
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(value.ifBlank { "Sélectionner" }, Modifier.weight(1f))
                Text("▾")
            }
            DropdownMenu(expanded && enabled, onDismissRequest = { expanded = false }) {
                (options + listOfNotNull(value.takeIf { it.isNotBlank() && it !in options })).forEach { option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = { onSelect(option); expanded = false })
                }
            }
        }
    }
}

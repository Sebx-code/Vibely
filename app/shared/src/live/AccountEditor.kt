package org.example.tinder.live

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import org.example.tinder.api.*
import org.example.tinder.data.ApiFailure
import org.example.tinder.data.CityResult
import org.example.tinder.data.rememberPhotoPicker
import org.example.tinder.ui.*
import kotlin.time.Clock

private val defaultInterestCatalog = listOf(
    "Musique", "Voyages", "Sport", "Café", "Art", "Nature",
    "Cinéma", "Cuisine", "Photographie", "Lecture", "Sorties", "Jeux vidéo"
)

private val monthNamesFr = listOf(
    "Janvier", "Février", "Mars", "Avril", "Mai", "Juin",
    "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre"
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
    val todayEpochDays = Clock.System.now().epochSeconds / 86400
    val birthValid = !create || isAdultBirthDate(birth, todayEpochDays)
    val pendingCitySearch = cityQuery.isNotBlank() && cityQuery != city?.label
    val valid = name.trim().length in 2..60 && (state.api.isVibely || gender.isNotBlank()) && birthValid && !pendingCitySearch

    val pickPhoto = rememberPhotoPicker(
        onPicked = { picked ->
            if (picked == null) return@rememberPhotoPicker
            val photos = state.me?.photos.orEmpty()
            if (photos.size >= 6) {
                state.error = "Maximum 6 photos autorisées."
                return@rememberPhotoPicker
            }
            uploadingPhoto = true
            state.action {
                try {
                    val nextOrder = (photos.maxOfOrNull { it.displayOrder } ?: -1) + 1
                    state.api.uploadPhoto(picked.bytes, picked.mimeType, nextOrder, photos.isEmpty())
                    state.me = state.api.me()
                    state.notice = "Photo importée avec succès."
                } finally {
                    uploadingPhoto = false
                }
            }
        },
        onError = { msg -> state.error = msg }
    )

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxSize().imePadding()
                .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                if (create) "Compléter votre profil" else "Mon profil et préférences",
                style = MaterialTheme.typography.headlineMedium
            )
            if (create) {
                Text(
                    "18 ans minimum. Votre date exacte et vos coordonnées précises restent privées.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Feedback(state)
            }

            // ---- Section 1 : Identité ----
            SectionCard("Identité") {
                OutlinedTextField(
                    name,
                    { name = it.take(100); saved = false },
                    Modifier.fillMaxWidth(),
                    enabled = !state.busy,
                    label = { Text("Prénom") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp)
                )

                if (create) {
                    Text("Date de naissance (18+ requis)", style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            birthDay,
                            {
                                val digits = it.filter(Char::isDigit).take(2)
                                birthDay = digits
                                syncBirthDate()
                            },
                            Modifier.weight(1f),
                            enabled = !state.busy,
                            label = { Text("Jour") },
                            placeholder = { Text("JJ") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp)
                        )
                        MonthSelect(birthMonth, !state.busy, Modifier.weight(1.4f)) { m ->
                            birthMonth = m
                            syncBirthDate()
                        }
                        OutlinedTextField(
                            birthYear,
                            {
                                val digits = it.filter(Char::isDigit).take(4)
                                birthYear = digits
                                syncBirthDate()
                            },
                            Modifier.weight(1.2f),
                            enabled = !state.busy,
                            label = { Text("Année") },
                            placeholder = { Text("AAAA") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                    if (birth.length == 10 && !birthValid) {
                        Text(
                            "Vous devez avoir au moins 18 ans avec une date valide.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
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
                    FilterChip(
                        selected = interestedGenders.isEmpty(),
                        onClick = { interestedGenders.clear(); saved = false },
                        enabled = !state.busy,
                        label = { Text("Tout le monde") }
                    )
                    genderOptions.forEach { g ->
                        val isSelected = g in interestedGenders
                        FilterChip(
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
                    "Vous pourrez ensuite ajouter vos photos et votre bio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (!create) {
                // ---- Section 2 : Photos (Grille 2x3 + Import appareil) ----
                SectionCard("Mes photos (${me?.photos?.size ?: 0}/6)") {
                    Text(
                        "Importez jusqu’à 6 photos depuis votre appareil (JPEG, PNG, WebP, max 5 Mo). La photo principale s’affiche en premier.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (uploadingPhoto) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = TinderColors.Primary)
                            Text("Import de la photo en cours…", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    val photos = me?.photos?.sortedWith(compareByDescending<PhotoResponse> { it.isPrimary }.thenBy { it.displayOrder }).orEmpty()
                    val slotCount = (photos.size + 1).coerceAtMost(6)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (row in 0 until (slotCount + 2) / 3) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                for (col in 0 until 3) {
                                    val slotIndex = row * 3 + col
                                    if (slotIndex >= slotCount) {
                                        Spacer(Modifier.weight(1f))
                                        continue
                                    }
                                    val photo = photos.getOrNull(slotIndex)
                                    Box(Modifier.weight(1f).aspectRatio(0.76f)) {
                                        if (photo != null) {
                                            Box(
                                                Modifier.fillMaxSize()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .border(
                                                        width = if (photo.isPrimary) 2.5.dp else 1.dp,
                                                        color = if (photo.isPrimary) TinderColors.Primary else MaterialTheme.colorScheme.outlineVariant,
                                                        shape = RoundedCornerShape(12.dp)
                                                    )
                                            ) {
                                                LivePhoto(photo.storagePath, name, Modifier.fillMaxSize())

                                                // Delete button top-right
                                                Surface(
                                                    onClick = { if (!state.busy) deletePhoto = photo },
                                                    shape = CircleShape,
                                                    color = Color.Black.copy(alpha = 0.65f),
                                                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(28.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Glyph("close", Color.White, Modifier.size(14.dp))
                                                    }
                                                }

                                                // Primary badge or Set-as-primary pill at bottom
                                                if (photo.isPrimary) {
                                                    Text(
                                                        "Principale",
                                                        modifier = Modifier
                                                            .align(Alignment.BottomStart)
                                                            .padding(6.dp)
                                                            .clip(RoundedCornerShape(12.dp))
                                                            .background(TinderColors.Primary)
                                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                                        color = Color.White,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                } else {
                                                    Surface(
                                                        onClick = {
                                                            if (!state.busy) {
                                                                state.action {
                                                                    state.api.setPrimaryPhoto(photo.id)
                                                                    state.me = state.api.me()
                                                                    state.notice = "Photo principale mise à jour."
                                                                }
                                                            }
                                                        },
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = Color.Black.copy(alpha = 0.65f),
                                                        modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                                                    ) {
                                                        Text(
                                                            "★ Principale",
                                                            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                            color = Color.White,
                                                            style = MaterialTheme.typography.labelSmall
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            val canAdd = slotIndex == photos.size && photos.size < 6 && !state.busy
                                            Surface(
                                                onClick = { if (canAdd) pickPhoto() },
                                                enabled = canAdd,
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (canAdd) 0.7f else 0.35f),
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (canAdd) TinderColors.Primary.copy(alpha = 0.6f)
                                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                                ),
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                Column(
                                                    Modifier.fillMaxSize().padding(8.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.Center
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (canAdd) TinderColors.Primary else MaterialTheme.colorScheme.outlineVariant,
                                                        modifier = Modifier.size(32.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Text("+", color = Color.White, style = MaterialTheme.typography.titleMedium)
                                                        }
                                                    }
                                                    if (canAdd) {
                                                        Spacer(Modifier.height(6.dp))
                                                        Text(
                                                            "Importer",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = TinderColors.Primary,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (photos.size < 6) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { pickPhoto() },
                                enabled = !state.busy,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) { Text("Importer une photo") }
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

                // ---- Section 3 : À propos et intérêts ----
                SectionCard("À propos & Intérêts") {
                    OutlinedTextField(
                        bio,
                        { bio = it.take(500); saved = false },
                        Modifier.fillMaxWidth(),
                        enabled = !state.busy,
                        label = { Text("Biographie") },
                        minLines = 3,
                        supportingText = { Text("${bio.length}/500") },
                        shape = RoundedCornerShape(12.dp)
                    )

                    Text(
                        "Intérêts (${selectedInterests.size}/20)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    val catalog = (defaultInterestCatalog + selectedInterests).distinct()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        catalog.forEach { interest ->
                            val active = interest in selectedInterests
                            FilterChip(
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
                                label = { Text(interest) }
                            )
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            customInterest,
                            { customInterest = it.take(48) },
                            Modifier.weight(1f),
                            enabled = !state.busy && selectedInterests.size < 20,
                            label = { Text("Ajouter un intérêt") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedButton(
                            onClick = {
                                val cleaned = customInterest.trim()
                                if (cleaned.isNotEmpty() && cleaned !in selectedInterests && selectedInterests.size < 20) {
                                    selectedInterests.add(cleaned)
                                    customInterest = ""
                                    saved = false
                                }
                            },
                            enabled = !state.busy && customInterest.isNotBlank() && selectedInterests.size < 20,
                            shape = RoundedCornerShape(10.dp)
                        ) { Text("+ Ajouter") }
                    }
                }

                // ---- Section 4 : Préférences de découverte ----
                SectionCard(if (state.api.isVibely) "Confidentialité et données" else "Préférences de découverte") {
                    if (state.api.isVibely) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Économie de données", style = MaterialTheme.typography.labelLarge)
                                Text("Charger les photos du fil sur demande et masquer les images dans Explorer pour cette session.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Switch(state.saveData, { state.saveData = it })
                        }
                    }
                    if (!state.api.isVibely) {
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
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Visible dans la découverte", style = MaterialTheme.typography.labelLarge)
                            Text("Désactivez pour mettre votre profil en pause.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(visible, { visible = it; saved = false }, enabled = !state.busy)
                    }
                }


            }

            ActionButton(
                text = if (create) "Créer mon profil" else if (saved) "Profil enregistré ✓" else "Enregistrer les modifications",
                modifier = Modifier.fillMaxWidth(),
                enabled = valid && !state.busy && !saved,
                loading = state.busy && !uploadingPhoto
            ) {
                val interests = selectedInterests.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                val genders = interestedGenders.toList()
                state.action {
                    require(interests.size <= 20 && interests.all { it.length <= 80 }) { "Maximum 20 intérêts de 80 caractères." }
                    if (create) {
                        try {
                            state.api.createProfile(
                                CreateUserRequest(
                                    name.trim(), birth, gender.ifBlank { null }, bio, lat, lon, genders,
                                    ageRange.start.toInt(), ageRange.endInclusive.toInt(), distance.toInt()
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
                            maxAge = ageRange.endInclusive.toInt(),
                            maxDistanceKm = distance.toInt(),
                            clearLocation = clearLoc,
                            isActive = visible
                        )
                    )
                    state.api.interests(interests)
                    state.me = state.api.me()
                    saved = true
                    clearLoc = false
                    state.notice = "Profil enregistré."
                    state.loadAccount()
                }
            }

            if (create) {
                TextButton(
                    state::signOut,
                    Modifier.fillMaxWidth(),
                    enabled = !state.busy
                ) { Text("Déconnexion") }
            }
            if(!create) TextButton({deleteAccount=true},enabled=!state.busy,modifier=Modifier.fillMaxWidth()) {Text("Supprimer mon compte",color=MaterialTheme.colorScheme.error)}
            Spacer(Modifier.height(16.dp))
        }
    }

    if(deleteAccount) AlertDialog(onDismissRequest={if(!state.busy) deleteAccount=false},
        title={Text("Supprimer définitivement votre compte ?")},
        text={Column {Text("Votre compte, vos photos et vos échanges seront supprimés. Cette action est irréversible.");Feedback(state)}},
        confirmButton={TextButton({state.action {state.api.deleteAccount();state.signOut();deleteAccount=false}},enabled=!state.busy) {Text("Supprimer définitivement")}},
        dismissButton={TextButton({deleteAccount=false},enabled=!state.busy) {Text("Annuler")}})
    deletePhoto?.let { photo ->
        AlertDialog(
            onDismissRequest = { if (!state.busy) deletePhoto = null },
            title = { Text("Supprimer cette photo ?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cette photo sera retirée de votre profil.")
                    Feedback(state)
                }
            },
            confirmButton = {
                TextButton(
                    {
                        state.action {
                            state.api.deletePhoto(photo.id)
                            state.me = state.api.me()
                            deletePhoto = null
                            state.notice = "Photo supprimée."
                        }
                    },
                    enabled = !state.busy
                ) { Text("Supprimer", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton({ deletePhoto = null }, enabled = !state.busy) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(Modifier.padding(bottom = 8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }
}

@Composable
private fun MonthSelect(selectedMonth: Int, enabled: Boolean, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                monthNamesFr.getOrElse(selectedMonth - 1) { "Mois" },
                Modifier.weight(1f),
                maxLines = 1
            )
            Text("▾")
        }
        DropdownMenu(expanded && enabled, onDismissRequest = { expanded = false }) {
            monthNamesFr.forEachIndexed { idx, label ->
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

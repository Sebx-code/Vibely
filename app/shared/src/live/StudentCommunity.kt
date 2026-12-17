package com.sebxcode.vibely.live

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.sebxcode.vibely.api.VerificationStatus
import com.sebxcode.vibely.ui.*
import com.sebxcode.vibely.data.PickedPhoto
import com.sebxcode.vibely.data.rememberPhotoPicker

@Composable
internal fun VerificationScreen(state: LiveState) {
    var selected by remember { mutableStateOf<PickedPhoto?>(null) }
    var confirmDeletion by remember { mutableStateOf(false) }
    val picker = rememberPhotoPicker({ if (it != null) selected = it }, { state.error = it })
    val status = state.verification?.status
    val inFeed = state.canReadFeed
    LaunchedEffect(status, inFeed) {
        if (inFeed) return@LaunchedEffect
        while (status == VerificationStatus.PENDING) {
            delay(15000)
            state.action { state.loadAccount() }
        }
    }
    val container = if (inFeed) Modifier.fillMaxWidth() else Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
    Column(container.verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(when (status) {
            VerificationStatus.PENDING -> t("On vérifie ton âge", "We’re checking your age")
            VerificationStatus.SUSPENDED -> if (state.verification?.restriction == "BAN")
                t("Compte banni", "Account banned") else t("Compte suspendu", "Account suspended")
            VerificationStatus.OUT_OF_RANGE -> t("Vibely, de 18 à 35 ans", "Vibely is for ages 18 to 35")
            else -> t("Vérifie ton âge", "Verify your age")
        }, style = MaterialTheme.typography.headlineMedium)
        Feedback(state)
        when (status) {
            VerificationStatus.PENDING -> Text(if (inFeed) t("Tu peux continuer à lire le fil. Dès que ton âge sera confirmé, tu pourras participer.", "Keep reading the feed. Once your age is confirmed, you can join in.") else t("Ta demande est en cours de vérification.", "Your request is under review."))
            VerificationStatus.UNVERIFIED, VerificationStatus.REJECTED, VerificationStatus.EXPIRED -> {
                if (status == VerificationStatus.EXPIRED) Text(t("Ta vérification a expiré. Envoie une photo récente.", "Your verification has expired. Send a new photo."))
                if (status == VerificationStatus.REJECTED) Notice(t("Il nous faut une nouvelle photo. ", "Please upload a new photo. ") + state.verification?.reason.orEmpty(), Tone.Warning)
                Notice(t("Tu peux déjà lire le fil. Pour participer, confirme que tu as entre 18 et 35 ans.",
                    "You can read the feed now. To participate, confirm you’re aged 18 to 35."), Tone.Info, "shield")
                Text(t("Choisis une photo d’un document officiel où on lit clairement ta date de naissance. Avant l’envoi, masque ton nom, ta photo, ton adresse, les numéros et les codes.", "Choose a photo of an official document showing your date of birth. Cover your name, photo, address, numbers and codes first."))
                Text(t("Seule l’équipe de vérification voit ce document. Sa suppression est programmée dès la décision.", "Only the review team sees this document. It’s queued for deletion as soon as a decision is made."), style = MaterialTheme.typography.bodySmall)
                VOutlinedButton(onClick = picker, enabled = !state.busy) { Text(if (selected == null) t("Choisir une photo", "Choose a photo") else t("Changer de photo", "Change photo")) }
                selected?.let { photo ->
                    Text(photo.fileName)
                    ActionButton(t("Envoyer pour vérification", "Submit for review"), Modifier.fillMaxWidth(), loading = state.busy) {
                        state.action { state.verification = state.api.submitProof(photo); selected = null }
                    }
                }
            }
            VerificationStatus.OUT_OF_RANGE -> Text(t("D’après ta date de naissance, tu n’as pas accès à la communauté. Vibely est ouvert du jour de tes 18 ans à la veille de tes 36 ans.", "Based on your birth date, you can’t access the community. Vibely is open from your 18th birthday until the day before you turn 36."))
            VerificationStatus.SUSPENDED -> {
                if (state.verification?.restriction == "SUSPEND")
                    Text(t("La suspension dure 7 jours à compter de la décision.", "The suspension lasts 7 days from the decision."))
                Text(t("Contacte l’assistance pour en savoir plus.", "Contact support for details."))
            }
            else -> Text(t("Chargement de ton statut…", "Loading your status…"))
        }
        VTextButton(onClick = { state.action { state.loadAccount() } }, enabled = !state.busy) { Text(t("Actualiser mon statut", "Refresh status")) }
        if (inFeed) {
            VTextButton(onClick = { state.showVerification = false }) { Text(t("Fermer", "Close")) }
        } else {
            VTextButton(onClick = state::signOut, enabled = !state.busy) { Text(t("Déconnexion", "Sign out")) }
            VTextButton(onClick = { confirmDeletion = true }, enabled = !state.busy) { Text(t("Supprimer mon compte", "Delete my account")) }
        }
    }
    if (confirmDeletion) {
        AlertDialog(onDismissRequest = { confirmDeletion = false },
            title = { Text(t("Supprimer ton compte ?", "Delete your account?")) },
            text = { Text(t("Ton profil et ton justificatif seront supprimés.", "Your profile and document will be permanently deleted.")) },
            dismissButton = { VTextButton({ confirmDeletion = false }) { Text(t("Annuler", "Cancel")) } },
            confirmButton = { VTextButton({
                confirmDeletion = false
                state.action { state.api.deleteAccount(); state.signOut() }
            }, destructive = true) { Text(t("Supprimer", "Delete")) } })
    }
}

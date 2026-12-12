package org.example.tinder.live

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
import org.example.tinder.api.StudentStatus
import org.example.tinder.data.PickedPhoto
import org.example.tinder.data.rememberPhotoPicker

@Composable
internal fun VerificationScreen(state: LiveState) {
    var selected by remember { mutableStateOf<PickedPhoto?>(null) }
    var confirmDeletion by remember { mutableStateOf(false) }
    val picker = rememberPhotoPicker({ if (it != null) selected = it }, { state.error = it })
    val status = state.verification?.status
    LaunchedEffect(status) {
        while (status == StudentStatus.PENDING) {
            delay(15000)
            state.action { state.loadAccount() }
        }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Vérification étudiante", style = MaterialTheme.typography.headlineMedium)
        Feedback(state)
        when (status) {
            StudentStatus.PENDING -> Text("Votre justificatif est en cours d’examen. Le fil s’ouvrira dès que votre demande sera acceptée.")
            StudentStatus.UNVERIFIED, StudentStatus.REJECTED -> {
                if (status == StudentStatus.REJECTED) Text("Nouvelle photo demandée. " + state.verification?.reason.orEmpty())
                Text("Choisissez une photo lisible de votre carte ou attestation pour l’année en cours. Vous pouvez masquer le matricule et le QR code.")
                Text("Seule l’équipe de vérification peut consulter le justificatif. L’image est supprimée après la décision.")
                OutlinedButton(onClick = picker, enabled = !state.busy) { Text(if (selected == null) "Choisir une photo" else "Changer de photo") }
                selected?.let { photo ->
                    Text(photo.fileName)
                    Button(onClick = { state.action { state.verification = state.api.submitProof(photo); selected = null } }, enabled = !state.busy) {
                        Text("Envoyer pour vérification")
                    }
                }
            }
            else -> Text("Chargement de votre statut…")
        }
        TextButton(onClick = { state.action { state.loadAccount() } }, enabled = !state.busy) { Text("Actualiser mon statut") }
        TextButton(onClick = state::signOut, enabled = !state.busy) { Text("Déconnexion") }
        TextButton(onClick = { confirmDeletion = true }, enabled = !state.busy) { Text("Supprimer mon compte") }
    }
    if (confirmDeletion) {
        AlertDialog(onDismissRequest = { confirmDeletion = false },
            title = { Text("Supprimer votre compte ?") },
            text = { Text("Votre profil et votre justificatif seront supprimés.") },
            dismissButton = { TextButton({ confirmDeletion = false }) { Text("Annuler") } },
            confirmButton = { TextButton({
                confirmDeletion = false
                state.action { state.api.deleteAccount(); state.signOut() }
            }) { Text("Supprimer") } })
    }
}

@Composable
internal fun CommunityFeed(state: LiveState) {
    var draft by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Communauté", style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(draft, { if (it.length <= 500) draft = it }, modifier = Modifier.fillMaxWidth(),
                    enabled = !state.busy, label = { Text("Quoi de neuf ?") }, maxLines = 5)
                Button(enabled = draft.isNotBlank() && !state.busy, onClick = {
                    state.action {
                        val post = state.api.publish(draft.trim())
                        draft = ""
                        state.feed = listOf(post) + state.feed
                    }
                }) { Text("Publier") }
            }
        }
        if (state.feed.isEmpty()) item { Text("Aucune publication pour le moment. Lancez la conversation !") }
        items(state.feed, key = { it.id }) { post ->
            HorizontalDivider()
            Text(post.author, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
            Text(post.text)
        }
    }
}

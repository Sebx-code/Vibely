package com.sebxcode.vibely.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sebxcode.vibely.data.AccountExportResult
import com.sebxcode.vibely.data.ApiFailure
import com.sebxcode.vibely.data.rememberAccountExportSaver
import com.sebxcode.vibely.ui.VButton
import com.sebxcode.vibely.ui.VOutlinedButton
import com.sebxcode.vibely.ui.VTextButton
import com.sebxcode.vibely.ui.t
import kotlinx.coroutines.CancellationException

@Composable
internal fun AccountDataControls(state: LiveState) {
    if (!state.api.isVibely) return
    val accountId = state.api.session?.uid ?: return
    key(accountId) {
        var pending by remember { mutableStateOf(false) }
        var status by remember { mutableStateOf<AccountExportResult?>(null) }
        var error by remember { mutableStateOf<String?>(null) }
        val save = rememberAccountExportSaver { result ->
            if (state.api.session?.uid == accountId) {
                status = result
                pending = false
            }
        }
        Text(
            t(
                "Le fichier JSON contient ton profil, tes publications, les messages que tu as envoyés et ton activité. Les fichiers multimédias et les justificatifs d’âge ne sont pas inclus.",
                "The JSON file contains your profile, posts, messages you sent, and activity. Media files and proof of age are excluded.",
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        VOutlinedButton(
            onClick = {
                state.action {
                    status = null
                    error = null
                    pending = true
                    try {
                        val bytes = state.api.exportAccount()
                        if (state.api.session?.uid == accountId) save(bytes)
                        else pending = false
                    } catch (failure: CancellationException) {
                        pending = false
                        throw failure
                    } catch (failure: Exception) {
                        pending = false
                        error = (failure as? ApiFailure)?.message
                        status = AccountExportResult.FAILED
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = !pending && !state.busy,
        ) { Text(if (pending) t("Préparation de l’export…", "Preparing export…") else t("Exporter mes données", "Export my data")) }
        val message = when (status) {
            AccountExportResult.SAVED -> t("Export enregistré. Garde ce fichier dans un endroit sûr.", "Export saved. Keep this file somewhere safe.")
            AccountExportResult.FAILED -> error ?: t("Impossible d’enregistrer l’export. Réessaie.", "Couldn’t save the export. Try again.")
            else -> null
        }
        message?.let {
            Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun DeleteVibelyAccountDialog(state: LiveState, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!state.busy) onDismiss() },
        title = { Text(t("Supprimer définitivement ton compte ?", "Permanently delete your account?")) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(t(
                    "Ton profil, tes publications et tes conversations seront supprimés. Les images, vidéos et justificatifs associés seront effacés en arrière-plan. Cette action est irréversible.",
                    "Your profile, posts, and conversations will be deleted. Associated images, videos, and proof of age are removed in the background. This can’t be undone.",
                ))
                Feedback(state)
            }
        },
        dismissButton = {
            VTextButton(onDismiss, enabled = !state.busy) { Text(t("Annuler", "Cancel")) }
        },
        confirmButton = {
            VButton(
                onClick = {
                    state.action {
                        state.api.deleteAccount()
                        state.signOut()
                        onDismiss()
                    }
                },
                enabled = !state.busy,
                destructive = true,
            ) { Text(t("Supprimer le compte", "Delete account")) }
        },
    )
}

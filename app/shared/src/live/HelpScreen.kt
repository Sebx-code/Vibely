package org.example.tinder.live

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.example.tinder.api.*
import org.example.tinder.ui.*

@Composable
fun HelpScreen(state: LiveState, dismiss: () -> Unit) {
    var profilesMode by remember { mutableStateOf(state.recommendationQuery != null) }
    var recommendations by remember { mutableStateOf<RecommendationResponse?>(null) }
    var question by remember { mutableStateOf(state.recommendationQuery.orEmpty()) }
    var response by remember { mutableStateOf<HelpResponse?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun search(cursor: String? = null) {
        busy = true
        error = null
        response = null
        scope.launch {
            try {
                if (profilesMode) {
                    recommendations = state.api.recommend(question.trim(), cursor)
                    response = recommendations?.explanation
                } else response = state.api.help(question.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "La recherche est indisponible. Vérifiez votre connexion puis réessayez."
            } finally {
                busy = false
            }
        }
    }

    AppDialog("Aide et recherche", dismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(false to "Guide", true to "Profils").forEach { (mode, label) ->
                FilterChip(
                    selected = profilesMode == mode,
                    onClick = { profilesMode = mode; response = null; recommendations = null; error = null },
                    label = { Text(label) }, enabled = !busy
                )
            }
        }
        Text(
            if (profilesMode) "Recherchez des profils par centres d’intérêt, parmi les personnes présentes dans Découverte."
            else "Posez une question sur le fonctionnement de l’application.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            question, { question = it.take(500); recommendations = null; response = null },
            Modifier.fillMaxWidth(),
            label = { Text(if (profilesMode) "Centres d’intérêt recherchés" else "Votre question") },
            enabled = !busy, minLines = 2, maxLines = 4
        )
        ActionButton(
            "Rechercher", Modifier.fillMaxWidth(),
            enabled = !busy && question.trim().length >= 3, loading = busy,
            onClick = { search() }
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        recommendations?.let { page ->
            if (page.profiles.isNotEmpty()) PrimaryButton("Voir ces profils", Modifier.fillMaxWidth(), enabled = !busy && !state.busy) {
                state.recommendationQuery = question.trim()
                state.profiles = page.profiles
                state.category = null
                state.nextCursor = page.nextCursor
                state.locationRequired = page.locationRequired
                state.destination = Destination.Discovery
                dismiss()
            }
            if (page.nextCursor != null) TextButton({ search(page.nextCursor) }, enabled = !busy) {
                Text("Continuer la recherche")
            }
        }
        response?.let { result ->
            HorizontalDivider()
            Text(
                if (result.generated) "Réponse générée · à vérifier avec les sources" else if (profilesMode) "Résultats de recherche" else "Dans le guide",
                style = MaterialTheme.typography.titleMedium
            )
            Text(result.answer)
            result.sources.forEach { source ->
                HorizontalDivider()
                Text(source.title, style = MaterialTheme.typography.titleMedium)
                Text(source.excerpt, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

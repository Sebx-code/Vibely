package com.sebxcode.vibely.live

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import com.sebxcode.vibely.api.*
import com.sebxcode.vibely.ui.*

@Composable
fun HelpScreen(state: LiveState, dismiss: () -> Unit) {
    var profilesMode by remember { mutableStateOf(state.recommendationQuery != null) }
    var recommendations by remember { mutableStateOf<RecommendationResponse?>(null) }
    var question by remember { mutableStateOf(state.recommendationQuery.orEmpty()) }
    var response by remember { mutableStateOf<HelpResponse?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val searchError = t(
        "La recherche est indisponible. Vérifie ta connexion puis réessaie.",
        "Search is unavailable. Check your connection and try again."
    )

    fun search(cursor: String? = null) {
        busy = true
        error = null
        response = null
        scope.launch {
            try {
                if (profilesMode) {
                    val requested = question.trim()
                    val interest = if (state.api.english) defaultInterestCatalog.entries.firstOrNull {
                        it.value.equals(requested, ignoreCase = true)
                    }?.key ?: requested else requested
                    recommendations = state.api.recommend(interest, cursor)
                    response = recommendations?.explanation
                } else response = state.api.help(question.trim())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = searchError
            } finally {
                busy = false
            }
        }
    }

    AppDialog(t("Aide et recherche", "Help and search"), dismiss) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(false to t("Guide", "Guide"), true to t("Profils", "Profiles")).forEach { (mode, label) ->
                val selected = profilesMode == mode
                VFilterChip(
                    selected = selected,
                    onClick = { profilesMode = mode; response = null; recommendations = null; error = null },
                    label = { Text(label) },
                    enabled = !busy
                )
            }
        }
        Text(
            if (profilesMode) {
                t(
                    "Trouve des personnes dans Explorer qui partagent tes centres d’intérêt.",
                    "Find people in Explore who share your interests."
                )
            } else {
                t("Pose une question sur Vibely.", "Ask a question about Vibely.")
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium
        )
        VField(
            question, { question = it.take(500); recommendations = null; response = null },
            Modifier.fillMaxWidth(),
            label = {
                Text(if (profilesMode) t("Centre d’intérêt", "Interest") else t("Ta question", "Your question"))
            },
            enabled = !busy, minLines = 2, maxLines = 4
        )
        VButton({ search() }, Modifier.fillMaxWidth(), enabled = !busy && question.trim().length >= 3) {
            if (busy) {
                CircularProgressIndicator(Modifier.size(20.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(t("Rechercher", "Search"))
        }
        error?.let {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Glyph("info", MaterialTheme.colorScheme.error, Modifier.size(20.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
        }
        recommendations?.let { page ->
            if (page.profiles.isNotEmpty()) {
                VOutlinedButton(
                    onClick = {
                        state.recommendationQuery = question.trim()
                        state.profiles = page.profiles
                        state.category = null
                        state.nextCursor = page.nextCursor
                        state.locationRequired = page.locationRequired
                        state.destination = Destination.Discovery
                        dismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && !state.busy
                ) { Text(t("Voir ces profils", "View profiles")) }
            }
            if (page.nextCursor != null) VTextButton({ search(page.nextCursor) }, enabled = !busy) {
                Text(t("Continuer la recherche", "Keep searching"))
            }
        }
        response?.let { result ->
            HorizontalDivider()
            Text(
                when {
                    result.generated -> t("Réponse générée · vérifie les sources", "Generated answer · check the sources")
                    profilesMode -> t("Résultats de recherche", "Search results")
                    else -> t("Dans le guide", "From the guide")
                },
                style = MaterialTheme.typography.titleMedium
            )
            Text(result.answer, style = MaterialTheme.typography.bodyLarge)
            result.sources.forEach { source ->
                HorizontalDivider()
                Text(source.title, style = MaterialTheme.typography.titleMedium)
                Text(source.excerpt, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

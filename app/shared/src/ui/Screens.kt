package com.sebxcode.vibely.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

@Composable
fun ExploreScreen(select: (String) -> Unit) {
    val categories = listOf(
        "Musique" to "Concerts et playlists",
        "Sport" to "Bouger et se retrouver",
        "Voyages" to "Des lieux à découvrir",
        "Art" to "Expositions et création",
        "Café" to "Prendre le temps de discuter",
        "Nature" to "Balades et grand air"
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth < 360.dp) 1 else if (maxWidth < 840.dp) 2 else 3
        Column(Modifier.fillMaxSize().padding(24.dp)) {
            Text(
                "Centres d’intérêt",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                "Découvrez des personnes qui partagent vos envies.",
                Modifier.padding(top = 8.dp, bottom = 24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyVerticalGrid(
                GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(categories.size) { index ->
                    val category = categories[index]
                    OutlinedCard(
                        onClick = { select(category.first) },
                        modifier = Modifier.heightIn(min = 132.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(category.first, style = MaterialTheme.typography.titleLarge)
                            Text(category.second, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}

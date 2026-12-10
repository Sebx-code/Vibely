package org.example.tinder.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import org.example.tinder.api.DiscoveryProfile

@Composable
fun ProfileCard(
    profile: DiscoveryProfile,
    photo: Int,
    setPhoto: (Int) -> Unit,
    details: () -> Unit,
    modifier: Modifier = Modifier,
    image: @Composable () -> Unit
) {
    val user = profile.user
    val photoCount = user.photos.size
    Column(modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))) {
        Box(Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceVariant)) {
            image()
            if (photoCount > 1) {
                Row(Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(photoCount) { index ->
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape)
                            .background(if (index == photo) Color.White else Color.Black.copy(alpha = .35f)))
                    }
                }
                Row(Modifier.fillMaxSize().padding(top = 20.dp)) {
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Photo précédente") { setPhoto((photo + photoCount - 1) % photoCount) })
                    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Photo suivante") { setPhoto((photo + 1) % photoCount) })
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${user.displayName}, ${user.age}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconAction("info", "Détails du profil", details)
            }
            profile.distanceKm?.let { km ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Glyph("pin", modifier = Modifier.size(16.dp))
                    Text("À $km km", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { user.interests.take(2).forEach { Tag(it) } }
        }
    }
}

@Composable
fun SwipeActionBar(enabled: Boolean, swipe: (SwipeAction) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        ActionCircle("close", "Passer", TinderColors.Pass, 60.dp, enabled) { swipe(SwipeAction.PASS) }
        ActionCircle("star", "Super Like", TinderColors.SuperLike, 48.dp, enabled) { swipe(SwipeAction.SUPER_LIKE) }
        ActionCircle("heart", "Liker", TinderColors.Like, 60.dp, enabled) { swipe(SwipeAction.LIKE) }
    }
}

@Composable
private fun ActionCircle(icon: String, label: String, color: Color, size: Dp, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick, Modifier.size(size).semantics { contentDescription = label }, enabled = enabled,
        shape = CircleShape, color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Box(contentAlignment = Alignment.Center) { Glyph(icon, color, Modifier.size(if (size > 48.dp) 30.dp else 24.dp)) }
    }
}

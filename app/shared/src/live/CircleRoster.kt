package com.sebxcode.vibely.live

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sebxcode.vibely.api.CircleDto
import com.sebxcode.vibely.api.CircleMember
import com.sebxcode.vibely.ui.*

internal enum class CircleAction(val fr: String, val en: String, val destructive: Boolean = false) {
    DECLINE("Refuser l’invitation", "Decline invitation", true),
    LEAVE("Quitter le cercle", "Leave circle", true),
    CANCEL("Annuler l’invitation", "Cancel invitation", true),
    REMOVE("Retirer du cercle", "Remove from circle", true),
    PROMOTE("Nommer admin", "Make admin"),
    DEMOTE("Retirer les droits admin", "Remove admin rights", true),
    TRANSFER("Transférer le cercle", "Transfer ownership", true)
}

internal fun circleActions(role: String, other: CircleMember, me: String): List<CircleAction> = buildList {
    if (other.uid == me || role !in setOf("ADMIN","OWNER") || other.role == "OWNER") return@buildList
    if (other.role == "INVITED") {
        add(CircleAction.CANCEL)
        return@buildList
    }
    if (role == "OWNER") {
        if (other.role == "ADMIN") add(CircleAction.DEMOTE)
        else if (other.displayName != null) add(CircleAction.PROMOTE)
        if (other.displayName != null) add(CircleAction.TRANSFER)
    }
    if (role == "OWNER" || other.role == "MEMBER") add(CircleAction.REMOVE)
}

@Composable
internal fun circleRoleName(role: String) = when (role) {
    "OWNER" -> t("Propriétaire", "Owner")
    "ADMIN" -> t("Admin", "Admin")
    "INVITED" -> t("Invitation en attente", "Pending invitation")
    else -> t("Membre", "Member")
}

@Composable
internal fun CircleRoster(
    circle: CircleDto, people: List<CircleMember>, me: String, busy: Boolean,
    back: () -> Unit, refresh: () -> Unit, choose: (CircleAction, CircleMember?) -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            VTextButton(back, enabled = !busy) { Text(t("← Retour au cercle", "← Back to circle")) }
            Text(circle.name, style = MaterialTheme.typography.headlineMedium)
            Text(t("Membres", "Members"), style = MaterialTheme.typography.titleLarge)
            VTextButton(refresh, enabled = !busy) { Text(t("Actualiser", "Refresh")) }
        }
        items(people, key = { it.uid }) { person ->
            val name = person.displayName ?: t("Profil indisponible", "Profile unavailable")
            Surface(shape = VibeShape.card, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        InitialAvatar(name, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(name + if (person.uid == me) t(" (toi)", " (you)") else "", style = MaterialTheme.typography.titleMedium)
                            Text(circleRoleName(person.role), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val options = circleActions(circle.role, person, me)
                    if (options.isNotEmpty()) {
                        var expanded by remember(options) { mutableStateOf(false) }
                        VTextButton({ expanded = !expanded }, enabled = !busy) {
                            Text(if (expanded) t("Fermer", "Close") else t("Gérer", "Manage"))
                        }
                        if (expanded) for (option in options) {
                            VTextButton({ choose(option,person) }, enabled = !busy, destructive = option.destructive) {
                                Text(t(option.fr,option.en))
                            }
                        }
                    }
                }
            }
        }
        item {
            if (circle.role == "OWNER") Text(t("Pour quitter le cercle, transfère-le d’abord à un autre membre.",
                "Transfer ownership to another member before leaving."), style = MaterialTheme.typography.bodyMedium)
            else VTextButton({ choose(CircleAction.LEAVE,null) }, enabled = !busy, destructive = true) {
                Text(t("Quitter le cercle", "Leave circle"))
            }
        }
    }
}

internal data class CircleDecision(val circle: CircleDto, val action: CircleAction, val person: CircleMember? = null)

@Composable
internal fun CircleConfirmation(decision: CircleDecision, dismiss: () -> Unit, confirm: () -> Unit) {
    val action = decision.action
    val name = decision.person?.displayName ?: t("ce membre", "this member")
    val circle = decision.circle.name
    val message = when (action) {
        CircleAction.DECLINE -> t("L’invitation à « $circle » disparaîtra.", "The invitation to “$circle” will disappear.")
        CircleAction.LEAVE -> t("Tu perdras l’accès à « $circle ». Tes publications y resteront.", "You’ll lose access to “$circle”. Your posts will remain.")
        CircleAction.CANCEL -> t("$name ne pourra plus accepter cette invitation.", "$name will no longer be able to accept this invitation.")
        CircleAction.REMOVE -> t("$name perdra l’accès à « $circle ». Ses publications resteront.", "$name will lose access to “$circle”. Their posts will remain.")
        CircleAction.PROMOTE -> t("$name pourra inviter et retirer des membres.", "$name will be able to invite and remove members.")
        CircleAction.DEMOTE -> t("$name redeviendra membre. Ses invitations en attente seront annulées.", "$name will become a member. Their pending invitations will be cancelled.")
        CircleAction.TRANSFER -> t("$name deviendra propriétaire de « $circle ». Tu resteras admin et ne pourras plus gérer les rôles.",
            "$name will own “$circle”. You’ll remain an admin and lose the ability to manage roles.")
    }
    AlertDialog(onDismissRequest = dismiss, title = { Text(t(action.fr,action.en)) }, text = { Text(message) },
        dismissButton = { VTextButton(dismiss) { Text(t("Annuler", "Cancel")) } },
        confirmButton = { VTextButton(confirm, destructive = action.destructive) { Text(t("Confirmer","Confirm")) } })
}

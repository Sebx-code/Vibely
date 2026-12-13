package org.example.tinder.live

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import org.example.tinder.resources.*
import org.example.tinder.ui.ActionButton
import org.example.tinder.ui.Brand
import org.jetbrains.compose.resources.painterResource

@Composable
internal fun LoginScreen(state: LiveState) {
    var signup by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var recovery by remember { mutableStateOf(false) }
    val confirming = state.waitingForConfirmation
    if (recovery || confirming) {
        var code by remember { mutableStateOf("") }
        var replacement by remember { mutableStateOf("") }
        fun cancelCode() { state.waitingForConfirmation=false; recovery=false; state.error=null; state.notice=null }
        AlertDialog(onDismissRequest = { if (!state.busy) cancelCode() },
            title = { Text(if (recovery) "Nouveau mot de passe" else "Confirmez votre adresse") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text("Saisissez le code à six chiffres envoyé à $email.")
                    OutlinedTextField(code, { code=it.filter(Char::isDigit).take(6) }, label={Text("Code reçu")},
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                    if (recovery) OutlinedTextField(replacement, { replacement=it }, label={Text("Nouveau mot de passe")},
                        visualTransformation=PasswordVisualTransformation(),singleLine=true)
                    state.error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
                }
            },
            dismissButton = { TextButton({ cancelCode() },enabled = !state.busy) { Text("Annuler") } },
            confirmButton = { TextButton(enabled=!state.busy && code.length==6 && (!recovery || replacement.length>=6),
                onClick={ state.action {
                    state.api.confirmCode(email,code,replacement.takeIf { recovery })
                    cancelCode()
                    signup=false
                    password=""
                    state.notice="Vous pouvez maintenant vous connecter."
                } }) { Text("Confirmer") } })
    }
    val focus = LocalFocusManager.current
    val canSubmit = !state.busy && email.contains('@') && password.length >= 6
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val submit = {
        focus.clearFocus()
        state.login(email, password, signup)
        password = ""
    }

    BoxWithConstraints(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()
    ) {
        val wide = maxWidth >= 840.dp
        val photoHeight = if (maxHeight < 720.dp) 112.dp else 156.dp
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                Column(
                    Modifier.weight(1f).fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceVariant).padding(40.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Brand()
                    AuthPhoto(signup, Modifier.fillMaxWidth().weight(1f))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Your campus. Your people. Your vibe.",
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                }
            }
            Column(
                Modifier.weight(1f).fillMaxHeight().imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (wide) 48.dp else 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (wide) Arrangement.Center else Arrangement.Top
            ) {
                Column(Modifier.widthIn(max = 400.dp).fillMaxWidth()) {
                    if (!wide) {
                        Brand()
                        if (!keyboardVisible) {
                            Spacer(Modifier.height(20.dp))
                            AuthPhoto(signup, Modifier.fillMaxWidth().height(photoHeight), compact = true)
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                    Text(
                        if (signup) "Créer un compte" else "Se connecter",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        if (signup) "Votre profil se construit à l’étape suivante."
                        else "Retrouvez votre campus, vos cercles et vos messages.",
                        Modifier.padding(top = 8.dp, bottom = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        email, { email = it }, Modifier.fillMaxWidth(),
                        label = { Text("Adresse e-mail") }, singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                        enabled = !state.busy
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        password, { password = it }, Modifier.fillMaxWidth(),
                        label = { Text("Mot de passe") }, singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        supportingText = if (signup) ({ Text("6 caractères minimum") }) else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton({ showPassword = !showPassword }) {
                                Text(if (showPassword) "Masquer" else "Voir")
                            }
                        },
                        enabled = !state.busy
                    )
                    if (!signup) {
                        TextButton(
                            {
                                state.action {
                                    state.api.resetPassword(email)
                                    recovery = state.api.isVibely
                                    state.notice = "Si un compte est associé à cette adresse, vous recevrez un e-mail de récupération."
                                }
                            },
                            Modifier.align(Alignment.End),
                            enabled = !state.busy && email.contains('@')
                        ) { Text("Mot de passe oublié ?") }
                    }
                    Spacer(Modifier.height(16.dp))
                    Feedback(state)
                    ActionButton(
                        if (signup) "Créer mon compte" else "Se connecter",
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        enabled = canSubmit, loading = state.busy, onClick = submit
                    )
                    TextButton(
                        {
                            signup = !signup
                            password = ""
                            showPassword = false
                            state.error = null
                            state.notice = null
                        },
                        Modifier.fillMaxWidth().padding(top = 12.dp),
                        enabled = !state.busy
                    ) {
                        Text(if (signup) "Déjà un compte ? Se connecter" else "Pas encore de compte ? S’inscrire")
                    }
                    if (signup) Text(
                        "Réservé aux personnes de 18 ans et plus.",
                        Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthPhoto(signup: Boolean, modifier: Modifier, compact: Boolean = false) {
    Surface(modifier = modifier, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center) {
            Text("VIBELY / CAMPUS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Text(if (signup) "Trouvez votre place." else "Votre communauté vous attend.", style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
        }
    }
}

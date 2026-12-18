package com.sebxcode.vibely.live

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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import com.sebxcode.vibely.resources.*
import com.sebxcode.vibely.ui.*
import org.jetbrains.compose.resources.painterResource

internal fun normalizedLoginEmail(value: String) = value.trim()
internal fun loginEmailComplete(value: String): Boolean {
    val email = normalizedLoginEmail(value)
    val at = email.indexOf('@')
    return at > 0 && at < email.lastIndex && at == email.lastIndexOf('@') && email.none { it.isWhitespace() }
}
internal fun loginCanSubmit(email: String, password: String, busy: Boolean) =
    !busy && loginEmailComplete(email) && password.length >= 6

@Composable
internal fun LoginScreen(state: LiveState, themeLabel: String, onToggleDark: () -> Unit) {
    val en = LocalEnglish.current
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
            title = { Text(if (recovery) t("Nouveau mot de passe", "New password") else t("Confirme ton adresse", "Confirm your email")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Text(t("Entre le code à six chiffres envoyé à $email.", "Enter the six-digit code sent to $email."))
                    VField(code, { code=it.filter(Char::isDigit).take(6) }, label={Text(t("Code reçu", "Email code"))},
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
                    if (recovery) VField(replacement, { replacement=it }, label={Text(t("Nouveau mot de passe", "New password"))},
                        visualTransformation=PasswordVisualTransformation(),singleLine=true)
                    state.error?.let { Notice(it, Tone.Error) }
                }
            },
            dismissButton = { VTextButton({ cancelCode() },enabled = !state.busy) { Text(t("Annuler", "Cancel")) } },
            confirmButton = { VTextButton(enabled=!state.busy && code.length==6 && (!recovery || replacement.length>=6),
                onClick={ state.action {
                    state.api.confirmCode(normalizedLoginEmail(email),code,replacement.takeIf { recovery })
                    cancelCode()
                    signup=false
                    password=""
                    state.notice=if (en) "You can sign in now." else "Tu peux maintenant te connecter."
                } }) { Text(t("Confirmer", "Confirm")) } })
    }
    val focus = LocalFocusManager.current
    val normalizedEmail = normalizedLoginEmail(email)
    val canSubmit = loginCanSubmit(email, password, state.busy)
    val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val submit = {
        showPassword = false
        focus.clearFocus()
        state.login(normalizedEmail, password, signup)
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
                            t("Les bons plans dans le fil, les délires entre potes.", "Good plans in the feed, good vibes with your people."),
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
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!wide) Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.CenterStart) { Brand() }
                        VTextButton(onClick = LocalSwitchLanguage.current) {
                            Text(t("English", "Français"), style = MaterialTheme.typography.labelMedium)
                        }
                        VTextButton(onClick = onToggleDark) {
                            Text(t("Thème · $themeLabel", "Theme · $themeLabel"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    if (!wide) {
                        if (!keyboardVisible) {
                            Spacer(Modifier.height(20.dp))
                            AuthPhoto(signup, Modifier.fillMaxWidth().heightIn(min = photoHeight), compact = true)
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                    Text(
                        if (signup) t("Créer un compte", "Create an account") else t("Se connecter", "Sign in"),
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        if (signup) t("Tu as entre 18 et 35 ans ? Crée ton profil et découvre le fil.", "Aged 18 to 35? Create your profile and explore the feed.")
                        else t("Retrouve tes potes et les dernières histoires du fil.", "Catch up with friends and the latest stories."),
                        Modifier.padding(top = 8.dp, bottom = 24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    VField(
                        email, { email = it }, Modifier.fillMaxWidth(),
                        label = { Text(t("Adresse e-mail", "Email address")) }, singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
                        enabled = !state.busy
                    )
                    if (email.isNotBlank() && !loginEmailComplete(email)) {
                        Text(t("Vérifie l’adresse e-mail, par exemple nom@exemple.com.", "Check the email address, for example name@example.com."),
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(12.dp))
                    VField(
                        password, { password = it }, Modifier.fillMaxWidth(),
                        label = { Text(t("Mot de passe", "Password")) }, singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        supportingText = if (signup) ({ Text(t("6 caractères minimum", "At least 6 characters")) }) else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() }),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            VTextButton({ showPassword = !showPassword }) {
                                Text(if (showPassword) t("Masquer", "Hide") else t("Voir", "Show"))
                            }
                        },
                        enabled = !state.busy
                    )
                    if (!signup) {
                        VTextButton(
                            {
                                state.action {
                                    if (!loginEmailComplete(normalizedEmail)) {
                                        state.error = if (en) "Enter your email first." else "Entre ton adresse e-mail pour recevoir un code."
                                        return@action
                                    }
                                    state.api.resetPassword(normalizedEmail)
                                    recovery = state.api.isVibely
                                    state.notice = if (en) "If this email belongs to an account, you’ll get a recovery email." else "Si un compte est associé à cette adresse, tu recevras un e-mail de récupération."
                                }
                            },
                            Modifier.align(Alignment.End),
                            enabled = !state.busy
                        ) { Text(t("Mot de passe oublié ?", "Forgot password?")) }
                    }
                    Spacer(Modifier.height(16.dp))
                    Feedback(state)
                    ActionButton(
                        if (signup) t("Créer mon compte", "Create my account") else t("Se connecter", "Sign in"),
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        enabled = canSubmit, loading = state.busy, onClick = submit
                    )
                    VTextButton(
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
                        Text(if (signup) t("Déjà un compte ? Se connecter", "Already have an account? Sign in") else t("Pas encore de compte ? S’inscrire", "New to Vibely? Sign up"))
                    }
                    if (signup) Text(
                        t("Tu pourras lire le fil tout de suite et vérifier ton âge pour participer.", "You can read the feed right away and verify your age to join in."),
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
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.Center) {
            Text(t("VIBELY / ENTRE POTES", "VIBELY / WITH FRIENDS"), style = MaterialTheme.eyebrow, color = MaterialTheme.vibe.link)
            Spacer(Modifier.height(8.dp))
            Text(if (signup) t("Entre dans la bande.", "Join the crew.") else t("Quoi de neuf depuis hier ?", "What’s new since yesterday?"), style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium)
        }
    }
}

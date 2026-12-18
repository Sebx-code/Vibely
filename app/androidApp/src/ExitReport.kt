package com.sebxcode.vibely

import android.app.ActivityManager
import android.app.AlertDialog
import android.app.ApplicationExitInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.activity.ComponentActivity
import java.util.Locale

/** Android keeps exit reasons. Never read a trace, message, token or identifier. */
internal fun ComponentActivity.offerExitReport() {
    if (Build.VERSION.SDK_INT < 30) return
    val prefs = getSharedPreferences("exit-report", android.content.Context.MODE_PRIVATE)
    val exit = runCatching {
        getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(packageName, 0, 1).firstOrNull()
    }.getOrNull() ?: return
    if (exit.timestamp <= prefs.getLong("seen", 0L)) return
    val category = when (exit.reason) {
        ApplicationExitInfo.REASON_CRASH -> "CRASH"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "NATIVE"
        ApplicationExitInfo.REASON_ANR -> "ANR"
        else -> return
    }
    val version = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: "?"
    val report = "Vibely $version · Android API ${Build.VERSION.SDK_INT} · $category"
    val fr = Locale.getDefault().language == "fr"
    fun seen() = prefs.edit().putLong("seen",exit.timestamp).apply()
    AlertDialog.Builder(this)
        .setTitle(if (fr) "Vibely s’est arrêtée" else "Vibely stopped unexpectedly")
        .setMessage((if (fr) "Tu peux copier ce diagnostic pour le transmettre à l’équipe. Aucun envoi automatique."
            else "You can copy this diagnostic for the team. Nothing is sent automatically.") + "\n\n" + report)
        .setPositiveButton(if (fr) "Copier" else "Copy") { _, _ ->
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Vibely",report))
            seen()
        }
        .setNegativeButton(if (fr) "Ignorer" else "Dismiss") { _, _ -> seen() }
        .setOnCancelListener { seen() }
        .show()
}

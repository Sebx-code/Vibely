package com.sebxcode.vibely

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.suspendCancellableCoroutine
import com.sebxcode.vibely.live.DeviceAlerts
import kotlin.coroutines.resume

internal class AndroidAlerts(private val activity: ComponentActivity) : DeviceAlerts() {
    private val preferences by lazy { activity.getSharedPreferences("alerts", Context.MODE_PRIVATE) }
    private val manager by lazy { NotificationManagerCompat.from(activity) }
    private var completion: ((Boolean) -> Unit)? = null
    private val permission = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        completion?.invoke(granted)
        completion = null
    }

    private fun allowed(): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return manager.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 26 ||
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)
    }

    override fun enabled(uid: String) = preferences.getBoolean(uid, false) && allowed()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Vibely", NotificationManager.IMPORTANCE_LOW)
            channel.setSound(null, null)
            channel.enableVibration(false)
            manager.createNotificationChannel(channel)
        }
    }

    override val pushPlatform = "android"

    override suspend fun pushToken(): String? {
        if (!allowed() || FirebaseApp.getApps(activity).none { it.name == FirebaseApp.DEFAULT_APP_NAME }) return null
        createChannel()
        return suspendCancellableCoroutine { continuation ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                continuation.resume(if (task.isSuccessful) task.result else null)
            }
        }
    }

    override fun enable(uid: String, result: (Boolean) -> Unit) {
        createChannel()
        val finish = { granted: Boolean ->
            val accepted = granted && allowed()
            preferences.edit().putBoolean(uid, accepted).apply()
            result(accepted)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            completion = finish
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else finish(true)
    }

    override fun disable(uid: String) {
        preferences.edit().remove(uid).apply()
        clear()
    }

    override fun display(title: String, body: String) {
        if (!allowed()) return
        val open = Intent(activity, MainActivity::class.java).apply {
            action = OPEN_INBOX
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val intent = PendingIntent.getActivity(activity, 0, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(activity, CHANNEL)
            .setSmallIcon(R.drawable.ic_vibely_notice)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setContentTitle(title).setContentText(body)
            .setContentIntent(intent).setSilent(true).setAutoCancel(true).build()
        try {
            manager.notify(ID, notification)
        } catch (_: SecurityException) {
            // Permission may have been withdrawn after the check.
        }
    }

    override fun clear() = manager.cancelAll()

    companion object {
        const val OPEN_INBOX = "com.sebxcode.vibely.OPEN_INBOX"
        const val CHANNEL = "vibely_activity"
        const val ID = 3201
    }
}

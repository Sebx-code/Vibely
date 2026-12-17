package com.sebxcode.vibely

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import com.sebxcode.vibely.live.DeviceAlerts
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUserDefaults
import platform.UIKit.*
import platform.UserNotifications.*
import platform.darwin.NSObject

private class ForegroundDelegate(val tapped: () -> Unit) : NSObject(), UNUserNotificationCenterDelegateProtocol {
    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit
    ) {
        NSOperationQueue.mainQueue.addOperationWithBlock { tapped() }
        withCompletionHandler()
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit
    ) {
        // The inbox presents its own local alert when the app is in use.
        withCompletionHandler(
            if (willPresentNotification.request.trigger is UNPushNotificationTrigger) 0uL
            else UNNotificationPresentationOptionBanner
        )
    }
}

internal class IosAlerts : DeviceAlerts() {
    private val foreground = ForegroundDelegate { openRequested = true }
    private val center = UNUserNotificationCenter.currentNotificationCenter()
    private val defaults = NSUserDefaults.standardUserDefaults
    private val identifier = "vibely.activity"
    private var apnsToken: String? = null

    fun attach() { center.delegate = foreground }
    private var registration: CompletableDeferred<String?>? = null
    fun updateApnsToken(token: String?) {
        apnsToken = token
        registration?.complete(token)
    }

    override val pushPlatform = "ios"

    override suspend fun pushToken(): String? {
        val allowed = suspendCancellableCoroutine { continuation ->
            center.getNotificationSettingsWithCompletionHandler { settings ->
                continuation.resume(settings?.alertSetting == UNNotificationSettingEnabled)
            }
        }
        if (!allowed) return null
        apnsToken?.let { return it }
        val result = CompletableDeferred<String?>()
        registration = result
        try {
            UIApplication.sharedApplication.registerForRemoteNotifications()
            return withTimeoutOrNull(15_000L) { result.await() }
        } finally {
            if (registration === result) registration = null
        }
    }

    override fun enabled(uid: String) = defaults.boolForKey("alerts.$uid")

    override fun enable(uid: String, result: (Boolean) -> Unit) {
        center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert) { granted, error ->
            NSOperationQueue.mainQueue.addOperationWithBlock {
                val accepted = granted && error == null
                defaults.setBool(accepted, forKey = "alerts.$uid")
                result(accepted)
            }
        }
    }

    override fun disable(uid: String) {
        defaults.removeObjectForKey("alerts.$uid")
        clear()
    }

    override fun display(title: String, body: String) {
        val content = UNMutableNotificationContent()
        content.setTitle(title)
        content.setBody(body)
        val request = UNNotificationRequest.requestWithIdentifier(identifier, content, null)
        center.addNotificationRequest(request, withCompletionHandler = null)
    }

    override fun clear() {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(identifier))
        center.removeAllDeliveredNotifications()
    }
}

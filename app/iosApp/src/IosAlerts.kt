package org.example.tinder

import org.example.tinder.live.DeviceAlerts
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSUserDefaults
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
        withCompletionHandler(UNNotificationPresentationOptionBanner)
    }
}

internal class IosAlerts : DeviceAlerts() {
    private val foreground = ForegroundDelegate { openRequested = true }
    private val center = UNUserNotificationCenter.currentNotificationCenter()
    private val defaults = NSUserDefaults.standardUserDefaults
    private val identifier = "vibely.activity"

    fun attach() { center.delegate = foreground }
    fun detach() { if (center.delegate === foreground) center.delegate = null }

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
        center.removeDeliveredNotificationsWithIdentifiers(listOf(identifier))
    }
}

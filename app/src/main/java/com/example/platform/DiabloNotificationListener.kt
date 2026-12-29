package com.example.platform

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.domain.CapturedNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional notification listener. Users must explicitly grant Notification Access
 * in Android system settings. Notifications stay strictly in volatile RAM and are
 * never written to disk or transmitted without explicit user action.
 */
class DiabloNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return

        val appName = runCatching {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(sbn.packageName.substringAfterLast('.'))

        val item = CapturedNotification(
            key = sbn.key,
            appName = appName,
            title = title,
            text = text,
            timestamp = sbn.postTime
        )
        val current = _recentNotifications.value.filterNot { it.key == item.key }
        _recentNotifications.value = (listOf(item) + current).take(20)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        _recentNotifications.value = _recentNotifications.value.filterNot { it.key == sbn.key }
    }

    companion object {
        private val _recentNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val recentNotifications: StateFlow<List<CapturedNotification>> = _recentNotifications.asStateFlow()

        fun isPermissionGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                .orEmpty()
            val expected = ComponentName(context, DiabloNotificationListener::class.java).flattenToString()
            return flat.contains(expected)
        }

        fun clearCache() {
            _recentNotifications.value = emptyList()
        }
    }
}

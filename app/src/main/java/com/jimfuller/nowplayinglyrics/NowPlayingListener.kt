package com.jimfuller.nowplayinglyrics

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Watches the notification shade for Pixel's "Now Playing" notification.
 * When it shows a song, we post our own "Lyrics" notification beside it.
 * When it goes away, ours goes away too.
 */
class NowPlayingListener : NotificationListenerService() {

    companion object {
        // Now Playing lives in "Android System Intelligence" on current Pixels;
        // the second name is the older package, kept just in case.
        val NOW_PLAYING_PACKAGES = setOf(
            "com.google.android.as",
            "com.google.intelligence.sense",
        )
    }

    override fun onListenerConnected() {
        // Catch a song that was already showing when the app started
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (_: Exception) { }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handle(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName in NOW_PLAYING_PACKAGES && songFrom(sbn) != null) {
            Notifier.clear(this)
        }
    }

    private fun handle(sbn: StatusBarNotification) {
        val titleText = sbn.notification.extras
            ?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        Diagnostics.note(this, sbn.packageName, titleText)

        if (sbn.packageName !in NOW_PLAYING_PACKAGES) return
        val song = songFrom(sbn) ?: return
        Notifier.show(this, song)
        History.add(this, song)
    }

    private fun songFrom(sbn: StatusBarNotification): Song? {
        val extras = sbn.notification.extras ?: return null
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return null
        return Song.parse(title)
    }
}

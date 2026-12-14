package com.jimfuller.nowplayinglyrics

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Notifier {
    private const val CHANNEL = "lyrics"
    private const val ID = 1

    private fun manager(ctx: Context) =
        ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun ensureChannel(ctx: Context) {
        // LOW = silent, no pop-up; sits in the shade near Now Playing
        val ch = NotificationChannel(CHANNEL, "Lyrics for Now Playing", NotificationManager.IMPORTANCE_LOW)
        ch.description = "Tap to see lyrics for the song Now Playing recognised"
        ch.setShowBadge(false)
        manager(ctx).createNotificationChannel(ch)
    }

    fun show(ctx: Context, song: Song) {
        ensureChannel(ctx)
        val intent = LyricsActivity.intent(ctx, song)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            ctx, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_lyrics)
            .setContentTitle("Lyrics: ${song.title}")
            .setContentText(song.artist)
            .setContentIntent(pi)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .build()
        try {
            manager(ctx).notify(ID, n)
        } catch (_: SecurityException) {
            // Notification permission not granted yet
        }
    }

    fun clear(ctx: Context) = manager(ctx).cancel(ID)
}

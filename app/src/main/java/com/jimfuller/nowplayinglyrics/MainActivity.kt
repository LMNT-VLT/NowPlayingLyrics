package com.jimfuller.nowplayinglyrics

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Setup screen + history of recognised songs (tap any to see lyrics). */
class MainActivity : Activity() {

    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(content)
        })
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun listenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(this, NowPlayingListener::class.java)
        return flat.split(":").any { ComponentName.unflattenFromString(it) == me }
    }

    private fun text(s: String, sizeSp: Float = 16f, bold: Boolean = false, alpha: Float = 1f) =
        TextView(this).apply {
            text = s
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            this.alpha = alpha
            setPadding(0, dp(6), 0, dp(6))
        }

    private fun render() {
        content.removeAllViews()
        content.addView(text("Now Playing Lyrics", 24f, bold = true))

        if (!listenerEnabled()) {
            content.addView(text(
                "One step to finish setup: allow this app to see notifications, " +
                    "so it can spot Now Playing songs.\n\nTap below, find \"Now Playing Lyrics\" and switch it on."
            ))
            content.addView(Button(this).apply {
                text = "Turn on notification access"
                isAllCaps = false
                setOnClickListener {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            })
        } else {
            content.addView(text(
                "✓ Running. When Now Playing recognises a song, a \"Lyrics\" notification " +
                    "appears in your shade next to it. Tap it for the lyrics.",
                alpha = 0.8f
            ))
        }

        val history = History.all(this)
        content.addView(text("Recent songs", 18f, bold = true).apply { setPadding(0, dp(20), 0, dp(4)) })
        if (history.isEmpty()) {
            content.addView(text("Nothing yet. Songs will appear here as Now Playing hears them.", alpha = 0.6f))
        }
        history.forEach { (song, at) ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(10))
                isClickable = true
                setOnClickListener { startActivity(LyricsActivity.intent(this@MainActivity, song)) }
            }
            row.addView(text(song.title, 17f, bold = true).apply { setPadding(0, 0, 0, 0) })
            val ago = DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            row.addView(text("${song.artist} · $ago", 14f, alpha = 0.65f).apply { setPadding(0, 0, 0, 0) })
            content.addView(row)
        }

        // Troubleshooting, tucked away at the bottom
        val diag = text(Diagnostics.summary(this), 12f, alpha = 0.6f)
        diag.visibility = android.view.View.GONE
        content.addView(Button(this).apply {
            text = "Troubleshooting"
            isAllCaps = false
            setOnClickListener {
                diag.visibility = if (diag.visibility == android.view.View.GONE)
                    android.view.View.VISIBLE else android.view.View.GONE
            }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(24) })
        content.addView(diag)
    }
}

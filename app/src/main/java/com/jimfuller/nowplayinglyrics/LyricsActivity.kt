package com.jimfuller.nowplayinglyrics

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.net.URLEncoder

/** Full-screen lyrics for one song. Opens straight from the notification. */
class LyricsActivity : Activity() {

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ARTIST = "artist"

        fun intent(ctx: Context, song: Song) = Intent(ctx, LyricsActivity::class.java)
            .putExtra(EXTRA_TITLE, song.title)
            .putExtra(EXTRA_ARTIST, song.artist)
    }

    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var lyricsView: TextView
    private lateinit var spinner: ProgressBar
    private var song: Song? = null
    private var loadId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        load(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        load(intent)
    }

    private fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), dp(12))
            fitsSystemWindows = true
        }

        titleView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
            setTypeface(typeface, Typeface.BOLD)
        }
        artistView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            alpha = 0.7f
            setPadding(0, dp(2), 0, dp(12))
        }

        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        fun btn(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
            buttons.addView(this, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
        btn("Google lyrics") { song?.let { open("https://www.google.com/search?q=" + enc("${it.title} ${it.artist} lyrics")) } }
        btn("Play / save") { song?.let { open("https://music.youtube.com/search?q=" + enc("${it.title} ${it.artist}")) } }

        spinner = ProgressBar(this).apply { visibility = View.GONE }

        lyricsView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextIsSelectable(true)
            setPadding(0, dp(16), 0, dp(48))
        }
        val scroll = ScrollView(this).apply { addView(lyricsView) }

        root.addView(titleView)
        root.addView(artistView)
        root.addView(buttons)
        root.addView(spinner, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(24) })
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    private fun load(i: Intent) {
        val title = i.getStringExtra(EXTRA_TITLE) ?: return finish()
        val artist = i.getStringExtra(EXTRA_ARTIST) ?: ""
        val s = Song(title, artist)
        song = s
        titleView.text = s.title
        artistView.text = s.artist
        lyricsView.text = ""
        spinner.visibility = View.VISIBLE

        val myId = ++loadId
        Thread {
            val result = LyricsClient.fetch(s)
            runOnUiThread {
                if (myId != loadId || isDestroyed) return@runOnUiThread
                spinner.visibility = View.GONE
                lyricsView.text = when (result) {
                    is LyricsResult.Found -> result.text
                    LyricsResult.Instrumental -> "♪ Instrumental — no lyrics."
                    LyricsResult.NotFound -> "Couldn't find lyrics for this one in the open database.\n\nTap \"Google lyrics\" above."
                    is LyricsResult.Error -> "Couldn't connect (${result.message}).\n\nCheck your connection, or tap \"Google lyrics\" above."
                }
            }
        }.start()
    }

    private fun open(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

package com.jimfuller.nowplayinglyrics

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.net.URLEncoder

/**
 * Full-screen lyrics for one song. Opens straight from the notification.
 *
 * When timed lyrics exist: tap the line being sung and the screen follows
 * along from there, highlighting each line as it's sung. Tap again to resync.
 */
class LyricsActivity : Activity() {

    companion object {
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_ARTIST = "artist"
        private const val DIM = 0.38f

        fun intent(ctx: Context, song: Song) = Intent(ctx, LyricsActivity::class.java)
            .putExtra(EXTRA_TITLE, song.title)
            .putExtra(EXTRA_ARTIST, song.artist)
    }

    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var hintView: TextView
    private lateinit var linesBox: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var spinner: ProgressBar
    private var song: Song? = null
    private var loadId = 0

    // Follow-along state
    private var timed: List<TimedLine> = emptyList()
    private val lineViews = mutableListOf<TextView>()
    private var anchor = 0L            // elapsedRealtime() at which the song was at 0:00
    private var following = false
    private var current = -1
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (!following) return
            val pos = SystemClock.elapsedRealtime() - anchor
            var idx = -1
            for (i in timed.indices) if (timed[i].timeMs <= pos) idx = i else break
            if (idx != current) highlight(idx, smooth = true)
            if (timed.isNotEmpty() && pos > timed.last().timeMs + 15_000) stopFollowing("Song finished. Tap a line to follow again.")
            else handler.postDelayed(this, 150)
        }
    }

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

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(tick)
    }

    override fun onResume() {
        super.onResume()
        // The clock kept running while we were away, so just pick up where the song is now
        if (following) handler.post(tick)
    }

    private fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(24), dp(20), 0)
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

        hintView = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            alpha = 0.75f
            setPadding(0, dp(10), 0, 0)
            visibility = View.GONE
            setOnClickListener { if (following) stopFollowing("Paused. Tap a line to follow again.") }
        }

        spinner = ProgressBar(this).apply { visibility = View.GONE }

        linesBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, dp(240)) // room so the last lines can scroll up to the middle
        }
        scroll = ScrollView(this).apply { addView(linesBox) }

        root.addView(titleView)
        root.addView(artistView)
        root.addView(buttons)
        root.addView(hintView)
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
        stopFollowing(null)
        timed = emptyList()
        lineViews.clear()
        linesBox.removeAllViews()
        hintView.visibility = View.GONE
        spinner.visibility = View.VISIBLE

        val myId = ++loadId
        Thread {
            val result = LyricsClient.fetch(s)
            runOnUiThread {
                if (myId != loadId || isDestroyed) return@runOnUiThread
                spinner.visibility = View.GONE
                when (result) {
                    is LyricsResult.Found ->
                        if (result.synced != null) showTimed(result.synced) else showMessage(result.text, selectable = true)
                    LyricsResult.Instrumental -> showMessage("♪ Instrumental — no lyrics.")
                    LyricsResult.NotFound -> showMessage("Couldn't find lyrics for this one in the open database.\n\nTap \"Google lyrics\" above.")
                    is LyricsResult.Error -> showMessage("Couldn't connect (${result.message}).\n\nCheck your connection, or tap \"Google lyrics\" above.")
                }
            }
        }.start()
    }

    private fun showMessage(text: String, selectable: Boolean = false) {
        linesBox.addView(TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
            setLineSpacing(dp(4).toFloat(), 1f)
            setTextIsSelectable(selectable)
        })
    }

    private fun showTimed(lines: List<TimedLine>) {
        timed = lines
        hintView.text = "👆 Tap the line being sung to follow along"
        hintView.visibility = View.VISIBLE
        lines.forEachIndexed { i, line ->
            val tv = TextView(this).apply {
                text = line.text.ifBlank { "♪" }
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f)
                setPadding(0, dp(7), 0, dp(7))
                alpha = 0.85f
                setOnClickListener { syncTo(i) }
            }
            lineViews.add(tv)
            linesBox.addView(tv)
        }
    }

    /** The user says line [i] is being sung right now. */
    private fun syncTo(i: Int) {
        anchor = SystemClock.elapsedRealtime() - timed[i].timeMs
        following = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hintView.text = "Following along · tap a line to resync · tap here to pause"
        highlight(i, smooth = true)
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun stopFollowing(message: String?) {
        following = false
        handler.removeCallbacks(tick)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (message != null) hintView.text = message
        lineViews.forEach { it.alpha = 0.85f; it.setTypeface(null, Typeface.NORMAL) }
        current = -1
    }

    private fun highlight(idx: Int, smooth: Boolean) {
        current = idx
        lineViews.forEachIndexed { i, tv ->
            val on = i == idx
            tv.alpha = if (on) 1f else DIM
            tv.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        }
        if (idx < 0) return
        val target = lineViews[idx]
        target.post {
            // Keep the sung line about a third of the way down the screen
            val y = (target.top - scroll.height / 3).coerceAtLeast(0)
            if (smooth) scroll.smoothScrollTo(0, y) else scroll.scrollTo(0, y)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    private fun open(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

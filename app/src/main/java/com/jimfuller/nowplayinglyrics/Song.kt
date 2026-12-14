package com.jimfuller.nowplayinglyrics

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Song(val title: String, val artist: String) {
    companion object {
        /** Now Playing titles look like "Song Name by Artist Name". */
        fun parse(text: String): Song? {
            val i = text.lastIndexOf(" by ")
            if (i <= 0) return null
            val title = text.substring(0, i).trim()
            val artist = text.substring(i + 4).trim()
            if (title.isEmpty() || artist.isEmpty()) return null
            return Song(title, artist)
        }
    }
}

/** The last 100 songs Now Playing recognised, newest first. */
object History {
    private const val PREFS = "history"
    private const val KEY = "songs"
    private const val MAX = 100

    fun all(ctx: Context): List<Pair<Song, Long>> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]") ?: "[]"
        val arr = JSONArray(raw)
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Song(o.getString("t"), o.getString("a")) to o.optLong("at")
        }
    }

    fun add(ctx: Context, song: Song) {
        val list = all(ctx).toMutableList()
        // Don't log the same song twice in a row
        if (list.firstOrNull()?.first == song) return
        list.add(0, song to System.currentTimeMillis())
        val arr = JSONArray()
        list.take(MAX).forEach { (s, at) ->
            arr.put(JSONObject().put("t", s.title).put("a", s.artist).put("at", at))
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }
}

/**
 * Records which apps' notifications the listener has seen, so if Now Playing
 * ever isn't picked up, the app screen shows what package name it really uses.
 */
object Diagnostics {
    private const val PREFS = "diag"

    fun note(ctx: Context, pkg: String, title: String?) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = p.getStringSet("pkgs", emptySet())!!.toMutableSet()
        if (seen.size < 60) seen.add(pkg)
        val editor = p.edit().putStringSet("pkgs", seen)
        if (title != null && title.contains(" by ")) editor.putString("lastBy", "$pkg  →  $title")
        editor.apply()
    }

    fun summary(ctx: Context): String {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val pkgs = p.getStringSet("pkgs", emptySet())!!.sorted()
        val last = p.getString("lastBy", null)
        return buildString {
            append("Listener has seen notifications from ${pkgs.size} apps.\n")
            if (last != null) append("Last \"… by …\" notification: $last\n")
            append("\n")
            pkgs.forEach { append("• ").append(it).append('\n') }
        }
    }
}

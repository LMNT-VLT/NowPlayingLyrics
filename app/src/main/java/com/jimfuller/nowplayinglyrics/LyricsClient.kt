package com.jimfuller.nowplayinglyrics

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

sealed class LyricsResult {
    data class Found(val text: String) : LyricsResult()
    object Instrumental : LyricsResult()
    object NotFound : LyricsResult()
    data class Error(val message: String) : LyricsResult()
}

/** Looks lyrics up on LRCLIB (lrclib.net), a free open lyrics database. */
object LyricsClient {
    private const val BASE = "https://lrclib.net/api"

    /** Call from a background thread. */
    fun fetch(song: Song): LyricsResult {
        return try {
            lookup(song.title, song.artist)
                ?: cleaned(song)?.let { lookup(it.title, it.artist) }
                ?: LyricsResult.NotFound
        } catch (e: Exception) {
            LyricsResult.Error(e.message ?: "Network error")
        }
    }

    private fun lookup(title: String, artist: String): LyricsResult? {
        val q = "track_name=${enc(title)}&artist_name=${enc(artist)}"

        // 1. Exact match
        get("$BASE/get?$q")?.let { body -> fromObject(JSONObject(body))?.let { return it } }

        // 2. Fuzzy search by title + artist
        get("$BASE/search?$q")?.let { body -> fromArray(JSONArray(body))?.let { return it } }

        // 3. Free-text search
        get("$BASE/search?q=${enc("$title $artist")}")?.let { body ->
            fromArray(JSONArray(body))?.let { return it }
        }
        return null
    }

    /** Strips "(Remastered 2011)", "[Live]", "- Radio Edit", "feat. X" etc. */
    private fun cleaned(song: Song): Song? {
        fun clean(s: String) = s
            .replace(Regex("""\s*[(\[].*?[)\]]"""), "")
            .replace(Regex("""\s+-\s+.*$"""), "")
            .replace(Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE), "")
            .trim()
        val c = Song(clean(song.title), clean(song.artist.split(",", "&", " x ").first()))
        return if (c != song && c.title.isNotEmpty() && c.artist.isNotEmpty()) c else null
    }

    private fun fromObject(o: JSONObject): LyricsResult? {
        if (o.optBoolean("instrumental")) return LyricsResult.Instrumental
        if (o.isNull("plainLyrics")) return null
        val text = o.optString("plainLyrics").trim()
        return if (text.isNotEmpty()) LyricsResult.Found(text) else null
    }

    private fun fromArray(arr: JSONArray): LyricsResult? {
        var instrumental = false
        for (i in 0 until arr.length()) {
            when (val r = fromObject(arr.getJSONObject(i))) {
                is LyricsResult.Found -> return r
                LyricsResult.Instrumental -> instrumental = true
                else -> {}
            }
        }
        return if (instrumental) LyricsResult.Instrumental else null
    }

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "NowPlayingLyrics/1.0 (personal Android app)")
        return try {
            if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
        } finally {
            c.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

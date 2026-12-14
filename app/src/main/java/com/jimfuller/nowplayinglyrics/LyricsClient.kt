package com.jimfuller.nowplayinglyrics

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** One timed lyric line: [timeMs] is when it starts in the song. */
data class TimedLine(val timeMs: Long, val text: String)

sealed class LyricsResult {
    /** [synced] is null when only untimed lyrics exist for this song. */
    data class Found(val text: String, val synced: List<TimedLine>?) : LyricsResult()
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
        val synced = if (o.isNull("syncedLyrics")) null else parseSynced(o.optString("syncedLyrics"))
        val plain = if (o.isNull("plainLyrics")) "" else o.optString("plainLyrics").trim()
        val text = plain.ifEmpty { synced?.joinToString("\n") { it.text } ?: "" }
        return if (text.isNotEmpty()) LyricsResult.Found(text, synced) else null
    }

    /** Prefers a result that has timestamps, but takes untimed lyrics if that's all there is. */
    private fun fromArray(arr: JSONArray): LyricsResult? {
        var instrumental = false
        var untimed: LyricsResult.Found? = null
        for (i in 0 until arr.length()) {
            when (val r = fromObject(arr.getJSONObject(i))) {
                is LyricsResult.Found -> if (r.synced != null) return r else if (untimed == null) untimed = r
                LyricsResult.Instrumental -> instrumental = true
                else -> {}
            }
        }
        return untimed ?: if (instrumental) LyricsResult.Instrumental else null
    }

    private val tag = Regex("""\[(\d+):(\d+(?:\.\d+)?)]""")

    /** Parses LRC text: "[01:23.45] line" (a line may carry several timestamps). */
    private fun parseSynced(lrc: String): List<TimedLine>? {
        val out = mutableListOf<TimedLine>()
        for (raw in lrc.lines()) {
            var rest = raw.trim()
            val times = mutableListOf<Long>()
            while (true) {
                val m = tag.find(rest) ?: break
                if (m.range.first != 0) break
                val ms = m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong()
                times.add(ms)
                rest = rest.substring(m.range.last + 1).trimStart()
            }
            times.forEach { out.add(TimedLine(it, rest)) }
        }
        out.sortBy { it.timeMs }
        return out.takeIf { it.count { l -> l.text.isNotBlank() } >= 3 }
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

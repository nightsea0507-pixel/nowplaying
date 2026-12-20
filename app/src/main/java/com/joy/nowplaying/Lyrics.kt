package com.joy.nowplaying

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LyricLine(val timeMs: Long, val text: String)

sealed interface LyricsResult {
    data object Loading : LyricsResult
    data class Synced(val lines: List<LyricLine>) : LyricsResult
    data class Plain(val text: String) : LyricsResult
    data object Instrumental : LyricsResult
    data object NotFound : LyricsResult
    data object Offline : LyricsResult
}

/** LRCLIB(lrclib.net) 공개 가사 데이터베이스에서 싱크 가사를 가져온다. */
object LyricsRepo {
    private const val BASE = "https://lrclib.net/api"
    private val cache = HashMap<String, LyricsResult>()

    suspend fun fetch(track: TrackInfo): LyricsResult = withContext(Dispatchers.IO) {
        val key = "${track.artist}|${track.title}"
        cache[key]?.let { return@withContext it }
        // 로컬 파일은 가수 칸이 비고 제목에 "가수 - 제목"이 들어 있는 경우가 많다
        var title = track.title
        var artist = track.artist
        if (artist.isBlank() && title.contains(" - ")) {
            artist = title.substringBefore(" - ").trim()
            title = title.substringAfter(" - ").trim()
        }
        val result = try {
            exact(track) ?: search(track.title, track.artist) ?: search(clean(title), artist)
                ?: query("${clean(title)} $artist".trim())
                ?: LyricsResult.NotFound
        } catch (e: Exception) {
            return@withContext LyricsResult.Offline
        }
        cache[key] = result
        result
    }

    private fun exact(t: TrackInfo): LyricsResult? {
        val sb = StringBuilder("$BASE/get?artist_name=${enc(t.artist)}&track_name=${enc(t.title)}")
        if (t.album.isNotBlank()) sb.append("&album_name=${enc(t.album)}")
        if (t.durationMs > 0) sb.append("&duration=${t.durationMs / 1000}")
        val body = httpGet(sb.toString()) ?: return null
        return toResult(JSONObject(body))
    }

    private fun search(title: String, artist: String): LyricsResult? {
        if (title.isBlank()) return null
        val body = httpGet("$BASE/search?track_name=${enc(title)}&artist_name=${enc(artist)}") ?: return null
        val arr = JSONArray(body)
        var plain: LyricsResult? = null
        for (i in 0 until arr.length()) {
            val r = toResult(arr.getJSONObject(i)) ?: continue
            if (r is LyricsResult.Synced) return r
            if (plain == null) plain = r
        }
        return plain
    }

    private fun query(q: String): LyricsResult? {
        if (q.isBlank()) return null
        val body = httpGet("$BASE/search?q=${enc(q)}") ?: return null
        val arr = JSONArray(body)
        for (i in 0 until arr.length()) {
            val r = toResult(arr.getJSONObject(i))
            if (r is LyricsResult.Synced) return r
        }
        return null
    }

    private fun toResult(o: JSONObject): LyricsResult? {
        if (o.optBoolean("instrumental", false)) return LyricsResult.Instrumental
        val synced = str(o, "syncedLyrics")
        if (!synced.isNullOrBlank()) {
            val lines = parseLrc(synced)
            if (lines.isNotEmpty()) return LyricsResult.Synced(lines)
        }
        val plain = str(o, "plainLyrics")
        if (!plain.isNullOrBlank()) return LyricsResult.Plain(plain)
        return null
    }

    private val tag = Regex("""\[(\d+):(\d+(?:\.\d+)?)]""")

    fun parseLrc(lrc: String): List<LyricLine> {
        val out = ArrayList<LyricLine>()
        for (raw in lrc.lines()) {
            val matches = tag.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val text = raw.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toDouble()
                out.add(LyricLine(min * 60_000 + (sec * 1000).toLong(), text))
            }
        }
        out.sortBy { it.timeMs }
        return out
    }

    /** "Song - Remastered 2011", "Song (feat. X)" 같은 꼬리표 제거 */
    private fun clean(title: String): String = title
        .substringBefore("|")
        .replace(Regex("""\[[^\]]*]"""), " ")
        .replace(Regex("""\([^)]*\)"""), " ")
        .replace(Regex("(?i)\\b(official|lyrics?|m/?v|audio|video|remaster(ed)?)\\b"), " ")
        .substringBefore(" - ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun str(o: JSONObject, k: String): String? = if (o.isNull(k)) null else o.optString(k)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun httpGet(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "NowPlaying-personal/1.0 (Android)")
        return try {
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}

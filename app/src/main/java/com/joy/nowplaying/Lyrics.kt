package com.joy.nowplaying

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

data class LyricLine(val timeMs: Long, val text: String)

sealed interface LyricsResult {
    data object Loading : LyricsResult
    data class Synced(val lines: List<LyricLine>) : LyricsResult
    data class Plain(val text: String) : LyricsResult
    data object Instrumental : LyricsResult
    data object NotFound : LyricsResult
    data object Offline : LyricsResult
}

/**
 * 가사 찾기 순서
 * 1. 사용자가 지정한 가사 폴더(.lrc / .txt)
 * 2. LRCLIB 정확 일치
 * 3. LRCLIB 검색 — 원래 이름, 꼬리표 뗀 이름, 괄호 속 영문 이름, 첫 번째 가수만,
 *    Spotify가 주는 영어·한국어 표기 이름까지. 곡 길이가 4초 안으로 맞는 결과만 고른다.
 * 싱크 가사가 없으면 일반 가사라도 보여 준다.
 */
object LyricsRepo {
    private const val BASE = "https://lrclib.net/api"
    private const val TOLERANCE_SEC = 4.0
    private const val MAX_CANDIDATES = 8
    private val cache = HashMap<String, LyricsResult>()

    private val _version = MutableStateFlow(0)
    /** 가사 폴더를 바꿨을 때처럼 다시 찾아야 하면 올라가는 값 */
    val version: StateFlow<Int> = _version

    fun invalidate() {
        synchronized(cache) { cache.clear() }
        _version.value++
    }

    suspend fun fetch(track: TrackInfo): LyricsResult = withContext(Dispatchers.IO) {
        val key = "${track.artist}|${track.title}"
        synchronized(cache) { cache[key] }?.let { return@withContext it }

        UserLyrics.load(track)?.let {
            synchronized(cache) { cache[key] = it }
            return@withContext it
        }

        LocalLyrics.find(track)?.let {
            synchronized(cache) { cache[key] = it }
            return@withContext it
        }

        val result = try {
            search(track)
        } catch (e: Exception) {
            return@withContext LyricsResult.Offline
        }
        synchronized(cache) { cache[key] = result }
        result
    }

    private suspend fun search(track: TrackInfo): LyricsResult {
        val durSec = track.durationMs / 1000.0


        val candidates = LinkedHashSet<Pair<String, String>>()
        val aliases = HashSet<String>()
        fun addVariants(title: String, artist: String) {
            aliases.addAll(artistAliases(artist))
            val titles = LinkedHashSet<String>()
            titles.add(title.trim())
            titles.add(cleanTitle(title))
            altTitle(title)?.let { titles.add(it) }
            val artists = LinkedHashSet<String>()
            val first = firstArtist(artist)
            artists.add(first.substringBefore("(").trim())
            Regex("""\(([^)]+)\)""").find(first)?.groupValues?.get(1)?.trim()?.let { artists.add(it) }
            for (t in titles) for (a in artists) if (t.isNotBlank()) candidates.add(t to a)
        }

        var title = track.title
        var artist = track.artist
        if (artist.isBlank() && title.contains(" - ")) {
            // 로컬 파일: "가수 - 제목"
            artist = title.substringBefore(" - ").trim()
            title = title.substringAfter(" - ").trim()
        }
        addVariants(title, artist)

        if (SpotifyAuth.connected.value) {
            try {
                SpotifyApi.localizedNames()
                    .filter { durSec <= 0 || it.durationMs <= 0 || abs(it.durationMs / 1000.0 - durSec) <= 3 }
                    .forEach { addVariants(it.name, it.artists) }
            } catch (_: Exception) {
            }
        }

        exact(title, artist, track.album, durSec)
            ?.let { if (it is LyricsResult.Synced || it is LyricsResult.Instrumental) return it }

        currentAliases = aliases
        var plain: LyricsResult? = null
        val list = candidates.toList().take(MAX_CANDIDATES)
        for ((t, a) in list) {
            val r = searchFields(t, a, durSec) ?: searchQuery("$t $a".trim(), durSec, strict = false)
            when (r) {
                is LyricsResult.Synced, is LyricsResult.Instrumental -> return r
                is LyricsResult.Plain -> if (plain == null) plain = r
                else -> {}
            }
        }
        // 가수 없이 제목만 — 곡 길이가 맞을 때만 채택
        for (t in list.map { it.first }.distinct().take(3)) {
            when (val r = searchQuery(t, durSec, strict = true)) {
                is LyricsResult.Synced -> return r
                is LyricsResult.Plain -> if (plain == null) plain = r
                else -> {}
            }
        }
        return plain ?: LyricsResult.NotFound
    }

    private fun exact(title: String, artist: String, album: String, durSec: Double): LyricsResult? {
        if (title.isBlank()) return null
        val sb = StringBuilder("$BASE/get?artist_name=${enc(artist)}&track_name=${enc(title)}")
        if (album.isNotBlank()) sb.append("&album_name=${enc(album)}")
        if (durSec > 0) sb.append("&duration=${durSec.toLong()}")
        val body = httpGet(sb.toString()) ?: return null
        return toResult(JSONObject(body))
    }

    private fun searchFields(title: String, artist: String, durSec: Double): LyricsResult? {
        val url = buildString {
            append("$BASE/search?track_name=${enc(title)}")
            if (artist.isNotBlank()) append("&artist_name=${enc(artist)}")
        }
        val body = httpGet(url) ?: return null
        return pickBest(JSONArray(body), durSec, strict = false)
    }

    private fun searchQuery(q: String, durSec: Double, strict: Boolean): LyricsResult? {
        if (q.isBlank()) return null
        val body = httpGet("$BASE/search?q=${enc(q)}") ?: return null
        return pickBest(JSONArray(body), durSec, strict)
    }

    /**
     * 곡 길이가 가장 가까운 결과를 고른다. 싱크 가사가 있는 쪽이 우선.
     * 길이가 4초 넘게 다르면 다른 버전(리믹스, 라이브, 동명이곡)으로 보고 버린다.
     * strict면 길이 정보가 없는 결과도 버린다.
     */
    /** 지금 찾는 곡의 가수 이름들 (한글·영문·괄호 속 표기, 공백·기호 제거) */
    @Volatile private var currentAliases: Set<String> = emptySet()

    private fun artistAliases(artist: String): Set<String> {
        val out = HashSet<String>()
        for (part in artist.split(",", "&", " x ", " X ", "、", ";", " feat", " Feat", " with ")) {
            val p = part.trim()
            out.add(LocalLyrics.normalize(p.substringBefore("(")))
            Regex("""\(([^)]+)\)""").findAll(p).forEach { out.add(LocalLyrics.normalize(it.groupValues[1])) }
        }
        return out.filter { it.length >= 2 }.toSet()
    }

    /** 검색 결과의 가수가 지금 곡의 가수와 같은지. 가수를 모르면 통과. */
    private fun artistMatches(o: JSONObject): Boolean {
        val known = currentAliases
        if (known.isEmpty()) return true
        val got = LocalLyrics.normalize(o.optString("artistName"))
        if (got.isEmpty()) return false
        return known.any { got.contains(it) || (got.length >= 2 && it.contains(got)) }
    }

    private fun pickBest(arr: JSONArray, durSec: Double, strict: Boolean): LyricsResult? {
        var bestSynced: Pair<Double, JSONObject>? = null
        var bestPlain: Pair<Double, JSONObject>? = null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val d = o.optDouble("duration", 0.0)
            val known = durSec > 0 && d > 0
            if (strict && !known) continue
            val diff = if (known) abs(d - durSec) else TOLERANCE_SEC
            if (diff > TOLERANCE_SEC) continue
            if (!artistMatches(o)) continue
            if (o.optBoolean("instrumental", false)) return LyricsResult.Instrumental
            val hasSynced = !str(o, "syncedLyrics").isNullOrBlank()
            val hasPlain = !str(o, "plainLyrics").isNullOrBlank()
            if (hasSynced) {
                if (bestSynced == null || diff < bestSynced.first) bestSynced = diff to o
            } else if (hasPlain) {
                if (bestPlain == null || diff < bestPlain.first) bestPlain = diff to o
            }
        }
        return (bestSynced ?: bestPlain)?.second?.let { toResult(it) }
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

    /** "(feat. X)", "[MV]", "- Remastered 2011", "Prod. X" 같은 꼬리표 제거 */
    fun cleanTitle(title: String): String = title
        .substringBefore("|")
        .replace(Regex("""\[[^\]]*]"""), " ")
        .replace(Regex("""\([^)]*\)"""), " ")
        .replace(Regex("(?i)\\s(feat|ft|prod|with)\\.?\\s.*$"), " ")
        .replace(Regex("(?i)\\b(official|lyrics?|m/?v|audio|video|remaster(ed)?)\\b"), " ")
        .substringBefore(" - ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** "위하여 (We Higher)"처럼 괄호 안에 다른 언어 제목이 있으면 그것도 후보로 */
    private fun altTitle(title: String): String? {
        val inner = Regex("""\(([^)]+)\)""").findAll(title).map { it.groupValues[1].trim() }
            .firstOrNull { !Regex("(?i)^(feat|ft|prod|with|remaster|live|inst|mr|sped|slowed)").containsMatchIn(it) }
        return inner?.takeIf { it.length >= 2 }
    }

    private fun firstArtist(artist: String): String =
        artist.split(",", "&", " x ", " X ", "、", ";").firstOrNull()?.trim() ?: artist

    private fun str(o: JSONObject, k: String): String? = if (o.isNull(k)) null else o.optString(k)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun httpGet(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", "NowPlaying-personal/1.6 (Android)")
        return try {
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }
}

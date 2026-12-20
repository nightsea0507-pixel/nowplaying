package com.joy.nowplaying

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class SpTrack(
    val uri: String,
    val name: String,
    val artists: String,
    val imageUrl: String?,
    val durationMs: Long,
)

data class SpPlaylist(
    val id: String,
    val uri: String,
    val name: String,
    val owner: String,
    val imageUrl: String?,
    val total: Int,
)

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class Error(val message: String) : ApiResult<Nothing>
}

/** Spotify Web API 호출 (대기열, 내 플레이리스트, 재생) */
object SpotifyApi {
    private const val BASE = "https://api.spotify.com/v1"

    suspend fun queue(): ApiResult<List<SpTrack>> = call("GET", "/me/player/queue") { body ->
        val o = JSONObject(body)
        val arr = o.optJSONArray("queue") ?: JSONArray()
        (0 until arr.length()).mapNotNull { parseTrack(arr.optJSONObject(it)) }
    }

    suspend fun playlists(): ApiResult<List<SpPlaylist>> {
        val out = ArrayList<SpPlaylist>()
        var offset = 0
        while (offset < 300) {
            val page = call("GET", "/me/playlists?limit=50&offset=$offset") { body ->
                val o = JSONObject(body)
                val arr = o.optJSONArray("items") ?: JSONArray()
                val list = (0 until arr.length()).mapNotNull { parsePlaylist(arr.optJSONObject(it)) }
                list to (o.isNull("next").not() && o.optString("next").isNotBlank())
            }
            when (page) {
                is ApiResult.Error -> return if (out.isEmpty()) page else ApiResult.Ok(out)
                is ApiResult.Ok -> {
                    out.addAll(page.value.first)
                    if (!page.value.second) break
                }
            }
            offset += 50
        }
        return ApiResult.Ok(out)
    }

    suspend fun playlistItems(id: String): ApiResult<List<SpTrack>> {
        val out = ArrayList<SpTrack>()
        var offset = 0
        while (offset < 1000) {
            val page = call("GET", "/playlists/$id/items?limit=100&offset=$offset") { body ->
                val o = JSONObject(body)
                val arr = o.optJSONArray("items") ?: JSONArray()
                val list = (0 until arr.length()).mapNotNull { i ->
                    val entry = arr.optJSONObject(i) ?: return@mapNotNull null
                    // 2026년 개편 후 필드명이 item, 이전에는 track
                    val t = entry.optJSONObject("item") ?: entry.optJSONObject("track")
                    parseTrack(t)
                }
                list to (o.isNull("next").not() && o.optString("next").isNotBlank())
            }
            when (page) {
                is ApiResult.Error -> return if (out.isEmpty()) page else ApiResult.Ok(out)
                is ApiResult.Ok -> {
                    out.addAll(page.value.first)
                    if (!page.value.second) break
                }
            }
            offset += 100
        }
        return ApiResult.Ok(out)
    }

    /**
     * 지금 재생 중인 곡의 영어·한국어 표기 제목과 가수.
     * Spotify는 언어 설정에 따라 같은 곡을 다른 이름으로 주기 때문에 둘 다 받아 둔다.
     */
    suspend fun localizedNames(): List<SpTrack> {
        val out = ArrayList<SpTrack>()
        for (lang in listOf("en", "ko")) {
            val r = call("GET", "/me/player/currently-playing", headers = mapOf("Accept-Language" to lang)) { body ->
                if (body.isBlank()) null else parseTrack(JSONObject(body).optJSONObject("item"))
            }
            if (r is ApiResult.Ok) r.value?.let { out.add(it) }
        }
        return out
    }

    /** 플레이리스트의 position번째 곡부터 재생 */
    suspend fun playContext(contextUri: String, position: Int): ApiResult<Unit> {
        val body = JSONObject()
            .put("context_uri", contextUri)
            .put("offset", JSONObject().put("position", position))
            .toString()
        return call("PUT", "/me/player/play", body) { }
    }

    /** 대기열의 n번째 곡까지 건너뛰기 */
    suspend fun skip(times: Int): ApiResult<Unit> {
        repeat(times) { i ->
            val r = call("POST", "/me/player/next", "") { }
            if (r is ApiResult.Error) return r
            if (i < times - 1) delay(250)
        }
        return ApiResult.Ok(Unit)
    }

    private suspend fun <T> call(
        method: String,
        path: String,
        body: String? = null,
        headers: Map<String, String> = emptyMap(),
        parse: (String) -> T,
    ): ApiResult<T> = withContext(Dispatchers.IO) {
        var token = SpotifyAuth.accessToken() ?: return@withContext ApiResult.Error("Spotify 계정을 연결해 주세요.")
        repeat(2) { attempt ->
            try {
                val c = URL(BASE + path).openConnection() as HttpURLConnection
                c.requestMethod = method
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.setRequestProperty("Authorization", "Bearer $token")
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write(body.toByteArray()) }
                }
                val code = c.responseCode
                val text = (if (code in 200..299) c.inputStream else c.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                c.disconnect()
                when {
                    code in 200..299 -> return@withContext ApiResult.Ok(parse(text))
                    code == 401 && attempt == 0 -> {
                        token = SpotifyAuth.accessToken(forceRefresh = true)
                            ?: return@withContext ApiResult.Error("Spotify 연결이 만료됐어요. 다시 연결해 주세요.")
                    }
                    else -> return@withContext ApiResult.Error(explain(code, text, method))
                }
            } catch (e: Exception) {
                return@withContext ApiResult.Error("인터넷 연결을 확인해 주세요.")
            }
        }
        ApiResult.Error("요청에 실패했어요.")
    }

    private fun explain(code: Int, text: String, method: String): String {
        val reason = runCatching { JSONObject(text).optJSONObject("error")?.optString("reason") }.getOrNull()
        return when {
            code == 404 && method != "GET" -> "재생 중인 기기가 없어요. Spotify 앱에서 아무 곡이나 먼저 틀어 주세요."
            reason == "NO_ACTIVE_DEVICE" -> "재생 중인 기기가 없어요. Spotify 앱에서 아무 곡이나 먼저 틀어 주세요."
            code == 403 && reason == "PREMIUM_REQUIRED" -> "재생 조작은 Spotify 프리미엄이 필요해요."
            code == 403 -> "이 항목은 Spotify가 보여주지 않아요. (본인 플레이리스트만 곡 목록이 보일 수 있어요)"
            code == 429 -> "요청이 너무 많아요. 잠시 후 다시 시도해 주세요."
            else -> "불러오지 못했어요 ($code)"
        }
    }

    private fun parseTrack(o: JSONObject?): SpTrack? {
        if (o == null) return null
        val name = o.optString("name").takeIf { it.isNotBlank() } ?: return null
        val artists = o.optJSONArray("artists")?.let { arr ->
            (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.optString("name") }.joinToString(", ")
        } ?: o.optJSONObject("show")?.optString("name") ?: ""
        val images = o.optJSONObject("album")?.optJSONArray("images") ?: o.optJSONArray("images")
        return SpTrack(
            uri = o.optString("uri"),
            name = name,
            artists = artists,
            imageUrl = pickImage(images),
            durationMs = o.optLong("duration_ms"),
        )
    }

    private fun parsePlaylist(o: JSONObject?): SpPlaylist? {
        if (o == null) return null
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        val total = (o.optJSONObject("items") ?: o.optJSONObject("tracks"))?.optInt("total") ?: 0
        return SpPlaylist(
            id = id,
            uri = o.optString("uri"),
            name = o.optString("name"),
            owner = o.optJSONObject("owner")?.optString("display_name") ?: "",
            imageUrl = pickImage(o.optJSONArray("images")),
            total = total,
        )
    }

    /** 300px 안팎의 이미지를 고른다 (너무 크면 느리고, 너무 작으면 흐림) */
    private fun pickImage(arr: JSONArray?): String? {
        if (arr == null || arr.length() == 0) return null
        var best: String? = null
        var bestScore = Int.MAX_VALUE
        for (i in 0 until arr.length()) {
            val img = arr.optJSONObject(i) ?: continue
            val url = img.optString("url").takeIf { it.isNotBlank() } ?: continue
            val w = img.optInt("width", 300).takeIf { it > 0 } ?: 300
            val score = kotlin.math.abs(w - 300)
            if (score < bestScore) {
                best = url
                bestScore = score
            }
        }
        return best
    }
}

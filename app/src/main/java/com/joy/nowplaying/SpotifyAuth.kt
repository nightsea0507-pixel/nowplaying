package com.joy.nowplaying

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Spotify 계정 연결 (Authorization Code + PKCE).
 * 비밀번호는 이 앱이 아니라 브라우저의 Spotify 로그인 화면에서만 입력된다.
 * 토큰은 이 기기의 앱 전용 저장소에만 보관된다.
 */
object SpotifyAuth {
    const val REDIRECT_URI = "nowplaying-login://callback"
    private const val SCOPES =
        "user-read-playback-state user-modify-playback-state user-read-currently-playing " +
            "playlist-read-private playlist-read-collaborative"

    private var prefs: SharedPreferences? = null
    private val mutex = Mutex()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.applicationContext.getSharedPreferences("spotify", Context.MODE_PRIVATE)
        _connected.value = !refreshToken.isNullOrBlank() && !clientId.isNullOrBlank()
    }

    var clientId: String?
        get() = prefs?.getString("client_id", null)
        set(v) {
            prefs?.edit()?.putString("client_id", v?.trim())?.apply()
        }

    private var accessTokenValue: String?
        get() = prefs?.getString("access", null)
        set(v) {
            prefs?.edit()?.putString("access", v)?.apply()
        }
    private var refreshToken: String?
        get() = prefs?.getString("refresh", null)
        set(v) {
            prefs?.edit()?.putString("refresh", v)?.apply()
        }
    private var expiresAt: Long
        get() = prefs?.getLong("expires", 0L) ?: 0L
        set(v) {
            prefs?.edit()?.putLong("expires", v)?.apply()
        }

    fun clearMessage() {
        _message.value = null
    }

    /** 브라우저로 열 Spotify 로그인 주소를 만든다 */
    fun buildAuthUrl(): String? {
        val id = clientId?.takeIf { it.isNotBlank() } ?: return null
        val verifier = randomString(64)
        val state = randomString(16)
        prefs?.edit()?.putString("verifier", verifier)?.putString("state", state)?.apply()
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        return Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", id)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("state", state)
            .appendQueryParameter("scope", SCOPES)
            .build()
            .toString()
    }

    /** 로그인 후 앱으로 돌아온 주소를 처리해 토큰을 받는다 */
    suspend fun handleRedirect(uri: Uri) {
        val error = uri.getQueryParameter("error")
        if (error != null) {
            _message.value = if (error == "access_denied") "연결을 취소했어요." else "로그인 오류: $error"
            return
        }
        val code = uri.getQueryParameter("code") ?: return
        val state = uri.getQueryParameter("state")
        if (state != prefs?.getString("state", null)) {
            _message.value = "로그인 확인에 실패했어요. 다시 시도해 주세요."
            return
        }
        val verifier = prefs?.getString("verifier", null) ?: return
        val id = clientId ?: return
        val ok = tokenRequest(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to REDIRECT_URI,
            "client_id" to id,
            "code_verifier" to verifier,
        )
        if (ok) {
            _connected.value = true
            _message.value = "Spotify 계정이 연결됐어요."
        }
    }

    /** 유효한 접근 토큰. 만료됐으면 자동으로 새로 받는다 */
    suspend fun accessToken(forceRefresh: Boolean = false): String? = mutex.withLock {
        val now = System.currentTimeMillis()
        val current = accessTokenValue
        if (!forceRefresh && current != null && now < expiresAt - 60_000) return@withLock current
        val rt = refreshToken ?: return@withLock null
        val id = clientId ?: return@withLock null
        val ok = tokenRequest("grant_type" to "refresh_token", "refresh_token" to rt, "client_id" to id)
        if (ok) accessTokenValue else null
    }

    fun logout() {
        prefs?.edit()?.remove("access")?.remove("refresh")?.remove("expires")?.apply()
        _connected.value = false
    }

    private suspend fun tokenRequest(vararg params: Pair<String, String>): Boolean = withContext(Dispatchers.IO) {
        try {
            val body = params.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
            val c = URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            c.outputStream.use { it.write(body.toByteArray()) }
            val codeHttp = c.responseCode
            val text = (if (codeHttp in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            c.disconnect()
            if (codeHttp !in 200..299) {
                val desc = runCatching { JSONObject(text).optString("error_description") }.getOrNull()
                if (codeHttp == 400 && params.any { it.first == "grant_type" && it.second == "refresh_token" }) {
                    // 연결이 해제됐거나 토큰이 폐기됨 → 다시 로그인 필요
                    logout()
                    _message.value = "Spotify 연결이 만료됐어요. 다시 연결해 주세요."
                } else {
                    _message.value = "연결 실패 ($codeHttp) ${desc ?: ""}".trim()
                }
                return@withContext false
            }
            val o = JSONObject(text)
            accessTokenValue = o.getString("access_token")
            expiresAt = System.currentTimeMillis() + o.optLong("expires_in", 3600) * 1000
            o.optString("refresh_token").takeIf { it.isNotBlank() }?.let { refreshToken = it }
            true
        } catch (e: Exception) {
            _message.value = "인터넷 연결을 확인해 주세요."
            false
        }
    }

    private fun randomString(len: Int): String {
        val bytes = ByteArray(len)
        SecureRandom().nextBytes(bytes)
        return base64Url(bytes).take(len)
    }

    private fun base64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}

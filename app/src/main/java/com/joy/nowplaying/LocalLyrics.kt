package com.joy.nowplaying

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 사용자가 지정한 폴더의 .lrc / .txt 가사 파일에서 곡 가사를 찾는다.
 * 파일 이름에 곡 제목이 들어 있으면 맞는 파일로 본다. (예: "이찬혁 - 파노라마.lrc")
 */
object LocalLyrics {
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val prefs get() = appContext?.getSharedPreferences("lyrics", Context.MODE_PRIVATE)

    val folder: Uri?
        get() = prefs?.getString("folder", null)?.let(Uri::parse)

    fun setFolder(uri: Uri) {
        val ctx = appContext ?: return
        try {
            ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {
        }
        prefs?.edit()?.putString("folder", uri.toString())?.apply()
    }

    suspend fun find(track: TrackInfo): LyricsResult? = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext null
        val tree = folder ?: return@withContext null
        try {
            val dir = DocumentFile.fromTreeUri(ctx, tree) ?: return@withContext null
            val title = normalize(LyricsRepo.cleanTitle(track.title))
            if (title.isBlank()) return@withContext null
            val artist = normalize(track.artist.substringBefore(",").substringBefore("&"))
            val best = dir.listFiles()
                .filter { f ->
                    val n = f.name?.lowercase() ?: return@filter false
                    f.isFile && (n.endsWith(".lrc") || n.endsWith(".txt"))
                }
                .mapNotNull { f ->
                    val n = normalize(f.name!!.substringBeforeLast('.'))
                    if (!n.contains(title)) return@mapNotNull null
                    var score = 10
                    if (artist.isNotBlank() && n.contains(artist)) score += 5
                    if (f.name!!.lowercase().endsWith(".lrc")) score += 2
                    score -= (n.length - title.length - artist.length).coerceAtLeast(0) / 10
                    f to score
                }
                .maxByOrNull { it.second }
                ?.first ?: return@withContext null
            val text = ctx.contentResolver.openInputStream(best.uri)?.bufferedReader()?.use { it.readText() }
                ?: return@withContext null
            val lines = LyricsRepo.parseLrc(text)
            if (lines.isNotEmpty()) LyricsResult.Synced(lines) else LyricsResult.Plain(text.trim())
        } catch (e: Exception) {
            null
        }
    }

    /** 공백·기호를 빼고 소문자로 맞춰 비교 */
    fun normalize(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() }
}

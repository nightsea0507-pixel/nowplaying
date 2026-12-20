package com.joy.nowplaying

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * 사용자가 앱 안에서 직접 입력하거나 싱크를 맞춘 가사.
 * 곡마다 앱 내부 저장소에 .lrc 파일 하나로 저장되고, 다른 어떤 가사보다 먼저 쓰인다.
 */
object UserLyrics {
    private var dir: File? = null

    fun init(context: Context) {
        dir = File(context.filesDir, "user_lyrics").apply { mkdirs() }
    }

    private fun fileFor(track: TrackInfo): File? = fileFor(track.artist, track.title)

    private fun fileFor(artist: String, title: String): File? {
        val d = dir ?: return null
        val key = LocalLyrics.normalize(artist) + "|" + LocalLyrics.normalize(title)
        val hash = MessageDigest.getInstance("SHA-1").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(d, "$hash.lrc")
    }

    fun exists(track: TrackInfo): Boolean = fileFor(track)?.exists() == true

    fun raw(track: TrackInfo): String? = fileFor(track)?.takeIf { it.exists() }?.readText()

    fun load(track: TrackInfo): LyricsResult? {
        val text = raw(track)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val lines = LyricsRepo.parseLrc(text)
        return if (lines.isNotEmpty()) LyricsResult.Synced(lines) else LyricsResult.Plain(text)
    }

    fun save(track: TrackInfo, text: String) {
        val f = fileFor(track) ?: return
        val header = "[ti:${track.title}]\n[ar:${track.artist}]\n"
        f.writeText(if (text.contains("[ti:")) text else header + text)
    }

    fun delete(track: TrackInfo) {
        fileFor(track)?.delete()
    }

    private val tiTag = Regex("""(?m)^\[ti:(.*)]\s*$""")
    private val arTag = Regex("""(?m)^\[ar:(.*)]\s*$""")

    /** 내보내기용: (가수, 제목, 파일 내용) */
    fun all(): List<Triple<String, String, String>> =
        dir?.listFiles { f -> f.name.endsWith(".lrc") }.orEmpty().mapNotNull { f ->
            val text = f.readText()
            val title = tiTag.find(text)?.groupValues?.get(1)?.trim() ?: return@mapNotNull null
            val artist = arTag.find(text)?.groupValues?.get(1)?.trim() ?: ""
            Triple(artist, title, text)
        }.sortedWith(compareBy({ it.first }, { it.second }))

    /**
     * 불러오기: 파일 안의 [ti:] [ar:] 표시로 곡을 정하고, 없으면 파일 이름 "가수 - 제목"을 쓴다.
     * 성공하면 true.
     */
    fun importFile(fileName: String, text: String): Boolean {
        var title = tiTag.find(text)?.groupValues?.get(1)?.trim()
        var artist = arTag.find(text)?.groupValues?.get(1)?.trim()
        if (title.isNullOrBlank()) {
            val base = fileName.substringBeforeLast('.')
            if (base.contains(" - ")) {
                artist = base.substringBefore(" - ").trim()
                title = base.substringAfter(" - ").trim()
            } else {
                title = base.trim()
            }
        }
        if (title.isNullOrBlank() || text.isBlank()) return false
        val a = artist ?: ""
        val f = fileFor(a, title) ?: return false
        val body = text.lines().filterNot { tiTag.matches(it) || arTag.matches(it) }.joinToString("\n").trim()
        f.writeText("[ti:$title]\n[ar:$a]\n$body")
        return true
    }
}

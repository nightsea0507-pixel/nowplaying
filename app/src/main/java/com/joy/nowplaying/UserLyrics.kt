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

    private fun fileFor(track: TrackInfo): File? {
        val d = dir ?: return null
        val key = LocalLyrics.normalize(track.artist) + "|" + LocalLyrics.normalize(track.title)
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
}

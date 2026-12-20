package com.joy.nowplaying

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 직접 넣은 가사를 폴더에 .lrc 파일로 내보내고 다시 불러오기 */
object LyricsBackup {
    private val bad = Regex("""[\\/:*?"<>|\n\r]""")

    private fun fileName(artist: String, title: String): String {
        val raw = if (artist.isBlank()) title else "$artist - $title"
        return raw.replace(bad, "_").trim().take(120) + ".lrc"
    }

    suspend fun export(context: Context, tree: Uri): String = withContext(Dispatchers.IO) {
        try {
            val dir = DocumentFile.fromTreeUri(context, tree) ?: return@withContext "폴더를 열 수 없어요"
            val items = UserLyrics.all()
            if (items.isEmpty()) return@withContext "아직 직접 넣은 가사가 없어요"
            var ok = 0
            for ((artist, title, text) in items) {
                val name = fileName(artist, title)
                dir.findFile(name)?.delete()
                val f = dir.createFile("application/octet-stream", name) ?: continue
                context.contentResolver.openOutputStream(f.uri)?.use { it.write(text.toByteArray()) } ?: continue
                ok++
            }
            "가사 ${ok}곡을 내보냈어요"
        } catch (e: Exception) {
            "내보내지 못했어요: ${e.message}"
        }
    }

    suspend fun import(context: Context, tree: Uri): String = withContext(Dispatchers.IO) {
        try {
            val dir = DocumentFile.fromTreeUri(context, tree) ?: return@withContext "폴더를 열 수 없어요"
            var ok = 0
            for (f in dir.listFiles()) {
                val name = f.name ?: continue
                if (!f.isFile || !name.lowercase().endsWith(".lrc")) continue
                val text = context.contentResolver.openInputStream(f.uri)?.bufferedReader()?.use { it.readText() } ?: continue
                if (UserLyrics.importFile(name, text)) ok++
            }
            LyricsRepo.invalidate()
            if (ok == 0) "불러올 .lrc 파일이 없어요" else "가사 ${ok}곡을 불러왔어요"
        } catch (e: Exception) {
            "불러오지 못했어요: ${e.message}"
        }
    }
}

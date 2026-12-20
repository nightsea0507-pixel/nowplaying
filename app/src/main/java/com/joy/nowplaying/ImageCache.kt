package com.joy.nowplaying

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** 목록용 앨범아트를 내려받아 메모리에 잠깐 보관 */
object ImageCache {
    private val cache = LruCache<String, Bitmap>(120)

    fun peek(url: String): Bitmap? = cache.get(url)

    suspend fun load(url: String): Bitmap? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            try {
                val c = URL(url).openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 10000
                val bmp = c.inputStream.use { BitmapFactory.decodeStream(it) }
                c.disconnect()
                bmp?.also { cache.put(url, it) }
            } catch (e: Exception) {
                null
            }
        }
    }
}

@Composable
fun rememberUrlBitmap(url: String?): Bitmap? {
    val bmp by produceState(initialValue = url?.let { ImageCache.peek(it) }, url) {
        value = url?.let { ImageCache.load(it) }
    }
    return bmp
}

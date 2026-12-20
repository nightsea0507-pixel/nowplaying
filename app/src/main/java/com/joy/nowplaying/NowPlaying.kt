package com.joy.nowplaying

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

const val SPOTIFY_PACKAGE = "com.spotify.music"

data class TrackInfo(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val art: Bitmap?,
    val packageName: String,
)

data class SessionQueueItem(
    val id: Long,
    val title: String,
    val subtitle: String,
    val icon: Bitmap?,
)

data class PlayState(
    val isPlaying: Boolean,
    val positionMs: Long,
    val updateTime: Long,
    val speed: Float,
)

/** 기기의 활성 미디어 세션 중 Spotify(없으면 다른 음악 앱)를 따라가는 저장소 */
object NowPlaying {
    private val _track = MutableStateFlow<TrackInfo?>(null)
    val track: StateFlow<TrackInfo?> = _track

    private val _state = MutableStateFlow(PlayState(false, 0L, 0L, 0f))
    val state: StateFlow<PlayState> = _state

    private val _queue = MutableStateFlow<List<SessionQueueItem>>(emptyList())
    /** 음악 앱이 재생 정보에 실어 보낸 대기열 (보내지 않는 앱도 있음) */
    val queue: StateFlow<List<SessionQueueItem>> = _queue

    private var controller: MediaController? = null
    private var manager: MediaSessionManager? = null
    private var component: ComponentName? = null
    private val handler = Handler(Looper.getMainLooper())

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = updateMeta(metadata)
        override fun onPlaybackStateChanged(state: PlaybackState?) = updateState(state)
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) = updateQueue(queue)
        override fun onSessionDestroyed() {
            controller?.unregisterCallback(this)
            controller = null
            refresh()
        }
    }

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    fun start(context: Context) {
        stop()
        val c = ComponentName(context, MediaListenerService::class.java)
        component = c
        val m = context.getSystemService(MediaSessionManager::class.java) ?: return
        manager = m
        try {
            m.addOnActiveSessionsChangedListener(sessionsListener, c, handler)
            pick(m.getActiveSessions(c))
        } catch (e: SecurityException) {
            // 알림 접근 권한이 아직 없음
        }
    }

    fun stop() {
        try {
            manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        controller?.unregisterCallback(callback)
        controller = null
    }

    fun refresh() {
        val m = manager ?: return
        val c = component ?: return
        try {
            pick(m.getActiveSessions(c))
        } catch (_: SecurityException) {
        }
    }

    private fun pick(list: List<MediaController>?) {
        val sessions = list ?: emptyList()
        val chosen = sessions.firstOrNull { it.packageName == SPOTIFY_PACKAGE } ?: sessions.firstOrNull()
        val current = controller
        if (chosen != null && current != null && chosen.sessionToken == current.sessionToken) return
        current?.unregisterCallback(callback)
        controller = chosen
        chosen?.registerCallback(callback, handler)
        updateMeta(chosen?.metadata)
        updateState(chosen?.playbackState)
        updateQueue(chosen?.queue)
    }

    private fun updateMeta(m: MediaMetadata?) {
        val c = controller
        if (m == null || c == null) {
            _track.value = null
            return
        }
        val rawArt = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        // Spotify는 커버 없는 로컬 파일에 회색 CD 모양 기본 그림을 보낸다 → 커버 없음으로 처리
        val art = rawArt?.takeUnless { isPlaceholderArt(it) }
        val title = m.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = m.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: m.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: ""
        val album = m.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val old = _track.value
        // 같은 곡이면 앨범아트가 잠깐 빠져도 기존 이미지를 유지
        val keptArt = art ?: if (rawArt == null && old != null && old.title == title && old.artist == artist) old.art else null
        _track.value = TrackInfo(
            title = title,
            artist = artist,
            album = album,
            durationMs = m.getLong(MediaMetadata.METADATA_KEY_DURATION),
            art = keptArt,
            packageName = c.packageName,
        )
    }

    private fun updateQueue(q: List<MediaSession.QueueItem>?) {
        _queue.value = q.orEmpty().map {
            SessionQueueItem(
                id = it.queueId,
                title = it.description.title?.toString() ?: "",
                subtitle = it.description.subtitle?.toString() ?: "",
                icon = it.description.iconBitmap,
            )
        }
    }

    fun activeQueueId(): Long = controller?.playbackState?.activeQueueItemId ?: MediaSession.QueueItem.UNKNOWN_ID.toLong()

    fun skipToQueueItem(id: Long) {
        controller?.transportControls?.skipToQueueItem(id)
    }

    private fun updateState(s: PlaybackState?) {
        _state.value = if (s == null) {
            PlayState(false, 0L, SystemClock.elapsedRealtime(), 0f)
        } else {
            val playing = s.state == PlaybackState.STATE_PLAYING
            PlayState(
                isPlaying = playing,
                positionMs = s.position,
                updateTime = s.lastPositionUpdateTime,
                speed = if (playing) s.playbackSpeed else 0f,
            )
        }
    }

    private var lastChecked: Bitmap? = null
    private var lastCheckedResult = false

    /** 채도가 거의 없고 밝기 단계가 몇 개뿐인 단색 그림이면 기본 그림으로 본다 */
    private fun isPlaceholderArt(src: Bitmap): Boolean {
        if (src === lastChecked) return lastCheckedResult
        val result = try {
            val soft = if (src.config == Bitmap.Config.HARDWARE) src.copy(Bitmap.Config.ARGB_8888, false) else src
            val n = 32
            val small = Bitmap.createScaledBitmap(soft, n, n, true)
            val px = IntArray(n * n)
            small.getPixels(px, 0, n, 0, 0, n, n)
            val hsv = FloatArray(3)
            val buckets = IntArray(32)
            var satSum = 0f
            for (c in px) {
                android.graphics.Color.colorToHSV(c, hsv)
                satSum += hsv[1]
                buckets[(hsv[2] * 31f).toInt().coerceIn(0, 31)]++
            }
            val avgSat = satSum / px.size
            val top3 = buckets.sortedDescending().take(3).sum()
            avgSat < 0.08f && top3 >= px.size * 0.85f
        } catch (e: Exception) {
            false
        }
        lastChecked = src
        lastCheckedResult = result
        return result
    }

    /** 마지막 상태 업데이트 이후 흐른 시간을 더한 현재 재생 위치 */
    fun currentPosition(): Long {
        val s = _state.value
        val base = if (!s.isPlaying || s.updateTime <= 0L) {
            s.positionMs
        } else {
            s.positionMs + ((SystemClock.elapsedRealtime() - s.updateTime) * s.speed).toLong()
        }
        val dur = _track.value?.durationMs ?: 0L
        return if (dur > 0) base.coerceIn(0L, dur) else base.coerceAtLeast(0L)
    }

    fun playPause() {
        val c = controller ?: return
        if (_state.value.isPlaying) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() {
        controller?.transportControls?.skipToNext()
    }

    fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    fun seekTo(ms: Long) {
        controller?.transportControls?.seekTo(ms)
    }
}

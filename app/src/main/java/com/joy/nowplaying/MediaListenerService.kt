package com.joy.nowplaying

import android.service.notification.NotificationListenerService

/**
 * 알림 접근 권한을 받기 위한 빈 서비스.
 * 이 권한이 있어야 다른 앱(Spotify)의 재생 세션을 읽고 조작할 수 있다.
 * 알림 내용 자체는 읽거나 저장하지 않는다.
 */
class MediaListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        NowPlaying.refresh()
    }
}

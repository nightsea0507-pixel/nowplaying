package com.joy.nowplaying

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationManagerCompat

class MainActivity : ComponentActivity() {

    private val hasAccess = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // 가사 보는 동안 화면이 꺼지지 않도록
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            NowPlayingApp(
                hasAccess = hasAccess.value,
                onGrant = {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                onOpenSpotify = { pkg -> openApp(pkg) },
                onOpenOutput = { openOutputSwitcher() },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val granted = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        hasAccess.value = granted
        if (granted) NowPlaying.start(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) NowPlaying.stop()
    }

    /** 출력 기기(블루투스 등) 선택 창. 기기마다 지원이 달라 안 되면 볼륨 패널을 연다. */
    private fun openOutputSwitcher() {
        try {
            startActivity(
                Intent("com.android.settings.panel.action.MEDIA_OUTPUT")
                    .putExtra("com.android.settings.panel.extra.PACKAGE_NAME", SPOTIFY_PACKAGE),
            )
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.Panel.ACTION_VOLUME))
            } catch (_: Exception) {
            }
        }
    }

    private fun openApp(pkg: String?) {
        val target = pkg ?: SPOTIFY_PACKAGE
        val intent = packageManager.getLaunchIntentForPackage(target)
            ?: packageManager.getLaunchIntentForPackage(SPOTIFY_PACKAGE)
        if (intent != null) startActivity(intent)
    }
}

package com.joy.nowplaying

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

private val QDim = Color.White.copy(alpha = 0.55f)

private sealed interface Load<out T> {
    data object Loading : Load<Nothing>
    data class Done<T>(val value: T) : Load<T>
    data class Failed(val message: String) : Load<Nothing>
}

private fun <T> ApiResult<T>.toLoad(): Load<T> = when (this) {
    is ApiResult.Ok -> Load.Done(value)
    is ApiResult.Error -> Load.Failed(message)
}

/** 가사 버튼처럼 위쪽 영역에 뜨는 '다음 재생 / 플레이리스트' 패널 */
@Composable
fun QueuePanel(trackKey: String, onConnect: () -> Unit, modifier: Modifier = Modifier) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val connected by SpotifyAuth.connected.collectAsState()
    var toast by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(toast) {
        if (toast != null) {
            kotlinx.coroutines.delay(3500)
            toast = null
        }
    }

    Column(modifier) {
        Row(Modifier.padding(top = 14.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("다음 재생", tab == 0) { tab = 0 }
            Pill("플레이리스트", tab == 1) { tab = 1 }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                tab == 0 -> UpNext(trackKey, connected, onConnect) { toast = it }
                !connected -> ConnectCard(onConnect)
                else -> Playlists { toast = it }
            }
        }
        toast?.let {
            Text(
                it,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Text(
        text,
        color = if (selected) Color.Black.copy(alpha = 0.8f) else Color.White.copy(alpha = 0.8f),
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.12f))
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    )
}

@Composable
private fun UpNext(trackKey: String, connected: Boolean, onConnect: () -> Unit, onToast: (String) -> Unit) {
    val sessionQueue by NowPlaying.queue.collectAsState()
    val activeId = NowPlaying.activeQueueId()
    val activeIndex = sessionQueue.indexOfFirst { it.id == activeId }
    val upcoming = if (activeIndex >= 0) sessionQueue.drop(activeIndex + 1) else sessionQueue

    // 1순위: Spotify가 재생 정보에 실어 보낸 대기열 (설정 없이 바로 동작)
    if (upcoming.isNotEmpty()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(upcoming) { _, item ->
                Row2(
                    image = item.icon,
                    url = null,
                    title = item.title,
                    subtitle = item.subtitle,
                ) { NowPlaying.skipToQueueItem(item.id) }
            }
        }
        return
    }

    // 2순위: Spotify 계정 연결 후 Web API로 받은 대기열
    if (!connected) {
        ConnectCard(onConnect)
        return
    }
    var state by remember { mutableStateOf<Load<List<SpTrack>>>(Load.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(trackKey, reload) {
        state = Load.Loading
        state = SpotifyApi.queue().toLoad()
    }
    when (val s = state) {
        Load.Loading -> Note("불러오는 중…")
        is Load.Failed -> Note(s.message)
        is Load.Done -> {
            if (s.value.isEmpty()) {
                Note("다음 재생 목록이 비어 있어요")
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(s.value.take(40)) { i, t ->
                        Row2(image = null, url = t.imageUrl, title = t.name, subtitle = t.artists) {
                            scope.launch {
                                val r = SpotifyApi.skip(i + 1)
                                if (r is ApiResult.Error) onToast(r.message)
                                kotlinx.coroutines.delay(600)
                                reload++
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Playlists(onToast: (String) -> Unit) {
    var selected by remember { mutableStateOf<SpPlaylist?>(null) }
    val current = selected
    if (current == null) {
        var state by remember { mutableStateOf<Load<List<SpPlaylist>>>(Load.Loading) }
        LaunchedEffect(Unit) { state = SpotifyApi.playlists().toLoad() }
        when (val s = state) {
            Load.Loading -> Note("불러오는 중…")
            is Load.Failed -> Note(s.message)
            is Load.Done -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                itemsIndexed(s.value) { _, p ->
                    val sub = listOfNotNull(p.owner.takeIf { it.isNotBlank() }, if (p.total > 0) "${p.total}곡" else null)
                        .joinToString(" · ")
                    Row2(image = null, url = p.imageUrl, title = p.name, subtitle = sub, big = true) { selected = p }
                }
                item {
                    Text(
                        "Spotify 연결 해제",
                        color = QDim,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .padding(top = 18.dp)
                            .clickable { SpotifyAuth.logout() }
                            .padding(vertical = 8.dp),
                    )
                }
            }
        }
    } else {
        PlaylistDetail(current, onBack = { selected = null }, onToast = onToast)
    }
}

@Composable
private fun PlaylistDetail(p: SpPlaylist, onBack: () -> Unit, onToast: (String) -> Unit) {
    var state by remember(p.id) { mutableStateOf<Load<List<SpTrack>>>(Load.Loading) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(p.id) { state = SpotifyApi.playlistItems(p.id).toLoad() }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onBack)
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(p.name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when (val s = state) {
            Load.Loading -> Note("불러오는 중…")
            is Load.Failed -> Note(s.message)
            is Load.Done -> if (s.value.isEmpty()) {
                Note("Spotify가 이 플레이리스트의 곡 목록을 보여주지 않아요")
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    itemsIndexed(s.value) { i, t ->
                        Row2(image = null, url = t.imageUrl, title = t.name, subtitle = t.artists) {
                            scope.launch {
                                val r = SpotifyApi.playContext(p.uri, i)
                                if (r is ApiResult.Error) onToast(r.message)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Row2(
    image: Bitmap?,
    url: String?,
    title: String,
    subtitle: String,
    big: Boolean = false,
    onClick: () -> Unit,
) {
    val bmp = image ?: rememberUrlBitmap(url)
    val size = if (big) 54.dp else 46.dp
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(bmp.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.MusicNote, null, tint = QDim, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = QDim, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, color = QDim, fontSize = 15.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ConnectCard(onConnect: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
            Text("Spotify 계정을 연결해 주세요", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "연결하면 다음 재생 목록과 내 플레이리스트를 보고, 누르면 바로 재생할 수 있어요.",
                color = QDim, fontSize = 14.sp, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onConnect,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text("연결하기", fontWeight = FontWeight.SemiBold) }
        }
    }
}

/** 처음 한 번: 개발자 앱의 Client ID를 넣고 Spotify 로그인으로 보내는 화면 */
@Composable
fun ConnectScreen(onClose: () -> Unit, onOpenUrl: (String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var clientId by remember { mutableStateOf(SpotifyAuth.clientId ?: "") }
    val message by SpotifyAuth.message.collectAsState()
    val connected by SpotifyAuth.connected.collectAsState()
    LaunchedEffect(connected) { if (connected) onClose() }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF0181818))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Spotify 연결", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("닫기", color = QDim, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
            }
            Spacer(Modifier.height(16.dp))
            Step("1", "아래 버튼으로 Spotify 개발자 대시보드를 열고 로그인한 뒤 Create app을 누르세요.")
            Button(
                onClick = { onOpenUrl("https://developer.spotify.com/dashboard") },
                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.15f), contentColor = Color.White),
                modifier = Modifier.padding(start = 30.dp, bottom = 12.dp),
            ) { Text("대시보드 열기") }
            Step("2", "App name과 설명은 아무거나 쓰고, Redirect URI에 아래 주소를 넣고 Add를 누르세요.")
            Row(
                Modifier
                    .padding(start = 30.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White.copy(alpha = 0.1f))
                    .clickable { clipboard.setText(AnnotatedString(SpotifyAuth.REDIRECT_URI)) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(SpotifyAuth.REDIRECT_URI, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.width(10.dp))
                Icon(Icons.Rounded.ContentCopy, null, tint = QDim, modifier = Modifier.size(18.dp))
            }
            Step("3", "'Which API/SDKs are you planning to use?'에서 Web API를 체크하고, 약관에 동의한 뒤 Save를 누르세요.")
            Step("4", "만들어진 앱 화면에서 Client ID를 복사해 아래에 붙여넣으세요. (Client secret은 필요 없어요)")
            OutlinedTextField(
                value = clientId,
                onValueChange = { clientId = it.trim() },
                singleLine = true,
                placeholder = { Text("Client ID") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = QDim,
                ),
                modifier = Modifier.fillMaxWidth().padding(start = 30.dp, bottom = 12.dp),
            )
            Step("5", "Spotify 로그인을 누르고 '동의'하면 이 앱으로 돌아와요. 비밀번호는 Spotify 화면에서만 입력돼요.")
            Button(
                onClick = {
                    SpotifyAuth.clearMessage()
                    SpotifyAuth.clientId = clientId
                    SpotifyAuth.buildAuthUrl()?.let(onOpenUrl)
                },
                enabled = clientId.length >= 16,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1ED760), contentColor = Color.Black),
                modifier = Modifier.padding(start = 30.dp),
            ) { Text("Spotify 로그인", fontWeight = FontWeight.SemiBold) }
            message?.let {
                Spacer(Modifier.height(14.dp))
                Text(it, color = Color(0xFFFFC2C2), fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun Step(num: String, text: String) {
    Row(Modifier.padding(bottom = 8.dp)) {
        Text(num, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(30.dp))
        Text(text, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, lineHeight = 21.sp)
    }
}

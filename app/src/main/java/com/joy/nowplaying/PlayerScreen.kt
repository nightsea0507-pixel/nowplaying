@file:OptIn(ExperimentalFoundationApi::class)

package com.joy.nowplaying

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.min

private val Dim = Color.White.copy(alpha = 0.6f)

@Composable
fun NowPlayingApp(hasAccess: Boolean, onGrant: () -> Unit, onOpenSpotify: (String?) -> Unit) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        if (hasAccess) PlayerRoot(onOpenSpotify) else PermissionScreen(onGrant)
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF3A1C2C), Color(0xFF121214)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(72.dp))
            Spacer(Modifier.height(20.dp))
            Text("알림 접근 권한이 필요해요", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Text(
                "Spotify에서 재생 중인 곡 정보를 받아오고 재생을 조작하려면 이 권한이 있어야 해요. " +
                    "설정 화면에서 '지금 재생 중'을 켜고 돌아오세요. 알림 내용은 읽거나 저장하지 않아요.",
                color = Dim, fontSize = 15.sp, textAlign = TextAlign.Center, lineHeight = 22.sp,
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text("설정 열기", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun PlayerRoot(onOpenSpotify: (String?) -> Unit) {
    val track by NowPlaying.track.collectAsStateWithLifecycle()
    val state by NowPlaying.state.collectAsStateWithLifecycle()

    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            position = NowPlaying.currentPosition()
            delay(100)
        }
    }

    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var lyrics by remember { mutableStateOf<LyricsResult>(LyricsResult.NotFound) }
    val t = track
    LaunchedEffect(t?.title, t?.artist) {
        if (t == null || t.title.isBlank()) {
            lyrics = LyricsResult.NotFound
        } else {
            lyrics = LyricsResult.Loading
            lyrics = LyricsRepo.fetch(t)
        }
    }

    val palette = remember(t?.art) { t?.art?.let { paletteOf(it) } }
    val topTarget = palette?.let { Color(it.getVibrantColor(it.getDominantColor(0xFF2A2A2E.toInt()))) } ?: Color(0xFF2A2A2E)
    val bottomTarget = palette?.let { Color(it.getDarkMutedColor(it.getDarkVibrantColor(0xFF121214.toInt()))) } ?: Color(0xFF121214)
    val top by animateColorAsState(topTarget, tween(900), label = "top")
    val bottom by animateColorAsState(bottomTarget, tween(900), label = "bottom")

    Box(Modifier.fillMaxSize()) {
        Background(t?.art, top, bottom)

        if (t == null) {
            EmptyState(onOpen = { onOpenSpotify(null) })
            return@Box
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
        ) {
            Grabber()
            if (showLyrics) {
                Row(Modifier.padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallArt(t.art)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.basicMarquee())
                        Text(t.artist, color = Dim, fontSize = 15.sp, maxLines = 1, modifier = Modifier.basicMarquee())
                    }
                }
                LyricsView(
                    result = lyrics,
                    positionMs = position,
                    onSeek = { NowPlaying.seekTo(it) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    val side = min(maxWidth.value, maxHeight.value).dp
                    AlbumArt(t.art, state.isPlaying, Modifier.size(side))
                }
                Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) {
                    Text(t.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.basicMarquee())
                    Text(t.artist, color = Dim, fontSize = 20.sp, maxLines = 1, modifier = Modifier.basicMarquee())
                }
            }

            Scrubber(position, t.durationMs) { NowPlaying.seekTo(it) }
            Controls(state.isPlaying)
            Row(
                Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundToggle(Icons.Rounded.FormatQuote, active = showLyrics) { showLyrics = !showLyrics }
                RoundToggle(Icons.Rounded.OpenInNew, active = false) { onOpenSpotify(t.packageName) }
            }
        }
    }
}

@Composable
private fun Background(art: Bitmap?, top: Color, bottom: Color) {
    val transition = rememberInfiniteTransition(label = "bgspin")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(90_000, easing = LinearEasing)),
        label = "rot",
    )
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom))))
    Crossfade(targetState = art, animationSpec = tween(1000), label = "bgfade") { b ->
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 2.4f
                        scaleY = 2.4f
                        rotationZ = rotation
                    }
                    .blur(100.dp, BlurredEdgeTreatment.Unbounded)
                    .alpha(0.75f),
            )
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.45f)))),
    )
}

@Composable
private fun Grabber() {
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(40.dp).height(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.35f)))
    }
}

@Composable
private fun AlbumArt(art: Bitmap?, playing: Boolean, modifier: Modifier) {
    // Apple Music처럼 일시정지하면 앨범아트가 살짝 작아진다
    val scale by animateFloatAsState(
        targetValue = if (playing) 1f else 0.8f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "artScale",
    )
    val elevation by animateDpAsState(if (playing) 30.dp else 10.dp, label = "artShadow")
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation, shape)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Crossfade(targetState = art, animationSpec = tween(500), label = "artFade") { b ->
                Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = Dim, modifier = Modifier.size(96.dp))
        }
    }
}

@Composable
private fun SmallArt(art: Bitmap?) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(56.dp).shadow(8.dp, shape).clip(shape).background(Color.White.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Image(art.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.MusicNote, null, tint = Dim)
        }
    }
}

@Composable
private fun Scrubber(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val liveFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val fraction = if (dragging) dragFraction else liveFraction
    val barHeight by animateDpAsState(if (dragging) 11.dp else 7.dp, label = "bar")
    val shownPos = if (dragging) (dragFraction * durationMs).toLong() else positionMs

    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(30.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { o ->
                            dragging = true
                            dragFraction = (o.x / widthPx).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            onSeek((dragFraction * durationMs).toLong())
                            dragging = false
                        },
                        onDragCancel = { dragging = false },
                        onHorizontalDrag = { change, _ ->
                            dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                        },
                    )
                }
                .pointerInput(durationMs) {
                    detectTapGestures { o ->
                        onSeek(((o.x / widthPx).coerceIn(0f, 1f) * durationMs).toLong())
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .background(Color.White.copy(alpha = if (dragging) 1f else 0.75f)),
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(formatTime(shownPos), color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("-" + formatTime((durationMs - shownPos).coerceAtLeast(0L)), color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Controls(playing: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PressIcon(Icons.Rounded.FastRewind, 46.dp) { NowPlaying.previous() }
        PressIcon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 68.dp) { NowPlaying.playPause() }
        PressIcon(Icons.Rounded.FastForward, 46.dp) { NowPlaying.next() }
    }
}

@Composable
private fun PressIcon(icon: ImageVector, size: Dp, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.82f else 1f, label = "press")
    Box(
        Modifier
            .size(size + 24.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (pressed) 0.12f else 0f))
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size))
    }
}

@Composable
private fun RoundToggle(icon: ImageVector, active: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(if (active) Color.White.copy(alpha = 0.85f) else Color.Transparent)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = if (active) Color.Black.copy(alpha = 0.7f) else Dim, modifier = Modifier.size(24.dp))
    }
}

@Composable
private fun LyricsView(result: LyricsResult, positionMs: Long, onSeek: (Long) -> Unit, modifier: Modifier) {
    Box(modifier) {
        when (result) {
            is LyricsResult.Synced -> SyncedLyrics(result.lines, positionMs, onSeek)
            is LyricsResult.Plain -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            ) {
                Text("싱크 정보가 없는 가사예요", color = Dim, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                Text(result.text, color = Color.White.copy(alpha = 0.85f), fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp)
            }
            LyricsResult.Loading -> CenterNote("가사 불러오는 중…")
            LyricsResult.Instrumental -> CenterNote("연주곡이에요 ♪")
            LyricsResult.NotFound -> CenterNote("이 곡의 가사를 찾지 못했어요")
            LyricsResult.Offline -> CenterNote("인터넷 연결을 확인해 주세요")
        }
    }
}

@Composable
private fun CenterNote(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Dim, fontSize = 17.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positionMs: Long, onSeek: (Long) -> Unit) {
    val active = run {
        var a = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs + 250) a = i else break
        }
        a
    }

    val listState = rememberLazyListState()
    var browsing by remember { mutableStateOf(false) }

    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) {
                browsing = true
            }
        }
    }
    // 손으로 넘겨 본 뒤 3초가 지나면 다시 현재 줄로 따라간다
    LaunchedEffect(browsing, listState.isScrollInProgress) {
        if (browsing && !listState.isScrollInProgress) {
            delay(3000)
            browsing = false
        }
    }
    LaunchedEffect(active, browsing) {
        if (!browsing && active >= 0) listState.animateScrollToItem(active)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 110.dp, bottom = 420.dp),
    ) {
        itemsIndexed(lines) { i, line ->
            val isActive = i == active
            val alpha by animateFloatAsState(
                targetValue = when {
                    isActive -> 1f
                    browsing -> 0.6f
                    i < active -> 0.3f
                    else -> 0.42f
                },
                animationSpec = tween(350),
                label = "lineAlpha",
            )
            val scale by animateFloatAsState(if (isActive) 1f else 0.95f, tween(350), label = "lineScale")
            val blurDp = if (isActive || browsing) 0.dp else (min(abs(i - active), 4) * 0.9f).dp
            val tapSource = remember { MutableInteractionSource() }
            Text(
                text = line.text.ifBlank { "• • •" },
                color = Color.White.copy(alpha = alpha),
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                lineHeight = 38.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .blur(blurDp, BlurredEdgeTreatment.Unbounded)
                    .clickable(interactionSource = tapSource, indication = null) {
                        browsing = false
                        onSeek(line.timeMs)
                    }
                    .padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun EmptyState(onOpen: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.MusicNote, null, tint = Dim, modifier = Modifier.size(64.dp))
            Spacer(Modifier.height(16.dp))
            Text("재생 중인 곡이 없어요", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("Spotify에서 노래를 틀면 여기에 바로 나타나요", color = Dim, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            Button(
                onClick = onOpen,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            ) { Text("Spotify 열기", fontWeight = FontWeight.SemiBold) }
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

private fun paletteOf(bitmap: Bitmap): Palette? = try {
    val soft = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
    Palette.from(soft).maximumColorCount(16).generate()
} catch (e: Exception) {
    null
}

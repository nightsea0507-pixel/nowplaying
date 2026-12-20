@file:OptIn(ExperimentalFoundationApi::class)

package com.joy.nowplaying

import android.graphics.Bitmap
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.MarqueeSpacing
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Airplay
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.VolumeMute
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.palette.graphics.Palette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

private val Pretendard = FontFamily(
    Font(R.font.pretendard_regular, FontWeight.Normal),
    Font(R.font.pretendard_medium, FontWeight.Medium),
    Font(R.font.pretendard_semibold, FontWeight.SemiBold),
    Font(R.font.pretendard_bold, FontWeight.Bold),
)

private val Dim = Color.White.copy(alpha = 0.55f)
private val Faint = Color.White.copy(alpha = 0.22f)
private val SidePad = 32.dp

@Composable
fun NowPlayingApp(
    hasAccess: Boolean,
    onGrant: () -> Unit,
    onOpenSpotify: (String?) -> Unit,
    onOpenOutput: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    MaterialTheme(colorScheme = darkColorScheme()) {
        CompositionLocalProvider(
            LocalTextStyle provides TextStyle(fontFamily = Pretendard, letterSpacing = (-0.01).em),
        ) {
            if (hasAccess) PlayerRoot(onOpenSpotify, onOpenOutput, onOpenUrl) else PermissionScreen(onGrant)
        }
    }
}

@Composable
private fun PermissionScreen(onGrant: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF5A4E44), Color(0xFF2A2420)))),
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
private fun PlayerRoot(onOpenSpotify: (String?) -> Unit, onOpenOutput: () -> Unit, onOpenUrl: (String) -> Unit) {
    val track by NowPlaying.track.collectAsStateWithLifecycle()
    val state by NowPlaying.state.collectAsStateWithLifecycle()

    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            position = NowPlaying.currentPosition()
            delay(100)
        }
    }

    var mode by rememberSaveable { mutableStateOf(Mode.Player) }
    var showConnect by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<EditorStart?>(null) }
    var lyrics by remember { mutableStateOf<LyricsResult>(LyricsResult.NotFound) }
    val t = track
    val lyricsVersion by LyricsRepo.version.collectAsStateWithLifecycle()
    LaunchedEffect(t?.title, t?.artist, lyricsVersion) {
        if (t == null || t.title.isBlank()) {
            lyrics = LyricsResult.NotFound
        } else {
            lyrics = LyricsResult.Loading
            lyrics = LyricsRepo.fetch(t)
        }
    }

    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun toast(msg: String) = android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
    val exportPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) scope.launch { toast(LyricsBackup.export(ctx, uri)) } }
    val importPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> if (uri != null) scope.launch { toast(LyricsBackup.import(ctx, uri)) } }
    val hasUserLyrics = remember(t?.title, t?.artist, lyricsVersion, lyrics) { t != null && UserLyrics.exists(t) }
    val menuItems: List<Pair<String, () -> Unit>> = if (t == null) emptyList() else buildList {
        add((if (hasUserLyrics) "내 가사 수정" else "가사 직접 입력") to { editor = EditorStart.Text })
        if (lyrics is LyricsResult.Synced || lyrics is LyricsResult.Plain) {
            add("탭으로 싱크 다시 맞추기" to { editor = EditorStart.Sync })
        }
        if (hasUserLyrics) add("내가 넣은 가사 지우기" to { UserLyrics.delete(t); LyricsRepo.invalidate() })
        add("가사 다시 찾기" to { LyricsRepo.invalidate() })
        add("내 가사 백업 내보내기" to { exportPicker.launch(null) })
        add("가사 백업 불러오기" to { importPicker.launch(null) })
        add("Spotify에서 열기" to { onOpenSpotify(t.packageName) })
    }

    val seed = t?.let { "${it.title}|${it.artist}" } ?: ""
    val ambient = remember(seed) { ambientFor(seed) }
    val palette = remember(t?.art) { t?.art?.let { paletteOf(it) } }
    val topTarget = palette?.let { Color(it.getMutedColor(it.getDominantColor(0xFF6E6458.toInt()))) }
        ?: if (t != null) ambient.bgTop else Color(0xFF6E6458)
    val bottomTarget = palette?.let { Color(it.getDarkMutedColor(it.getDarkVibrantColor(0xFF2E2822.toInt()))) }
        ?: if (t != null) ambient.bgBottom else Color(0xFF2E2822)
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
                .padding(horizontal = SidePad),
        ) {
            Grabber()

            Box(Modifier.weight(1f).fillMaxWidth()) {
                Crossfade(targetState = mode, animationSpec = tween(350), label = "mode") { m ->
                    if (m == Mode.Queue) {
                        Column(Modifier.fillMaxSize()) {
                            LyricsHeader(t, seed, menuItems)
                            QueuePanel(
                                trackKey = seed,
                                onConnect = { showConnect = true },
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    } else if (m == Mode.Lyrics) {
                        Column(Modifier.fillMaxSize()) {
                            LyricsHeader(t, seed, menuItems)
                            LyricsView(
                                result = lyrics,
                                positionMs = position,
                                onSeek = { NowPlaying.seekTo(it) },
                                onOpenSpotify = { onOpenSpotify(t.packageName) },
                                searchQuery = "${t.artist.substringBefore(",").trim()} ${LyricsRepo.cleanTitle(t.title).ifBlank { t.title }} 가사".trim(),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            Spacer(Modifier.height(28.dp))
                            BoxWithConstraints(
                                Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                val side = min(maxWidth.value, maxHeight.value).dp
                                AlbumArt(t.art, seed, state.isPlaying, Modifier.size(side))
                            }
                            Spacer(Modifier.height(28.dp))
                            TitleRow(t, menuItems)
                            Spacer(Modifier.height(18.dp))
                        }
                    }
                }
            }

            Scrubber(position, t.durationMs) { NowPlaying.seekTo(it) }
            Controls(state.isPlaying)
            VolumeRow()
            Spacer(Modifier.height(12.dp))
            BottomRow(
                lyricsOn = mode == Mode.Lyrics,
                queueOn = mode == Mode.Queue,
                onLyrics = { mode = if (mode == Mode.Lyrics) Mode.Player else Mode.Lyrics },
                onOutput = onOpenOutput,
                onQueue = { mode = if (mode == Mode.Queue) Mode.Player else Mode.Queue },
            )
            Spacer(Modifier.height(10.dp))
        }

        if (showConnect) {
            ConnectScreen(onClose = { showConnect = false }, onOpenUrl = onOpenUrl)
        }
        val e = editor
        if (e != null && t != null) {
            LyricsEditorScreen(track = t, current = lyrics, start = e, onClose = { editor = null })
        }
    }
}

private enum class Mode { Player, Lyrics, Queue }

@Composable
private fun Background(art: Bitmap?, top: Color, bottom: Color) {
    val transition = rememberInfiniteTransition(label = "bgspin")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(120_000, easing = LinearEasing)),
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
                        scaleX = 2.6f
                        scaleY = 2.6f
                        rotationZ = rotation
                    }
                    .blur(120.dp, BlurredEdgeTreatment.Unbounded)
                    .alpha(0.55f),
            )
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.12f), Color.Black.copy(alpha = 0.38f)),
                ),
            ),
    )
}

@Composable
private fun Grabber() {
    Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.width(36.dp).height(5.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.3f)))
    }
}

@Composable
private fun AlbumArt(art: Bitmap?, seed: String, playing: Boolean, modifier: Modifier) {
    // 일시정지하면 앨범아트가 작아지고, 재생하면 통통 튀며 커진다
    val scale by animateFloatAsState(
        targetValue = if (playing) 1f else 0.78f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow),
        label = "artScale",
    )
    val elevation by animateDpAsState(if (playing) 28.dp else 8.dp, label = "artShadow")
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        if (art != null) {
            Crossfade(targetState = art, animationSpec = tween(500), label = "artFade") { b ->
                Image(b.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        } else {
            GeneratedArt(seed, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun TitleRow(t: TrackInfo, menu: List<Pair<String, () -> Unit>>) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                t.title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.fillMaxWidth().fadingMarquee(),
            )
            Text(
                t.artist, color = Dim, fontSize = 21.sp, fontWeight = FontWeight.Normal,
                maxLines = 1, modifier = Modifier.fillMaxWidth().fadingMarquee(),
            )
        }
        Spacer(Modifier.width(12.dp))
        MoreButton(32.dp, menu)
    }
}

@Composable
private fun LyricsHeader(t: TrackInfo, seed: String, menu: List<Pair<String, () -> Unit>>) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        val shape = RoundedCornerShape(6.dp)
        Box(
            Modifier.size(62.dp).shadow(10.dp, shape).clip(shape).background(Color.White.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            val art = t.art
            if (art != null) {
                Image(art.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                GeneratedArt(seed, Modifier.fillMaxSize(), showNote = false)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.fillMaxWidth().fadingMarquee())
            Text(t.artist, color = Dim, fontSize = 19.sp, maxLines = 1, modifier = Modifier.fillMaxWidth().fadingMarquee())
        }
        Spacer(Modifier.width(12.dp))
        MoreButton(40.dp, menu)
    }
}

@Composable
private fun MoreButton(size: Dp, menu: List<Pair<String, () -> Unit>>) {
    val source = remember { MutableInteractionSource() }
    var open by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.16f))
                .clickable(interactionSource = source, indication = null) { open = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.MoreHoriz, null, tint = Color.White, modifier = Modifier.size(size * 0.62f))
        }
        androidx.compose.material3.DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(14.dp),
            containerColor = Color(0xFF2A2A2C),
        ) {
            menu.forEach { (label, action) ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(label, color = Color.White, fontSize = 16.sp) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
        }
    }
}

/** Apple Music식 얇은 막대 슬라이더 (재생바·볼륨 공용) */
@Composable
private fun ThinBar(
    fraction: Float,
    dragging: Boolean,
    knob: Dp,
    onDragStart: (Float) -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onTap: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val barHeight by animateDpAsState(if (dragging) 10.dp else 5.dp, label = "bar")
    val density = LocalDensity.current
    Box(
        modifier
            .height(32.dp)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o -> onDragStart((o.x / widthPx).coerceIn(0f, 1f)) },
                    onDragEnd = { onDragEnd() },
                    onDragCancel = { onDragEnd() },
                    onHorizontalDrag = { change, _ -> onDrag((change.position.x / widthPx).coerceIn(0f, 1f)) },
                )
            }
            .pointerInput(Unit) {
                detectTapGestures { o -> onTap((o.x / widthPx).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(barHeight)
                .clip(RoundedCornerShape(50))
                .background(Faint),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(fraction)
                    .background(Color.White.copy(alpha = if (dragging) 0.95f else 0.6f)),
            )
        }
        if (knob > 0.dp) {
            val x = with(density) { (widthPx * fraction).toDp() } - knob / 2
            Box(
                Modifier
                    .offset(x = x.coerceAtLeast(0.dp))
                    .size(knob)
                    .shadow(if (knob > 12.dp) 4.dp else 0.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

@Composable
private fun Scrubber(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val live = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val fraction = if (dragging) dragFraction else live
    val shownPos = if (dragging) (dragFraction * durationMs).toLong() else positionMs

    Column(Modifier.fillMaxWidth()) {
        ThinBar(
            fraction = fraction,
            dragging = dragging,
            knob = if (dragging) 0.dp else 9.dp,
            onDragStart = {
                dragging = true
                dragFraction = it
            },
            onDrag = { dragFraction = it },
            onDragEnd = {
                if (dragging) onSeek((dragFraction * durationMs).toLong())
                dragging = false
            },
            onTap = { onSeek((it * durationMs).toLong()) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().offset(y = (-4).dp)) {
            Text(formatTime(shownPos), color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text("−" + formatTime((durationMs - shownPos).coerceAtLeast(0L)), color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

private enum class Glyph { Play, Pause, Next, Prev }

@Composable
private fun Controls(playing: Boolean) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PressGlyph(Glyph.Prev, 32.dp) { NowPlaying.previous() }
        PressGlyph(if (playing) Glyph.Pause else Glyph.Play, 36.dp) { NowPlaying.playPause() }
        PressGlyph(Glyph.Next, 32.dp) { NowPlaying.next() }
    }
}

@Composable
private fun PressGlyph(glyph: Glyph, size: Dp, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.8f else 1f, label = "press")
    Box(
        Modifier
            .size(size + 28.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (pressed) 0.12f else 0f))
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) { drawGlyph(glyph) }
    }
}

/** Apple Music처럼 두툼하고 모서리가 둥근 재생 버튼 모양을 직접 그린다 */
private fun DrawScope.drawGlyph(glyph: Glyph) {
    val w = size.width
    val h = size.height
    val c = Color.White
    when (glyph) {
        Glyph.Pause -> {
            val r = CornerRadius(w * 0.07f)
            drawRoundRect(c, topLeft = Offset(w * 0.12f, 0f), size = Size(w * 0.29f, h), cornerRadius = r)
            drawRoundRect(c, topLeft = Offset(w * 0.59f, 0f), size = Size(w * 0.29f, h), cornerRadius = r)
        }
        Glyph.Play -> tri(Offset(w * 0.14f, h * 0.04f), Offset(w * 0.96f, h * 0.5f), Offset(w * 0.14f, h * 0.96f), c, w * 0.1f)
        Glyph.Next -> {
            tri(Offset(w * 0.03f, h * 0.22f), Offset(w * 0.5f, h * 0.5f), Offset(w * 0.03f, h * 0.78f), c, w * 0.07f)
            tri(Offset(w * 0.5f, h * 0.22f), Offset(w * 0.97f, h * 0.5f), Offset(w * 0.5f, h * 0.78f), c, w * 0.07f)
        }
        Glyph.Prev -> {
            tri(Offset(w * 0.97f, h * 0.22f), Offset(w * 0.5f, h * 0.5f), Offset(w * 0.97f, h * 0.78f), c, w * 0.07f)
            tri(Offset(w * 0.5f, h * 0.22f), Offset(w * 0.03f, h * 0.5f), Offset(w * 0.5f, h * 0.78f), c, w * 0.07f)
        }
    }
}

private fun DrawScope.tri(a: Offset, b: Offset, c: Offset, color: Color, round: Float) {
    val p = Path().apply {
        moveTo(a.x, a.y)
        lineTo(b.x, b.y)
        lineTo(c.x, c.y)
        close()
    }
    drawPath(p, color)
    drawPath(p, color, style = Stroke(width = round, join = StrokeJoin.Round))
}

@Composable
private fun VolumeRow() {
    val context = LocalContext.current
    val am = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { (am?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1) }
    var dragging by remember { mutableStateOf(false) }
    var level by remember { mutableFloatStateOf(0f) }

    // 하드웨어 볼륨 버튼으로 바꿔도 따라오도록 주기적으로 읽는다
    LaunchedEffect(am) {
        while (true) {
            if (!dragging && am != null) level = am.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
            delay(400)
        }
    }

    val apply: (Float) -> Unit = { f ->
        level = f
        am?.setStreamVolume(AudioManager.STREAM_MUSIC, (f * max).roundToInt(), 0)
    }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.VolumeMute, null, tint = Dim, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        ThinBar(
            fraction = level,
            dragging = dragging,
            knob = 26.dp,
            onDragStart = {
                dragging = true
                apply(it)
            },
            onDrag = { apply(it) },
            onDragEnd = { dragging = false },
            onTap = { apply(it) },
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Rounded.VolumeUp, null, tint = Dim, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun BottomRow(lyricsOn: Boolean, queueOn: Boolean, onLyrics: () -> Unit, onOutput: () -> Unit, onQueue: () -> Unit) {
    val outputName = rememberOutputName()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 46.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        val lyricSource = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (lyricsOn) Color.White.copy(alpha = 0.55f) else Color.Transparent)
                .clickable(interactionSource = lyricSource, indication = null, onClick = onLyrics),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.FormatQuote, null,
                tint = if (lyricsOn) Color.Black.copy(alpha = 0.55f) else Dim,
                modifier = Modifier.size(21.dp),
            )
        }

        val outSource = remember { MutableInteractionSource() }
        Column(
            Modifier.clickable(interactionSource = outSource, indication = null, onClick = onOutput),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Airplay, null, tint = Dim, modifier = Modifier.size(21.dp))
            }
            if (outputName.isNotBlank()) {
                Text(outputName, color = Dim, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
        }

        val queueSource = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (queueOn) Color.White.copy(alpha = 0.55f) else Color.Transparent)
                .clickable(interactionSource = queueSource, indication = null, onClick = onQueue),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.FormatListBulleted, null,
                tint = if (queueOn) Color.Black.copy(alpha = 0.55f) else Dim,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun rememberOutputName(): String {
    val context = LocalContext.current
    val am = remember { context.getSystemService(AudioManager::class.java) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(am) {
        while (true) {
            name = am?.let { outputName(it) } ?: ""
            delay(2000)
        }
    }
    return name
}

private val externalOutputs = setOf(
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_USB_HEADSET,
)

private fun outputName(am: AudioManager): String = try {
    val dev = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.type in externalOutputs }
    dev?.productName?.toString()?.takeIf { it.isNotBlank() } ?: "이 휴대전화"
} catch (e: Exception) {
    ""
}

@Composable
private fun LyricsView(
    result: LyricsResult,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    onOpenSpotify: () -> Unit,
    searchQuery: String,
    modifier: Modifier,
) {
    Box(modifier) {
        when (result) {
            is LyricsResult.Synced -> SyncedLyrics(result.lines, positionMs, onSeek)
            is LyricsResult.Plain -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 28.dp),
            ) {
                Text(
                    result.text, color = Color.White.copy(alpha = 0.85f), fontSize = 30.sp,
                    fontWeight = FontWeight.Bold, lineHeight = 40.sp, letterSpacing = (-0.02).em,
                )
                Spacer(Modifier.height(16.dp))
                Text("싱크 정보가 없는 가사예요", color = Dim, fontSize = 13.sp)
            }
            LyricsResult.Loading -> CenterNote("가사 불러오는 중…")
            LyricsResult.Instrumental -> CenterNote("연주곡이에요")
            LyricsResult.NotFound -> NotFoundLyrics(onOpenSpotify, searchQuery)
            LyricsResult.Offline -> CenterNote("인터넷 연결을 확인해 주세요")
        }
    }
}

@Composable
private fun NotFoundLyrics(onOpenSpotify: () -> Unit, searchQuery: String) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            LocalLyrics.setFolder(uri)
            LyricsRepo.invalidate()
        }
    }
    val hasFolder = LocalLyrics.folder != null
    Column(
        Modifier.fillMaxSize().padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("이 곡의 가사를 찾지 못했어요", color = Color.White.copy(alpha = 0.85f), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            "공개 가사 저장소에 아직 없는 곡이에요.",
            color = Dim, fontSize = 14.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(24.dp))
        PillButton("웹에서 가사 찾기", filled = true) { openLyricsSearch(context, searchQuery) }
        Spacer(Modifier.height(10.dp))
        PillButton("Spotify에서 가사 보기", filled = false, onClick = onOpenSpotify)
        Spacer(Modifier.height(10.dp))
        PillButton(if (hasFolder) "가사 폴더 바꾸기" else "내 가사 파일 폴더 지정", filled = false) { picker.launch(null) }
        if (hasFolder) {
            Spacer(Modifier.height(10.dp))
            PillButton("폴더 다시 확인", filled = false) { LyricsRepo.invalidate() }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "폴더에 \"가수 - 제목.lrc\" 파일을 넣어 두면 그 가사를 보여 줘요",
            color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PillButton(text: String, filled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (filled) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (filled) Color(0xFF1A1A1A) else Color.White,
            fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        )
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
            if (it is DragInteraction.Start) browsing = true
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
        if (!browsing) listState.animateScrollToItem(active.coerceAtLeast(0))
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 28.dp, bottom = 480.dp),
    ) {
        itemsIndexed(lines) { i, line ->
            val isActive = i == active
            val alpha by animateFloatAsState(
                targetValue = when {
                    isActive -> 1f
                    browsing -> 0.55f
                    i < active -> 0.18f
                    else -> 0.28f
                },
                animationSpec = tween(400),
                label = "lineAlpha",
            )
            val scale by animateFloatAsState(if (isActive) 1f else 0.97f, tween(400), label = "lineScale")
            val dist = if (active < 0) i + 1 else abs(i - active)
            val blurDp = if (isActive || browsing) 0.dp else (min(dist, 4) * 1.6f).dp
            val tapSource = remember { MutableInteractionSource() }
            Text(
                text = line.text.ifBlank { "•••" },
                color = Color.White.copy(alpha = alpha),
                fontSize = 34.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 43.sp,
                letterSpacing = (-0.02).em,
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
                    .padding(top = 14.dp, bottom = 22.dp),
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

/** 긴 제목은 잠시 멈췄다가 흐르고, 오른쪽 끝은 부드럽게 사라지게 */
private fun Modifier.fadingMarquee(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            brush = Brush.horizontalGradient(0f to Color.Black, 0.92f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }
    .basicMarquee(
        iterations = Int.MAX_VALUE,
        repeatDelayMillis = 2500,
        initialDelayMillis = 2500,
        spacing = MarqueeSpacing(64.dp),
    )

private data class Ambient(val a: Color, val b: Color, val c: Color, val glow: Color, val bgTop: Color, val bgBottom: Color)

/** 곡 제목·가수로 항상 같은 색 조합을 만든다 (같은 곡은 늘 같은 커버) */
private fun ambientFor(seed: String): Ambient {
    val h = seed.hashCode()
    val base = ((h ushr 1) % 360).toFloat()
    val shift = 25f + ((h ushr 9) % 40)
    fun hsv(hue: Float, sat: Float, v: Float) = Color.hsv(((hue % 360f) + 360f) % 360f, sat, v)
    return Ambient(
        a = hsv(base, 0.55f, 0.92f),
        b = hsv(base + shift, 0.65f, 0.72f),
        c = hsv(base - shift * 1.5f, 0.55f, 0.42f),
        glow = hsv(base + shift * 2f, 0.25f, 1f),
        bgTop = hsv(base, 0.35f, 0.45f),
        bgBottom = hsv(base - shift, 0.40f, 0.18f),
    )
}

/** 앨범아트가 없는 곡(로컬 파일 등)에 보여 줄, 천천히 움직이는 앰비언트 커버 */
@Composable
private fun GeneratedArt(seed: String, modifier: Modifier, showNote: Boolean = true) {
    val p = remember(seed) { ambientFor(seed) }
    val transition = rememberInfiniteTransition(label = "ambient")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(16_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift",
    )
    Box(modifier.background(p.c), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().blur(36.dp, BlurredEdgeTreatment.Rectangle)) {
            val w = size.width
            val h = size.height
            fun blob(color: Color, cx: Float, cy: Float, r: Float) {
                val center = Offset(cx, cy)
                drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center = center, radius = r), radius = r, center = center)
            }
            blob(p.a, w * (0.22f + 0.22f * drift), h * 0.28f, w * 0.75f)
            blob(p.b, w * (0.85f - 0.25f * drift), h * (0.78f - 0.1f * drift), w * 0.7f)
            blob(p.glow.copy(alpha = 0.55f), w * 0.62f, h * (0.18f + 0.32f * drift), w * 0.38f)
        }
        if (showNote) {
            Icon(
                Icons.Rounded.MusicNote, null,
                tint = Color.White.copy(alpha = 0.32f),
                modifier = Modifier.fillMaxSize(0.3f),
            )
        }
    }
}


/** 앱 위에 뜨는 브라우저 탭으로 가사 검색 결과를 연다. 닫으면 재생 화면으로 바로 돌아온다. */
private fun openLyricsSearch(context: android.content.Context, query: String) {
    val uri = android.net.Uri.parse("https://www.google.com/search?q=" + java.net.URLEncoder.encode(query, "UTF-8"))
    try {
        androidx.browser.customtabs.CustomTabsIntent.Builder()
            .setColorScheme(androidx.browser.customtabs.CustomTabsIntent.COLOR_SCHEME_DARK)
            .setShowTitle(true)
            .build()
            .launchUrl(context, uri)
    } catch (e: Exception) {
        try {
            context.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }
}

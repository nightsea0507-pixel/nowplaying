package com.joy.nowplaying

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.util.Locale

private val EDim = Color.White.copy(alpha = 0.55f)
private val timeTag = Regex("""\[(\d+):(\d+(?:\.\d+)?)]""")
private val metaTag = Regex("""^\[[a-zA-Z]+:.*]$""")

enum class EditorStart { Text, Sync }

/** 가사 직접 입력 + 탭으로 싱크 맞추기 */
@Composable
fun LyricsEditorScreen(track: TrackInfo, current: LyricsResult, start: EditorStart, onClose: () -> Unit) {
    var text by remember(track.title, track.artist) { mutableStateOf(initialText(track, current)) }
    var step by remember { mutableStateOf(if (start == EditorStart.Sync && plainLines(text).isNotEmpty()) EditorStart.Sync else EditorStart.Text) }

    fun saveAndClose(content: String) {
        UserLyrics.save(track, content.trim())
        LyricsRepo.invalidate()
        onClose()
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF2141414))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 22.dp, vertical = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step == EditorStart.Sync) {
                    Text("‹ 가사 수정", color = EDim, fontSize = 15.sp, modifier = Modifier.clickable { step = EditorStart.Text }.padding(vertical = 8.dp))
                    Spacer(Modifier.weight(1f))
                } else {
                    Text("가사 입력", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                }
                Text("닫기", color = EDim, fontSize = 15.sp, modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
            }
            Text(
                "${track.title} · ${track.artist}", color = EDim, fontSize = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(12.dp))

            if (step == EditorStart.Text) {
                TextStep(
                    text = text,
                    onText = { text = it },
                    onSync = { step = EditorStart.Sync },
                    onSave = { saveAndClose(text) },
                )
            } else {
                SyncStep(lines = plainLines(text), onSave = { lrc -> saveAndClose(lrc) })
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.TextStep(
    text: String,
    onText: (String) -> Unit,
    onSync: () -> Unit,
    onSave: () -> Unit,
) {
    Text(
        "한 줄에 한 소절씩 적어 주세요. [01:23.45] 같은 시간 표시가 있으면 싱크 가사로, 없으면 일반 가사로 저장돼요.",
        color = EDim, fontSize = 13.sp, lineHeight = 18.sp,
    )
    Spacer(Modifier.height(10.dp))
    Box(
        Modifier
            .weight(1f)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(14.dp),
    ) {
        BasicTextField(
            value = text,
            onValueChange = onText,
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp, lineHeight = 24.sp),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxSize(),
        )
        if (text.isEmpty()) Text("여기에 가사를 붙여넣거나 입력하세요", color = EDim, fontSize = 16.sp)
    }
    if (timeTag.containsMatchIn(text)) {
        Spacer(Modifier.height(10.dp))
        Text("전체 싱크 옮기기 (가사가 늦게 뜨면 −, 빨리 뜨면 +)", color = EDim, fontSize = 13.sp)
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallPill("−0.5초", Modifier.weight(1f)) { onText(shiftAll(text, -500)) }
            SmallPill("−0.1초", Modifier.weight(1f)) { onText(shiftAll(text, -100)) }
            SmallPill("+0.1초", Modifier.weight(1f)) { onText(shiftAll(text, 100)) }
            SmallPill("+0.5초", Modifier.weight(1f)) { onText(shiftAll(text, 500)) }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BigPill("탭으로 싱크 맞추기", filled = false, enabled = plainLines(text).isNotEmpty(), modifier = Modifier.weight(1f), onClick = onSync)
        BigPill("저장", filled = true, enabled = text.isNotBlank(), modifier = Modifier.weight(1f), onClick = onSave)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.SyncStep(lines: List<String>, onSave: (String) -> Unit) {
    // 기록된 줄: (시간, 가사). 가사가 빈 줄은 쉼표(간주)
    val entries = remember(lines) { mutableStateListOf<Pair<Long, String>>() }
    val state by NowPlaying.state.collectAsState()
    var pos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            pos = NowPlaying.currentPosition()
            delay(100)
        }
    }
    val next = entries.count { it.second.isNotEmpty() } // 다음에 찍을 가사 줄 번호
    val done = next >= lines.size
    // 화면 목록: 찍은 것 + 아직 안 찍은 가사 줄
    val rows: List<Pair<Long?, String>> = entries.map { it.first to it.second } + lines.drop(next).map { null to it }
    val activeRow = entries.size
    val listState = rememberLazyListState()
    LaunchedEffect(activeRow) { listState.animateScrollToItem((activeRow - 2).coerceAtLeast(0)) }

    fun stamp(text: String) {
        // 손이 늦게 반응하는 만큼 살짝 앞당겨 기록
        entries.add((NowPlaying.currentPosition() - 150).coerceAtLeast(0) to text)
    }

    Text("싱크 맞추기", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(4.dp))
    Text(
        "노래를 틀고 각 줄이 시작될 때 '지금!'을 누르세요. 노래가 쉬는 구간에서는 '쉼표'를 누르면 앞 줄 하이라이트가 꺼져요. 놓쳤으면 '한 줄 취소'.",
        color = EDim, fontSize = 13.sp, lineHeight = 18.sp,
    )
    Spacer(Modifier.height(10.dp))
    LazyColumn(
        state = listState,
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(vertical = 8.dp),
    ) {
        itemsIndexed(rows) { i, (time, line) ->
            val active = i == activeRow
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                Text(
                    time?.let { fmt(it) } ?: "--:--.--",
                    color = if (time != null) EDim else Color.White.copy(alpha = 0.25f),
                    fontSize = 13.sp, modifier = Modifier.width(72.dp).padding(top = 4.dp),
                )
                Text(
                    line.ifEmpty { "•••  (쉼표)" },
                    color = when {
                        active -> Color.White
                        line.isEmpty() -> Color.White.copy(alpha = 0.35f)
                        i < activeRow -> Color.White.copy(alpha = 0.45f)
                        else -> Color.White.copy(alpha = 0.3f)
                    },
                    fontSize = if (active) 22.sp else 17.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = if (active) 28.sp else 22.sp,
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(fmt(pos), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        SmallPill("처음부터") {
            entries.clear()
            NowPlaying.seekTo(0)
            if (!state.isPlaying) NowPlaying.playPause()
        }
        SmallPill(if (state.isPlaying) "일시정지" else "재생") { NowPlaying.playPause() }
        SmallPill("한 줄 취소") {
            if (entries.isNotEmpty()) {
                val removed = entries.removeAt(entries.lastIndex)
                NowPlaying.seekTo((removed.first - 3000).coerceAtLeast(0))
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val lastIsBreak = entries.lastOrNull()?.second?.isEmpty() == true
        BigPill(
            "쉼표",
            filled = false, enabled = entries.isNotEmpty() && !lastIsBreak, tall = true,
            modifier = Modifier.weight(1f),
        ) { stamp("") }
        if (!done) {
            BigPill(
                "지금! (${next + 1}/${lines.size})",
                filled = true, enabled = true, tall = true, modifier = Modifier.weight(2f),
            ) { stamp(lines[next]) }
        } else {
            BigPill("저장", filled = true, enabled = true, tall = true, modifier = Modifier.weight(2f)) {
                onSave(entries.joinToString("\n") { "[${fmt(it.first)}]${it.second}" })
            }
        }
    }
}

@Composable
private fun SmallPill(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun BigPill(
    text: String,
    filled: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    tall: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = when {
        !enabled -> Color.White.copy(alpha = 0.06f)
        filled -> Color.White.copy(alpha = 0.92f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = if (tall) 22.dp else 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.3f)
                filled -> Color(0xFF151515)
                else -> Color.White
            },
            fontSize = if (tall) 19.sp else 15.sp, fontWeight = FontWeight.Bold,
        )
    }
}

private fun initialText(track: TrackInfo, current: LyricsResult): String {
    UserLyrics.raw(track)?.let { raw ->
        return raw.lines().filterNot { metaTag.matches(it.trim()) && !timeTag.containsMatchIn(it) }.joinToString("\n").trim()
    }
    return when (current) {
        is LyricsResult.Synced -> current.lines.joinToString("\n") { "[${fmt(it.timeMs)}]${it.text}" }
        is LyricsResult.Plain -> current.text
        else -> ""
    }
}

/** 시간 표시를 뗀, 비어 있지 않은 줄 목록 */
private fun plainLines(text: String): List<String> =
    text.lines()
        .filterNot { metaTag.matches(it.trim()) && !timeTag.containsMatchIn(it) }
        .map { it.replace(timeTag, "").trim() }
        .filter { it.isNotEmpty() }

private fun shiftAll(text: String, deltaMs: Long): String =
    timeTag.replace(text) { m ->
        val ms = m.groupValues[1].toLong() * 60_000 + (m.groupValues[2].toDouble() * 1000).toLong()
        "[${fmt((ms + deltaMs).coerceAtLeast(0))}]"
    }

private fun fmt(ms: Long): String {
    val m = ms / 60_000
    val s = (ms % 60_000) / 1000.0
    return String.format(Locale.US, "%02d:%05.2f", m, s)
}

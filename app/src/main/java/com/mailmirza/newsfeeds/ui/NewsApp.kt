@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mailmirza.newsfeeds.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import com.mailmirza.newsfeeds.data.Article
import com.mailmirza.newsfeeds.data.Feeds
import com.mailmirza.newsfeeds.data.Region
import kotlinx.coroutines.delay
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale

// ---- Palette -------------------------------------------------------------------------------

private val Bg = Color(0xFF141414)
private val Red = Color(0xFFE50914)
private val White = Color.White
private val Light = Color(0xFFE5E5E5)
private val Muted = Color(0xFFAAAAAA)
private val Dim = Color(0xFF8A8A8A)

/** How long each story stays on screen before moving on. */
private const val STORY_MS = 12_000

private val Side = 42.dp

private enum class Mode { PLAY, BUTTONS, PICKER, QR, SOURCES }

private fun regionColor(r: Region) = Color(r.color)
private fun tint(r: Region) = lerp(regionColor(r), White, 0.55f)

// ---- App -----------------------------------------------------------------------------------

@Composable
fun NewsApp(vm: NewsViewModel) {
    val state by vm.state.collectAsState()
    var regionName by rememberSaveable { mutableStateOf(Region.ALL.name) }
    var currentId by rememberSaveable { mutableStateOf<String?>(null) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var mode by remember { mutableStateOf(Mode.PLAY) }

    val region = Region.valueOf(regionName)
    val playlist = state.playlists[region].orEmpty()
    val index = playlist.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    val article = playlist.getOrNull(index)

    /** The region that plays after this one runs out (ALL just starts again). */
    fun nextRegionAfter(r: Region): Region? {
        if (r == Region.ALL) return null
        val list = Region.assignable
        val i = list.indexOf(r)
        return (1..list.size).map { list[(i + it) % list.size] }
            .firstOrNull { state.playlists[it].orEmpty().isNotEmpty() }
    }

    val goNext: () -> Unit = {
        if (index < playlist.lastIndex) {
            currentId = playlist[index + 1].id
        } else {
            val nr = nextRegionAfter(region)
            if (nr != null && nr != region) {
                regionName = nr.name
                currentId = state.playlists[nr].orEmpty().firstOrNull()?.id
            } else {
                currentId = playlist.firstOrNull()?.id
            }
        }
    }
    val goPrev: () -> Unit = {
        if (index > 0) currentId = playlist[index - 1].id
    }
    val latestGoNext by rememberUpdatedState(goNext)

    // ---- Auto-advance with a progress bar ----
    val running = !paused && mode == Mode.PLAY && article != null
    val storyKey = "${region.name}|${article?.id}"
    val progress = remember { Animatable(0f) }
    var progressKey by remember { mutableStateOf("") }
    LaunchedEffect(storyKey, running) {
        if (progressKey != storyKey) {
            progress.snapTo(0f)
            progressKey = storyKey
        }
        if (!running) return@LaunchedEffect
        val remaining = ((1f - progress.value) * STORY_MS).toInt().coerceAtLeast(1)
        progress.animateTo(1f, tween(remaining, easing = LinearEasing))
        latestGoNext()
    }

    // ---- Focus follows the mode ----
    val rootFocus = remember { FocusRequester() }
    val qrFocus = remember { FocusRequester() }
    val pickerFocus = remember { FocusRequester() }
    val closeFocus = remember { FocusRequester() }
    val sourcesFocus = remember { FocusRequester() }
    LaunchedEffect(mode) {
        delay(60)
        runCatching {
            when (mode) {
                Mode.PLAY -> rootFocus
                Mode.BUTTONS -> qrFocus
                Mode.PICKER -> pickerFocus
                Mode.QR -> closeFocus
                Mode.SOURCES -> sourcesFocus
            }.requestFocus()
        }
    }
    BackHandler(enabled = mode != Mode.PLAY) {
        mode = if (mode == Mode.QR) Mode.BUTTONS else Mode.PLAY
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Red,
            onPrimary = White,
            background = Bg,
            surface = Bg,
            onSurface = White,
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Bg)
        ) {
            if (mode == Mode.SOURCES) {
                SourcesScreen(
                    state = state,
                    firstFocus = sourcesFocus,
                    onToggle = vm::toggleSource,
                    onCycleRegion = vm::cycleRegion,
                )
            } else {
                Player(
                    state = state,
                    region = region,
                    playlist = playlist,
                    index = index,
                    article = article,
                    paused = paused,
                    mode = mode,
                    progress = progress.value,
                    thenRegion = nextRegionAfter(region),
                    rootFocus = rootFocus,
                    qrFocus = qrFocus,
                    onPrev = goPrev,
                    onNext = goNext,
                    onTogglePause = { paused = !paused },
                    onOpenPicker = { mode = Mode.PICKER },
                    onButtons = { mode = Mode.BUTTONS },
                    onLeaveButtons = { mode = Mode.PLAY },
                    onQr = { if (article != null) mode = Mode.QR },
                    onRefresh = vm::refresh,
                    onSources = { mode = Mode.SOURCES },
                )
            }

            if (mode == Mode.PICKER) {
                RegionPicker(
                    state = state,
                    current = region,
                    focus = pickerFocus,
                    onPick = { r ->
                        regionName = r.name
                        currentId = state.playlists[r].orEmpty().firstOrNull()?.id
                        paused = false
                        mode = Mode.PLAY
                    },
                )
            }

            if (mode == Mode.QR && article != null) {
                QrOverlay(article = article, focus = closeFocus, onClose = { mode = Mode.BUTTONS })
            }
        }
    }
}

// ---- Player: one story at a time -------------------------------------------------------------

@Composable
private fun Player(
    state: NewsUiState,
    region: Region,
    playlist: List<Article>,
    index: Int,
    article: Article?,
    paused: Boolean,
    mode: Mode,
    progress: Float,
    thenRegion: Region?,
    rootFocus: FocusRequester,
    qrFocus: FocusRequester,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePause: () -> Unit,
    onOpenPicker: () -> Unit,
    onButtons: () -> Unit,
    onLeaveButtons: () -> Unit,
    onQr: () -> Unit,
    onRefresh: () -> Unit,
    onSources: () -> Unit,
) {
    val backdrop by animateColorAsState(
        lerp(regionColor(region), Color.Black, 0.35f),
        tween(700),
        label = "backdrop",
    )
    val buttonsOn = mode == Mode.BUTTONS

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    0f to Bg,
                    0.45f to Bg,
                    1f to backdrop,
                    start = Offset(0f, 0f),
                    end = Offset.Infinite,
                )
            )
            .focusRequester(rootFocus)
            .focusProperties { canFocus = mode == Mode.PLAY }
            .focusable()
            .onKeyEvent { e ->
                if (mode != Mode.PLAY) return@onKeyEvent false
                val down = e.type == KeyEventType.KeyDown
                when (e.key) {
                    Key.DirectionLeft, Key.MediaPrevious, Key.MediaRewind -> {
                        if (down) onPrev()
                        true
                    }
                    Key.DirectionRight, Key.MediaNext, Key.MediaFastForward -> {
                        if (down) onNext()
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause -> {
                        if (down) onTogglePause()
                        true
                    }
                    Key.DirectionUp -> {
                        if (down) onOpenPicker()
                        true
                    }
                    Key.DirectionDown, Key.Menu -> {
                        if (down) onButtons()
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(Modifier.fillMaxSize()) {
            TopBar(state = state, region = region)

            Column(
                Modifier
                    .weight(1f)
                    .padding(start = Side, end = Side, top = 8.dp)
                    .widthIn(max = 700.dp)
            ) {
                if (article == null) {
                    Text(
                        when {
                            state.rows.isEmpty() -> "All feeds are switched off. Press ▼ and open Sources."
                            state.refreshing || !state.loadedCache -> "Loading news…"
                            playlist.isEmpty() -> "No stories in ${region.label} right now. Press ▲ to choose another region."
                            else -> "Loading…"
                        },
                        color = Muted,
                        fontSize = 18.sp,
                        modifier = Modifier.padding(top = 40.dp, bottom = 24.dp),
                    )
                } else {
                    AnimatedContent(
                        targetState = article,
                        contentKey = { it.id },
                        transitionSpec = {
                            (fadeIn(tween(450)) + slideInHorizontally(tween(450)) { it / 25 }) togetherWith
                                fadeOut(tween(200))
                        },
                        label = "story",
                    ) { a ->
                        Story(
                            a = a,
                            region = state.regionOf[a.sourceId] ?: region,
                            position = "${index + 1} OF ${playlist.size}",
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.onPreviewKeyEvent { e ->
                        if (!buttonsOn) return@onPreviewKeyEvent false
                        when (e.key) {
                            Key.DirectionUp -> {
                                if (e.type == KeyEventType.KeyDown) onLeaveButtons()
                                true
                            }
                            Key.DirectionDown -> true
                            else -> false
                        }
                    },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlayerButton("▣  QR", buttonsOn, onQr, Modifier.focusRequester(qrFocus))
                    PlayerButton(if (paused) "▶  Play" else "❚❚  Pause", buttonsOn, onTogglePause)
                    PlayerButton("Next  ›", buttonsOn, onNext)
                    Spacer(Modifier.width(18.dp))
                    PlayerButton("⟳  Refresh", buttonsOn, onRefresh)
                    PlayerButton("⚙  Sources", buttonsOn, onSources)
                }
            }

            // Progress and key hints
            Row(
                Modifier.padding(start = Side, end = Side, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(3.dp)
                        .background(Color(0x33FFFFFF), RoundedCornerShape(2.dp))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(White, RoundedCornerShape(2.dp))
                    )
                }
                Text(
                    when {
                        buttonsOn -> "◀ ▶ Choose · OK Select · ▲ Back to story"
                        paused -> "❚❚ Paused · OK Play · ▲ Regions · ◀ ▶ Previous / Next · ▼ QR & more"
                        else -> "▲ Regions · ◀ ▶ Previous / Next · OK Pause · ▼ QR & more"
                    },
                    color = Muted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }

            UpNext(
                region = region,
                upcoming = if (playlist.isEmpty()) emptyList() else playlist.drop(index + 1).take(3),
                thenRegion = thenRegion,
            )
        }
    }
}

@Composable
private fun TopBar(state: NewsUiState, region: Region) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Side, end = Side, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("News", color = Red, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Text(" Feeds", color = White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.width(22.dp))
        Region.entries.forEach { r ->
            val active = r == region
            val hasStories = state.playlists[r].orEmpty().isNotEmpty()
            Text(
                r.label,
                color = when {
                    active -> Color(0xFF111111)
                    hasStories -> Color(0xFFBBBBBB)
                    else -> Color(0xFF555555)
                },
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .background(if (active) White else Color.Transparent, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            when {
                state.refreshing -> "Updating…"
                state.lastRefresh == 0L -> ""
                state.rows.any { it.error != null } -> "Some feeds offline · ${clockTime(state.lastRefresh)}"
                else -> "Updated ${clockTime(state.lastRefresh)}"
            },
            color = Dim,
            fontSize = 9.sp,
            modifier = Modifier.padding(end = 14.dp),
        )
        Text(
            SimpleDateFormat("EEE d MMM  ·  h:mm a", Locale.ENGLISH).format(now),
            color = White,
            fontSize = 12.sp,
        )
    }
}

@Composable
private fun Story(a: Article, region: Region, position: String) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                region.label.uppercase(Locale.ENGLISH),
                color = White,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.15.em,
                modifier = Modifier
                    .background(regionColor(region), RoundedCornerShape(2.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            )
            Text(
                "${a.sourceName.uppercase(Locale.ENGLISH)}  ·  ${timeAgo(a.published).uppercase(Locale.ENGLISH)}  ·  $position",
                color = tint(region),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.15.em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            a.title,
            color = White,
            fontSize = 36.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (a.summary.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                a.summary,
                color = Light,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PlayerButton(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier.focusProperties { canFocus = enabled },
        shape = ButtonDefaults.shape(RoundedCornerShape(5.dp)),
        colors = ButtonDefaults.colors(
            containerColor = Color(0x26FFFFFF),
            contentColor = Light,
            focusedContainerColor = White,
            focusedContentColor = Color.Black,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1.06f),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp),
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun UpNext(region: Region, upcoming: List<Article>, thenRegion: Region?) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0x8C000000))
            .padding(horizontal = Side, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            if (region == Region.ALL) "UP NEXT" else "UP NEXT\nIN ${region.label.uppercase(Locale.ENGLISH)}",
            color = tint(region),
            fontSize = 9.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.18.em,
            modifier = Modifier.width(92.dp),
        )
        if (upcoming.isEmpty()) {
            Text("Last story in ${region.label}", color = Dim, fontSize = 11.sp, modifier = Modifier.weight(1f))
        } else {
            upcoming.forEach { a ->
                Column(Modifier.weight(1f)) {
                    Text(
                        "${a.sourceName} · ${timeAgo(a.published)}",
                        color = Color(0xFF9A9A9A),
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        a.title,
                        color = Light,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            repeat(3 - upcoming.size) { Spacer(Modifier.weight(1f)) }
        }
        Text(
            if (thenRegion != null) "Then: ${thenRegion.label} ›" else "Then: start again ›",
            color = Color(0xFFCCCCCC),
            fontSize = 10.sp,
            modifier = Modifier.padding(start = 6.dp),
        )
    }
}

// ---- Region picker (▲) ---------------------------------------------------------------------

@Composable
private fun RegionPicker(state: NewsUiState, current: Region, focus: FocusRequester, onPick: (Region) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color(0x40000000),
                    0.45f to Color(0xD9000000),
                    1f to Color(0xF0000000),
                )
            )
    ) {
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = Side, end = Side, bottom = 44.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Choose a region", color = White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    "◀ ▶ choose · OK play · BACK close",
                    color = Dim,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 14.dp, bottom = 3.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Region.entries.forEach { r ->
                    val list = state.playlists[r].orEmpty()
                    val feeds = if (r == Region.ALL) {
                        "Every feed, newest first"
                    } else {
                        Feeds.all.filter { it.id !in state.disabled && state.regionOf[it.id] == r }
                            .joinToString(" · ") { it.name }
                            .ifEmpty { "No feeds in this region" }
                    }
                    Card(
                        onClick = { onPick(r) },
                        modifier = Modifier
                            .weight(1f)
                            .height(180.dp)
                            .then(if (r == current) Modifier.focusRequester(focus) else Modifier),
                        shape = CardDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = CardDefaults.colors(
                            containerColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                        ),
                        border = CardDefaults.border(
                            focusedBorder = Border(BorderStroke(3.dp, White), shape = RoundedCornerShape(8.dp)),
                        ),
                        scale = CardDefaults.scale(focusedScale = 1.06f),
                    ) {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(listOf(regionColor(r), Color(0xFF1C1C1C))),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(14.dp)
                        ) {
                            Text(r.label, color = White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text(
                                feeds,
                                color = Color(0xFFDDDDDD),
                                fontSize = 9.sp,
                                lineHeight = 12.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Spacer(Modifier.weight(1f))
                            list.firstOrNull()?.let {
                                Text(
                                    it.title,
                                    color = Color(0xFFEEEEEE),
                                    fontSize = 10.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                "${list.size} stories" + if (r == current) " · now playing" else "",
                                color = White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                    }
                }
            }
            Text(
                "Which feed goes in which region is set in Sources (▼ then ⚙ Sources).",
                color = Dim,
                fontSize = 10.sp,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

// ---- QR pop-up (QR button) -------------------------------------------------------------------

@Composable
private fun QrOverlay(article: Article, focus: FocusRequester, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0x99000000)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .width(380.dp)
                .background(Color(0xFF1E1E1E), RoundedCornerShape(10.dp))
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "FULL STORY",
                color = Red,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.18.em,
            )
            Spacer(Modifier.height(12.dp))
            QrCode(article.link, Modifier.size(195.dp))
            Spacer(Modifier.height(12.dp))
            Text(
                "Scan with your phone to read the full story",
                color = White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(hostOf(article.link), color = Dim, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = onClose,
                modifier = Modifier.focusRequester(focus),
                shape = ButtonDefaults.shape(RoundedCornerShape(5.dp)),
                colors = ButtonDefaults.colors(
                    containerColor = Color(0x26FFFFFF),
                    contentColor = Light,
                    focusedContainerColor = White,
                    focusedContentColor = Color.Black,
                ),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 7.dp),
            ) {
                Text("Close", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ---- Sources: on/off and region per feed ---------------------------------------------------

@Composable
private fun SourcesScreen(
    state: NewsUiState,
    firstFocus: FocusRequester,
    onToggle: (String) -> Unit,
    onCycleRegion: (String, Boolean) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Side, end = Side, top = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("News", color = Red, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(" Feeds", color = White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text("  ·  Sources", color = Muted, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp))
        }
        Text(
            "OK switches a feed on or off · ◀ ▶ changes its region · BACK when done",
            color = Dim,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp, start = 6.dp),
        ) {
            items(Feeds.all, key = { it.id }) { src ->
                val on = src.id !in state.disabled
                val region = state.regionOf[src.id] ?: src.region
                val row = state.rows.find { it.source.id == src.id }
                val status = when {
                    !on -> "Switched off"
                    row == null -> ""
                    row.error != null && row.articles.isNotEmpty() ->
                        "Problem: ${row.error} · showing ${row.articles.size} saved stories"
                    row.error != null -> "Problem: ${row.error}"
                    row.articles.isEmpty() -> "Loading…"
                    else -> "${row.articles.size} stories · updated ${timeAgo(row.fetchedAt)}"
                }
                Card(
                    onClick = { onToggle(src.id) },
                    modifier = Modifier
                        .width(760.dp)
                        .then(if (src == Feeds.all.first()) Modifier.focusRequester(firstFocus) else Modifier)
                        .onPreviewKeyEvent { e ->
                            when (e.key) {
                                Key.DirectionLeft, Key.DirectionRight -> {
                                    if (e.type == KeyEventType.KeyDown) {
                                        onCycleRegion(src.id, e.key == Key.DirectionRight)
                                    }
                                    true
                                }
                                else -> false
                            }
                        },
                    shape = CardDefaults.shape(RoundedCornerShape(5.dp)),
                    colors = CardDefaults.colors(containerColor = Color(0xFF242424), focusedContainerColor = Color(0xFF363636)),
                    border = CardDefaults.border(
                        focusedBorder = Border(BorderStroke(2.dp, White), shape = RoundedCornerShape(5.dp)),
                    ),
                    scale = CardDefaults.scale(focusedScale = 1.02f),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(end = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(7.dp)
                                .height(48.dp)
                                .background(
                                    if (on) regionColor(region) else Color(0xFF444444),
                                    RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp),
                                )
                        )
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(start = 14.dp, top = 7.dp, bottom = 7.dp)
                        ) {
                            Text(src.name, color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text(
                                status,
                                color = if (on && row?.error != null) Color(0xFFFF8A80) else Muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "◀  ${region.label}  ▶",
                            color = tint(region),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .width(150.dp)
                                .padding(end = 12.dp),
                        )
                        Text(
                            if (on) "ON" else "OFF",
                            color = if (on) Color(0xFF46D369) else Dim,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.1.em,
                        )
                    }
                }
            }
        }
    }
}

// ---- Helpers -----------------------------------------------------------------------------------

private fun timeAgo(millis: Long): String {
    if (millis <= 0L) return "never"
    val mins = (System.currentTimeMillis() - millis) / 60_000L
    return when {
        mins < 1 -> "just now"
        mins < 60 -> "$mins min ago"
        mins < 24 * 60 -> "${mins / 60} h ago"
        else -> "${mins / (24 * 60)} d ago"
    }
}

private fun clockTime(millis: Long): String =
    SimpleDateFormat("h:mm a", Locale.ENGLISH).format(millis)

private fun hostOf(link: String): String =
    runCatching { URI(link).host?.removePrefix("www.") }.getOrNull().orEmpty()

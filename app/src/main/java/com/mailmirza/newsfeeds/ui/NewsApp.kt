@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mailmirza.newsfeeds.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.request.ImageRequest
import com.mailmirza.newsfeeds.data.Article
import com.mailmirza.newsfeeds.data.Region
import com.mailmirza.newsfeeds.data.Regions
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

/** How long each story stays on screen before moving on. */
private const val STORY_MS = 12_000

internal enum class Mode { PLAY, BUTTONS, PICKER, QR, SOURCES, ADD_PHONE, SUGGESTED }

// ---- App -----------------------------------------------------------------------------------

@Composable
fun NewsApp(vm: NewsViewModel) {
    val state by vm.state.collectAsState()
    var regionId by rememberSaveable { mutableStateOf(Regions.ALL.id) }
    var currentId by rememberSaveable { mutableStateOf<String?>(null) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var mode by remember { mutableStateOf(Mode.PLAY) }

    val region = state.region(regionId) ?: Regions.ALL
    val playlist = state.playlists[region.id].orEmpty()
    val index = playlist.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    val article = playlist.getOrNull(index)

    /** The region that plays after this one runs out (ALL just starts again). */
    fun nextRegionAfter(r: Region): Region? {
        if (r.id == Regions.ALL.id) return null
        val list = state.regions
        if (list.isEmpty()) return null
        val i = list.indexOfFirst { it.id == r.id }
        return (1..list.size).map { list[(i + it + list.size) % list.size] }
            .firstOrNull { state.playlists[it.id].orEmpty().isNotEmpty() }
    }

    val goNext: () -> Unit = {
        if (index < playlist.lastIndex) {
            currentId = playlist[index + 1].id
        } else {
            val nr = nextRegionAfter(region)
            if (nr != null && nr.id != region.id) {
                regionId = nr.id
                currentId = state.playlists[nr.id].orEmpty().firstOrNull()?.id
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
    val storyKey = "${region.id}|${article?.id}"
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
    LaunchedEffect(mode) {
        delay(60)
        runCatching {
            when (mode) {
                Mode.PLAY -> rootFocus.requestFocus()
                Mode.BUTTONS -> qrFocus.requestFocus()
                Mode.PICKER -> pickerFocus.requestFocus()
                Mode.QR -> closeFocus.requestFocus()
                else -> Unit // settings screens focus themselves
            }
        }
    }
    BackHandler(enabled = mode != Mode.PLAY) {
        mode = when (mode) {
            Mode.QR -> Mode.BUTTONS
            Mode.ADD_PHONE, Mode.SUGGESTED -> Mode.SOURCES
            else -> Mode.PLAY
        }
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
            when (mode) {
                Mode.SOURCES -> SourcesScreen(
                    state = state,
                    vm = vm,
                    onAddFromPhone = { mode = Mode.ADD_PHONE },
                    onSuggested = { mode = Mode.SUGGESTED },
                )
                Mode.ADD_PHONE -> AddFromPhoneScreen(
                    state = state,
                    vm = vm,
                    onDone = { mode = Mode.SOURCES },
                    onSuggested = { mode = Mode.SUGGESTED },
                )
                Mode.SUGGESTED -> SuggestedScreen(state = state, vm = vm)
                else -> Player(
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
                    onRefresh = { vm.refresh() },
                    onSources = { mode = Mode.SOURCES },
                )
            }

            if (mode == Mode.PICKER) {
                RegionPicker(
                    state = state,
                    current = region,
                    focus = pickerFocus,
                    onPick = { r ->
                        regionId = r.id
                        currentId = state.playlists[r.id].orEmpty().firstOrNull()?.id
                        paused = false
                        mode = Mode.PLAY
                    },
                )
            }

            if (mode == Mode.QR && article != null) {
                QrOverlay(article = article, focus = closeFocus, onClose = { mode = Mode.BUTTONS })
            }

            // Toast, e.g. "Gulf News added to UAE from your phone"
            AnimatedVisibility(
                visible = state.toast != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = Side, bottom = 24.dp),
            ) {
                Text(
                    "✓  ${state.toast.orEmpty()}",
                    color = Color(0xFFC8F0D6),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .background(Color(0xFF1F3A28), RoundedCornerShape(6.dp))
                        .border(1.dp, Color(0xFF2F6B45), RoundedCornerShape(6.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                )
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
    val buttonsOn = mode == Mode.BUTTONS
    var photoShown by remember(article?.id) { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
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
        Backdrop(
            article = article,
            region = state.regionOfFeed(article?.sourceId.orEmpty()) ?: region,
            onPhoto = { photoShown = it },
        )

        Column(Modifier.fillMaxSize()) {
            TopBar(state = state, region = region)

            Column(
                Modifier
                    .weight(1f)
                    .padding(start = Side, end = Side, top = 12.dp)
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
                            region = state.regionOfFeed(a.sourceId) ?: region,
                            position = "${index + 1} OF ${playlist.size}",
                            narrow = photoShown && a.image != null,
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
                state = state,
                region = region,
                upcoming = if (playlist.isEmpty()) emptyList() else playlist.drop(index + 1).take(3),
                thenRegion = thenRegion,
            )
        }
    }
}

/**
 * The story's photo on the right, fading into the dark on the left, with a slow zoom.
 * Without a photo: the region colour with the publisher's name faintly behind.
 */
@Composable
private fun Backdrop(article: Article?, region: Region, onPhoto: (Boolean) -> Unit) {
    val base by animateColorAsState(
        lerp(regionColor(region), Color.Black, 0.35f),
        tween(700),
        label = "backdrop",
    )
    Box(Modifier.fillMaxSize()) {
        // Fallback layer (always drawn; the photo covers it when there is one)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        0f to Bg,
                        0.45f to Bg,
                        1f to base,
                        start = Offset(0f, 0f),
                        end = Offset.Infinite,
                    )
                )
        )
        if (article != null) {
            Text(
                watermark(article.sourceName),
                color = White.copy(alpha = 0.07f),
                fontSize = 92.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 128.dp, end = 38.dp),
            )
        }

        val url = article?.image
        if (article != null && url != null) {
            key(article.id) {
                val zoom = remember { Animatable(1f) }
                LaunchedEffect(Unit) {
                    zoom.animateTo(1.08f, tween(16_000, easing = LinearEasing))
                }
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .size(660.dp, 442.dp)
                        .clip(RoundedCornerShape(0.dp))
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(url)
                            .crossfade(600)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onState = { onPhoto(it is AsyncImagePainter.State.Success) },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoom.value
                                scaleY = zoom.value
                                transformOrigin = TransformOrigin(0.7f, 0.4f)
                            },
                    )
                }
            }
        }

        // Scrims: left fade, bottom fade, top shade (as in the wireframe)
        Box(
            Modifier
                .align(Alignment.TopStart)
                .size(675.dp, 442.dp)
                .background(
                    Brush.horizontalGradient(
                        0f to Bg,
                        0.3f to Bg,
                        0.55f to Bg.copy(alpha = 0.85f),
                        1f to Bg.copy(alpha = 0f),
                    )
                )
        )
        Box(
            Modifier
                .padding(top = 240.dp)
                .fillMaxWidth()
                .height(204.dp)
                .background(Brush.verticalGradient(listOf(Bg.copy(alpha = 0f), Bg)))
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(82.dp)
                .background(Brush.verticalGradient(listOf(Color(0xBF000000), Color(0x00000000))))
        )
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
        state.allRegions.forEach { r ->
            val active = r.id == region.id
            val hasStories = state.playlists[r.id].orEmpty().isNotEmpty()
            Text(
                r.label,
                color = when {
                    active -> Color(0xFF111111)
                    hasStories -> Color(0xFFBBBBBB)
                    else -> Color(0xFF555555)
                },
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                maxLines = 1,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .background(if (active) White else Color.Transparent, RoundedCornerShape(14.dp))
                    .padding(horizontal = 11.dp, vertical = 5.dp),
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
private fun Story(a: Article, region: Region, position: String, narrow: Boolean) {
    Column(Modifier.width(if (narrow) 495.dp else 615.dp)) {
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
                letterSpacing = 0.14.em,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            a.title,
            color = White,
            fontSize = 33.sp,
            lineHeight = 37.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        if (a.summary.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                a.summary,
                color = Light,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun PlayerButton(label: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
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

/** "Up next" footer, 20% taller than before, with photo thumbnails. */
@Composable
private fun UpNext(state: NewsUiState, region: Region, upcoming: List<Article>, thenRegion: Region?) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0x9E000000))
            .padding(horizontal = Side, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            if (region.id == Regions.ALL.id) "UP NEXT" else "UP NEXT\nIN ${region.label.uppercase(Locale.ENGLISH)}",
            color = tint(region),
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.18.em,
            modifier = Modifier.width(96.dp),
        )
        if (upcoming.isEmpty()) {
            Text("Last story in ${region.label}", color = Dim, fontSize = 12.sp, modifier = Modifier.weight(1f))
        } else {
            upcoming.forEach { a ->
                val r = state.regionOfFeed(a.sourceId) ?: region
                Row(
                    Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Thumb(a, r)
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${a.sourceName} · ${timeAgo(a.published)}",
                            color = Color(0xFFA8A8A8),
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            a.title,
                            color = Light,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
            }
            repeat(3 - upcoming.size) { Spacer(Modifier.weight(1f)) }
        }
        Text(
            if (thenRegion != null) "Then: ${thenRegion.label} ›" else "Then: start again ›",
            color = Color(0xFFCCCCCC),
            fontSize = 10.sp,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun Thumb(a: Article, region: Region) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier
            .size(86.dp, 49.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(regionColor(region), Color(0xFF1C1C1C))))
    ) {
        if (a.image != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(a.image).crossfade(300).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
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
                state.allRegions.forEach { r ->
                    val list = state.playlists[r.id].orEmpty()
                    val feeds = if (r.id == Regions.ALL.id) {
                        "Every feed, newest first"
                    } else {
                        state.feeds.filter { it.enabled && it.regionId == r.id }
                            .joinToString(" · ") { it.name }
                            .ifEmpty { "No feeds in this region" }
                    }
                    Card(
                        onClick = { onPick(r) },
                        modifier = Modifier
                            .weight(1f)
                            .height(180.dp)
                            .then(if (r.id == current.id) Modifier.focusRequester(focus) else Modifier),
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
                            Text(r.label, color = White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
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
                                "${list.size} stories" + if (r.id == current.id) " · now playing" else "",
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

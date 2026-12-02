@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mailmirza.newsfeeds.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

// ---- Palette (same as myJLT) -------------------------------------------------------------

private val Bg = Color(0xFF141414)
private val Red = Color(0xFFE50914)
private val Green = Color(0xFF46D369)
private val White = Color.White
private val Muted = Color(0xFFB3B3B3)
private val Dim = Color(0xFF808080)
private val Light = Color(0xFFE5E5E5)
private val CardGrey = Color(0xFF2A2A2A)
private val TileEnd = Color(0xFF181818)

private const val LATEST_ROW = "latest"
private const val TOP_N = 10

private val TileW = 190.dp
private val TileH = 118.dp
private val Side = 40.dp
private val RowsTop = 300.dp

private fun sourceColor(sourceId: String) = Color(Feeds.colorOf(sourceId))
private fun cardKey(rowKey: String, a: Article) = "$rowKey|${a.id}"

private data class Detail(val list: List<Article>, val index: Int, val rowKey: String)

private data class RowSpec(
    val key: String,
    val title: String,
    val subtitle: String,
    val articles: List<Article>,
    val ranked: Boolean,
    val emptyText: String,
)

// ---- App -------------------------------------------------------------------------------

@Composable
fun NewsApp(vm: NewsViewModel) {
    val state by vm.state.collectAsState()
    var detail by remember { mutableStateOf<Detail?>(null) }
    var showSources by remember { mutableStateOf(false) }
    var hero by remember { mutableStateOf<Article?>(null) }
    var focusKey by remember { mutableStateOf<String?>(null) }
    var focusTick by remember { mutableIntStateOf(0) }
    val holder = rememberSaveableStateHolder()

    fun closeDetail(d: Detail) {
        detail = null
        focusKey = cardKey(d.rowKey, d.list[d.index])
        focusTick++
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
            if (showSources) {
                BackHandler {
                    showSources = false
                    focusTick++
                }
                SourcesScreen(state = state, onToggle = vm::toggleSource)
            } else {
                holder.SaveableStateProvider("home") {
                    HomeScreen(
                        state = state,
                        hero = hero,
                        onHero = { hero = it },
                        focusKey = focusKey,
                        focusTick = focusTick,
                        onFocusKey = { focusKey = it },
                        requestFocusOn = { key ->
                            focusKey = key
                            focusTick++
                        },
                        onOpen = { list, i, rowKey -> detail = Detail(list, i, rowKey) },
                        onRefresh = vm::refresh,
                        onSources = { showSources = true },
                    )
                }
            }

            detail?.let { d ->
                BackHandler { closeDetail(d) }
                DetailOverlay(
                    d = d,
                    onIndex = { i ->
                        detail = d.copy(index = i)
                        hero = d.list[i]
                    },
                    onClose = { closeDetail(d) },
                )
            }
        }
    }
}

// ---- Home: hero on top that follows focus, rows of tiles below ----------------------------

@Composable
private fun HomeScreen(
    state: NewsUiState,
    hero: Article?,
    onHero: (Article) -> Unit,
    focusKey: String?,
    focusTick: Int,
    onFocusKey: (String) -> Unit,
    requestFocusOn: (String) -> Unit,
    onOpen: (List<Article>, Int, String) -> Unit,
    onRefresh: () -> Unit,
    onSources: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val columnState = rememberLazyListState()
    val rowStates = remember { mutableMapOf<String, LazyListState>() }
    fun rowState(key: String) = rowStates.getOrPut(key) { LazyListState() }
    val focusRequester = remember { FocusRequester() }

    val rows = buildRows(state)

    // Hero swaps a moment after focus settles, so fast scrolling doesn't flicker (as in myJLT).
    var pendingHero by remember { mutableStateOf<Article?>(null) }
    LaunchedEffect(pendingHero) {
        val p = pendingHero ?: return@LaunchedEffect
        if (hero != null) delay(220)
        onHero(p)
    }

    // First launch: show and focus the newest story.
    var initialFocusDone by rememberSaveable { mutableStateOf(false) }
    val first = state.latest.firstOrNull()
    LaunchedEffect(first?.id) {
        if (first != null) {
            if (hero == null) onHero(first)
            if (!initialFocusDone) {
                initialFocusDone = true
                requestFocusOn(cardKey(LATEST_ROW, first))
            }
        }
    }

    // Put focus back on a card (first launch, after the story view or the Sources screen).
    LaunchedEffect(focusTick) {
        val key = focusKey ?: return@LaunchedEffect
        val r = rows.indexOfFirst { row -> row.articles.any { cardKey(row.key, it) == key } }
        if (r < 0) return@LaunchedEffect
        val i = rows[r].articles.indexOfFirst { cardKey(rows[r].key, it) == key }
        columnState.scrollToItem(r)
        rowState(rows[r].key).scrollToItem(maxOf(0, i - 1))
        delay(80)
        runCatching { focusRequester.requestFocus() }
    }

    Box(Modifier.fillMaxSize()) {
        HeroBackdrop(hero)

        HeroInfo(
            hero = hero,
            fallback = when {
                state.rows.isEmpty() -> "All feeds are switched off. Open Sources to turn some on."
                state.refreshing || !state.loadedCache -> "Loading news…"
                else -> "Couldn't load any feeds. Check the TV's internet connection, then press Refresh."
            },
            modifier = Modifier
                .padding(start = Side, top = 80.dp)
                .width(520.dp),
        )

        LazyColumn(
            state = columnState,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = RowsTop),
            contentPadding = PaddingValues(bottom = 280.dp),
        ) {
            itemsIndexed(rows, key = { _, r -> r.key }) { rowIndex, row ->
                NewsRow(
                    row = row,
                    listState = rowState(row.key),
                    focusKey = focusKey,
                    focusRequester = focusRequester,
                    onCardFocused = { article ->
                        onFocusKey(cardKey(row.key, article))
                        pendingHero = article
                        if (columnState.firstVisibleItemIndex != rowIndex ||
                            columnState.firstVisibleItemScrollOffset != 0
                        ) {
                            scope.launch { columnState.animateScrollToItem(rowIndex) }
                        }
                    },
                    onOpen = { i -> onOpen(row.articles, i, row.key) },
                )
            }
        }

        TopBar(
            state = state,
            onRefresh = onRefresh,
            onSources = onSources,
            onTopFocused = { scope.launch { columnState.animateScrollToItem(0) } },
        )
    }
}

private fun buildRows(state: NewsUiState): List<RowSpec> {
    val out = mutableListOf<RowSpec>()
    if (state.latest.isNotEmpty()) {
        out += RowSpec(
            key = LATEST_ROW,
            title = "Top $TOP_N latest",
            subtitle = "Newest across all your feeds",
            articles = state.latest.take(TOP_N),
            ranked = true,
            emptyText = "",
        )
    }
    for (r in state.rows) {
        val subtitle = when {
            r.error != null && r.articles.isNotEmpty() -> "Couldn't refresh (${r.error}) · showing saved stories"
            r.error != null -> ""
            r.articles.isEmpty() -> ""
            else -> "${r.articles.size} stories · updated ${timeAgo(r.fetchedAt)}"
        }
        out += RowSpec(
            key = r.source.id,
            title = r.source.name,
            subtitle = subtitle,
            articles = r.articles,
            ranked = false,
            emptyText = if (r.error != null) "Couldn't load this feed (${r.error})" else "Loading…",
        )
    }
    return out
}

// ---- Top bar ------------------------------------------------------------------------------

@Composable
private fun TopBar(
    state: NewsUiState,
    onRefresh: () -> Unit,
    onSources: () -> Unit,
    onTopFocused: () -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    val anyError = state.rows.any { it.error != null }
    val status = when {
        state.refreshing -> "Updating…"
        state.lastRefresh == 0L -> "Offline"
        anyError -> "Partly offline · saved ${clockTime(state.lastRefresh)}"
        else -> "Updated ${clockTime(state.lastRefresh)}"
    }

    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = Side, end = Side, top = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("News", color = Red, fontSize = 26.sp, fontWeight = FontWeight.Bold, style = shadowStyle(8f))
        Text(" Feeds", color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold, style = shadowStyle(8f))
        Spacer(Modifier.weight(1f))
        Text(status, color = Dim, fontSize = 10.sp, modifier = Modifier.padding(end = 14.dp))
        Pill("⟳  Refresh", onClick = onRefresh, onFocused = onTopFocused)
        Spacer(Modifier.width(8.dp))
        Pill("Sources", onClick = onSources, onFocused = onTopFocused)
        Text(
            SimpleDateFormat("EEE d MMM  ·  h:mm a", Locale.ENGLISH).format(now),
            color = White,
            fontSize = 13.sp,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@Composable
private fun Pill(label: String, onClick: () -> Unit, onFocused: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.onFocusChanged { if (it.isFocused || it.hasFocus) onFocused() },
        shape = ButtonDefaults.shape(RoundedCornerShape(3.dp)),
        colors = ButtonDefaults.colors(
            containerColor = Color(0x33FFFFFF),
            contentColor = White,
            focusedContainerColor = White,
            focusedContentColor = Color.Black,
        ),
        scale = ButtonDefaults.scale(focusedScale = 1f),
        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

// ---- Hero ---------------------------------------------------------------------------------

@Composable
private fun HeroBackdrop(hero: Article?) {
    val target = hero?.let { sourceColor(it.sourceId) } ?: Color(0xFF3A3A6A)
    val accent by animateColorAsState(target, tween(600), label = "heroColor")

    Box(Modifier.fillMaxSize()) {
        // Source-coloured "art" on the right, faded into the background like myJLT's news hero.
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .size(750.dp, 400.dp)
                .background(Brush.linearGradient(listOf(Bg, accent, Color.Black)))
        )
        if (hero != null) {
            Text(
                watermark(hero.sourceName),
                color = White.copy(alpha = 0.07f),
                fontSize = 96.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 120.dp, end = 50.dp),
            )
        }
        Box(
            Modifier
                .align(Alignment.TopStart)
                .size(675.dp, 400.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Bg, Bg, Color(0xD9141414), Color(0x66141414), Color(0x00141414))
                    )
                )
        )
        Box(
            Modifier
                .padding(top = 220.dp)
                .fillMaxWidth()
                .height(190.dp)
                .background(Brush.verticalGradient(listOf(Color(0x00141414), Color(0xB3141414), Bg)))
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(85.dp)
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color(0x00000000))))
        )
    }
}

@Composable
private fun HeroInfo(hero: Article?, fallback: String, modifier: Modifier) {
    AnimatedContent(
        targetState = hero,
        contentKey = { it?.id },
        transitionSpec = {
            (fadeIn(tween(380)) + slideInVertically(tween(380)) { it / 20 }) togetherWith fadeOut(tween(150))
        },
        modifier = modifier,
        label = "hero",
    ) { a ->
        if (a == null) {
            Text(fallback, color = Muted, fontSize = 18.sp, modifier = Modifier.padding(top = 40.dp))
            return@AnimatedContent
        }
        Column {
            Text(
                "NEWS  ·  ${a.sourceName.uppercase(Locale.ENGLISH)}",
                color = White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.25.em,
            )
            Spacer(Modifier.height(7.dp))
            Text(
                a.title,
                color = White,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = shadowStyle(12f),
            )
            Spacer(Modifier.height(11.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(timeAgo(a.published), color = Green, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(
                    dateLabel(a.published),
                    color = White,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(start = 11.dp),
                )
                Text(
                    a.sourceName,
                    color = White,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(start = 11.dp)
                        .border(1.dp, Color(0x99FFFFFF), RoundedCornerShape(2.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.height(11.dp))
            Text(
                a.summary.ifEmpty { "This feed gives no description for this story." },
                color = Light,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                style = shadowStyle(6f),
            )
            Spacer(Modifier.height(7.dp))
            Text("Press OK for the QR code to the full story", color = Muted, fontSize = 11.sp)
        }
    }
}

// ---- Rows and tiles -----------------------------------------------------------------------

@Composable
private fun NewsRow(
    row: RowSpec,
    listState: LazyListState,
    focusKey: String?,
    focusRequester: FocusRequester,
    onCardFocused: (Article) -> Unit,
    onOpen: (Int) -> Unit,
) {
    Column {
        Row(
            Modifier.padding(start = Side, top = 5.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(row.title, color = Light, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            if (row.subtitle.isNotEmpty()) {
                Text(
                    row.subtitle,
                    color = Dim,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(start = 9.dp, bottom = 1.dp),
                )
            }
        }
        if (row.articles.isEmpty()) {
            Box(
                Modifier
                    .padding(start = Side, top = 13.dp, bottom = 17.dp)
                    .size(310.dp, 100.dp)
                    .background(CardGrey, RoundedCornerShape(4.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    row.emptyText,
                    color = Muted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 15.dp),
                )
            }
        } else {
            LazyRow(
                state = listState,
                contentPadding = PaddingValues(start = Side, end = Side, top = 13.dp, bottom = 17.dp),
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                itemsIndexed(row.articles, key = { _, a -> a.id }) { index, article ->
                    val isTarget = cardKey(row.key, article) == focusKey
                    NewsTile(
                        article = article,
                        rank = if (row.ranked) index + 1 else null,
                        modifier = if (isTarget) Modifier.focusRequester(focusRequester) else Modifier,
                        onFocused = { onCardFocused(article) },
                        onClick = { onOpen(index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewsTile(
    article: Article,
    rank: Int?,
    modifier: Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val numW: Dp = when {
        rank == null -> 0.dp
        rank < 10 -> 75.dp
        else -> 120.dp
    }
    Box(
        Modifier
            .zIndex(if (focused) 1f else 0f)
            .width(numW + TileW)
            .height(TileH)
    ) {
        if (rank != null) {
            RankNumber(
                rank.toString(),
                Modifier
                    .align(Alignment.BottomStart)
                    .width(numW + 20.dp)
                    .fillMaxHeight(),
            )
        }
        Card(
            onClick = onClick,
            modifier = modifier
                .align(Alignment.CenterEnd)
                .size(TileW, TileH)
                .onFocusChanged {
                    val f = it.isFocused || it.hasFocus
                    if (f != focused) {
                        focused = f
                        if (f) onFocused()
                    }
                },
            shape = CardDefaults.shape(RoundedCornerShape(4.dp)),
            colors = CardDefaults.colors(
                containerColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
            ),
            border = CardDefaults.border(
                focusedBorder = Border(
                    border = BorderStroke(2.dp, White),
                    shape = RoundedCornerShape(4.dp),
                ),
            ),
            scale = CardDefaults.scale(focusedScale = 1.09f),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(listOf(sourceColor(article.sourceId), TileEnd)),
                        RoundedCornerShape(4.dp),
                    )
                    .padding(start = 11.dp, end = 11.dp, top = 10.dp, bottom = 9.dp)
            ) {
                Text(
                    article.sourceName.uppercase(Locale.ENGLISH),
                    color = White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.15.em,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.TopStart),
                )
                Text(
                    article.title,
                    color = White,
                    fontSize = 12.5.sp,
                    lineHeight = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 18.dp),
                )
                Text(
                    timeAgo(article.published),
                    color = Color(0xFFCCCCCC),
                    fontSize = 9.sp,
                    modifier = Modifier.align(Alignment.BottomStart),
                )
            }
        }
    }
}

/** Netflix "Top 10" style outlined numeral (same drawing as myJLT's RankView). */
@Composable
private fun RankNumber(n: String, modifier: Modifier) {
    val fill = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            color = Bg.toArgb()
        }
    }
    val stroke = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            style = Paint.Style.STROKE
            color = 0xFF8C8C8C.toInt()
        }
    }
    Canvas(modifier) {
        val textSize = 135.sp.toPx()
        fill.textSize = textSize
        stroke.textSize = textSize
        stroke.strokeWidth = textSize / 40f
        val y = size.height + textSize * 0.12f
        drawIntoCanvas { c ->
            c.nativeCanvas.drawText(n, 0f, y, fill)
            c.nativeCanvas.drawText(n, 0f, y, stroke)
        }
    }
}

// ---- Story detail (OK): QR code to the full article ---------------------------------------

@Composable
private fun DetailOverlay(d: Detail, onIndex: (Int) -> Unit, onClose: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(30)
        runCatching { focusRequester.requestFocus() }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xF0101010))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { e ->
                val down = e.type == KeyEventType.KeyDown
                when (e.key) {
                    Key.DirectionLeft -> {
                        if (down && d.index > 0) onIndex(d.index - 1)
                        true
                    }
                    Key.DirectionRight -> {
                        if (down && d.index < d.list.lastIndex) onIndex(d.index + 1)
                        true
                    }
                    Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
                        if (down) onClose()
                        true
                    }
                    Key.DirectionUp, Key.DirectionDown -> true
                    else -> false // BACK is handled by BackHandler
                }
            }
    ) {
        AnimatedContent(
            targetState = d.index,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
            label = "detail",
        ) { index ->
            val a = d.list[index]
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(start = 55.dp, end = 70.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    Modifier
                        .weight(1f)
                        .padding(end = 40.dp)
                ) {
                    Text(
                        "NEWS  ·  ${a.sourceName.uppercase(Locale.ENGLISH)}",
                        color = Red,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.25.em,
                    )
                    Text(
                        a.title,
                        color = White,
                        fontSize = 25.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 8.dp, bottom = 11.dp),
                    )
                    Text(timeAgo(a.published), color = Green, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${dateLabel(a.published)}   ·   Source: ${a.sourceName}",
                        color = White,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(top = 5.dp),
                    )
                    if (a.summary.isNotEmpty()) {
                        Text(
                            a.summary,
                            color = Color(0xFFD0D0D0),
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 9.dp),
                        )
                    }
                    Text(
                        "◀ ▶  previous / next story   ·   BACK to return   ·   ${index + 1} of ${d.list.size}",
                        color = Dim,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(top = 20.dp),
                    )
                }
                Column(
                    Modifier
                        .background(White, RoundedCornerShape(8.dp))
                        .padding(start = 15.dp, end = 15.dp, top = 15.dp, bottom = 13.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    QrCode(a.link, Modifier.size(190.dp))
                    Text(
                        "Scan to open on your phone",
                        color = Color(0xFF111111),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 9.dp),
                    )
                }
            }
        }
    }
}

// ---- Sources: switch feeds on and off -------------------------------------------------------

@Composable
private fun SourcesScreen(state: NewsUiState, onToggle: (String) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50)
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Side, end = Side, top = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("News", color = Red, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(" Feeds", color = White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text(
                "  ·  Sources",
                color = Muted,
                fontSize = 20.sp,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        Text(
            "Press OK to switch a feed on or off. Press BACK when you're done.",
            color = Dim,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
        )
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp, start = 6.dp),
        ) {
            items(Feeds.all, key = { it.id }) { src ->
                val on = src.id !in state.disabled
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
                        .width(700.dp)
                        .then(if (src == Feeds.all.first()) Modifier.focusRequester(focusRequester) else Modifier),
                    shape = CardDefaults.shape(RoundedCornerShape(4.dp)),
                    colors = CardDefaults.colors(containerColor = CardGrey, focusedContainerColor = Color(0xFF3A3A3A)),
                    border = CardDefaults.border(
                        focusedBorder = Border(BorderStroke(2.dp, White), shape = RoundedCornerShape(4.dp)),
                    ),
                    scale = CardDefaults.scale(focusedScale = 1.02f),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(end = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(8.dp)
                                .height(52.dp)
                                .background(
                                    if (on) Color(src.color) else Color(0xFF444444),
                                    RoundedCornerShape(topStart = 4.dp, bottomStart = 4.dp),
                                )
                        )
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(start = 14.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            Text(src.name, color = White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(
                                status,
                                color = if (on && row?.error != null) Color(0xFFFF8A80) else Muted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            if (on) "ON" else "OFF",
                            color = if (on) Green else Dim,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.1.em,
                        )
                    }
                }
            }
        }
    }
}

// ---- Helpers ----------------------------------------------------------------------------------

private fun shadowStyle(blur: Float) =
    TextStyle(shadow = Shadow(color = Color(0xAA000000), offset = Offset(0f, 3f), blurRadius = blur))

private fun timeAgo(millis: Long): String {
    if (millis <= 0L) return "never"
    val mins = (System.currentTimeMillis() - millis) / 60_000L
    return when {
        mins < 1 -> "Just now"
        mins < 60 -> "$mins min ago"
        mins < 24 * 60 -> "${mins / 60} h ago"
        else -> "${mins / (24 * 60)} d ago"
    }
}

private fun dateLabel(millis: Long): String =
    SimpleDateFormat("EEE d MMM  ·  h:mm a", Locale.ENGLISH).format(millis)

private fun clockTime(millis: Long): String =
    SimpleDateFormat("h:mm a", Locale.ENGLISH).format(millis)

/** Short publisher name for the faint backdrop watermark, e.g. "Global News · World" -> "GLOBAL NEWS". */
private fun watermark(sourceName: String): String =
    sourceName.substringBefore(" · ").uppercase(Locale.ENGLISH)

@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mailmirza.newsfeeds.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import androidx.tv.material3.darkColorScheme
import com.mailmirza.newsfeeds.data.Article
import com.mailmirza.newsfeeds.data.Feeds
import kotlinx.coroutines.delay
import java.net.URI

// ---- Look and feel -------------------------------------------------------------------

private val Background = Color(0xFF0F131A)
private val CardColor = Color(0xFF1B2130)
private val CardFocused = Color(0xFF283350)
private val Accent = Color(0xFFF5A524)
private val TextMain = Color(0xFFF2F4F8)
private val TextMuted = Color(0xFFB4BDCC)
private val ErrorColor = Color(0xFFFF8A80)

private const val LATEST_ROW = "latest"

private sealed interface Screen {
    data object Home : Screen
    data class Story(val list: List<Article>, val index: Int, val rowKey: String) : Screen
    data object Sources : Screen
}

@Composable
fun NewsApp(vm: NewsViewModel) {
    val state by vm.state.collectAsState()
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    var restoreKey by rememberSaveable { mutableStateOf<String?>(null) }
    val holder = rememberSaveableStateHolder()

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            onPrimary = Color.Black,
            background = Background,
            surface = CardColor,
            onSurface = TextMain,
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Background)
        ) {
            when (val s = screen) {
                Screen.Home -> holder.SaveableStateProvider("home") {
                    HomeScreen(
                        state = state,
                        restoreKey = restoreKey,
                        onOpen = { list, index, rowKey ->
                            restoreKey = cardKey(rowKey, list[index])
                            screen = Screen.Story(list, index, rowKey)
                        },
                        onRefresh = vm::refresh,
                        onSources = { screen = Screen.Sources },
                    )
                }

                is Screen.Story -> {
                    BackHandler { screen = Screen.Home }
                    StoryScreen(
                        story = s,
                        onIndex = { i ->
                            restoreKey = cardKey(s.rowKey, s.list[i])
                            screen = s.copy(index = i)
                        },
                        onBack = { screen = Screen.Home },
                    )
                }

                Screen.Sources -> {
                    BackHandler { screen = Screen.Home }
                    SourcesScreen(state = state, onToggle = vm::toggleSource)
                }
            }
        }
    }
}

private fun cardKey(rowKey: String, a: Article) = "$rowKey|${a.id}"

// ---- Home: one row of headline cards per feed -----------------------------------------

@Composable
private fun HomeScreen(
    state: NewsUiState,
    restoreKey: String?,
    onOpen: (List<Article>, Int, String) -> Unit,
    onRefresh: () -> Unit,
    onSources: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    var initialFocusDone by rememberSaveable { mutableStateOf(false) }
    val firstKey = state.latest.firstOrNull()?.let { cardKey(LATEST_ROW, it) }
    val targetKey = restoreKey ?: if (!initialFocusDone) firstKey else null

    LaunchedEffect(targetKey) {
        if (targetKey != null) {
            delay(100)
            if (runCatching { focusRequester.requestFocus() }.isSuccess) initialFocusDone = true
        }
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 28.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "header") {
            Header(state, onRefresh, onSources)
        }

        if (state.rows.all { it.articles.isEmpty() }) {
            item(key = "empty") {
                val msg = when {
                    state.rows.isEmpty() -> "All feeds are switched off. Open Sources to turn some on."
                    state.refreshing || !state.loadedCache -> "Loading news…"
                    else -> "Couldn't load any feeds. Check the TV's internet connection, then press Refresh."
                }
                Text(
                    msg,
                    color = TextMuted,
                    fontSize = 20.sp,
                    modifier = Modifier.padding(horizontal = 48.dp, vertical = 24.dp),
                )
            }
        }

        if (state.latest.isNotEmpty()) {
            item(key = LATEST_ROW) {
                NewsRow(
                    title = "Latest",
                    rowKey = LATEST_ROW,
                    articles = state.latest,
                    error = null,
                    targetKey = targetKey,
                    focusRequester = focusRequester,
                    onOpen = onOpen,
                )
            }
        }

        items(state.rows, key = { it.source.id }) { row ->
            NewsRow(
                title = row.source.name,
                rowKey = row.source.id,
                articles = row.articles,
                error = row.error,
                targetKey = targetKey,
                focusRequester = focusRequester,
                onOpen = onOpen,
            )
        }
    }
}

@Composable
private fun Header(state: NewsUiState, onRefresh: () -> Unit, onSources: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "News Feeds",
            color = TextMain,
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.weight(1f))
        Text(
            if (state.refreshing) "Updating…" else "Updated ${timeAgo(state.lastRefresh)}",
            color = TextMuted,
            fontSize = 16.sp,
        )
        Spacer(Modifier.width(20.dp))
        Button(onClick = onRefresh) { Text("Refresh") }
        Spacer(Modifier.width(12.dp))
        Button(onClick = onSources) { Text("Sources") }
    }
}

@Composable
private fun NewsRow(
    title: String,
    rowKey: String,
    articles: List<Article>,
    error: String?,
    targetKey: String?,
    focusRequester: FocusRequester,
    onOpen: (List<Article>, Int, String) -> Unit,
) {
    Column {
        Text(
            title,
            color = TextMain,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 48.dp, bottom = 4.dp),
        )
        if (articles.isEmpty()) {
            Text(
                if (error != null) "Couldn't load this feed ($error)" else "Loading…",
                color = if (error != null) ErrorColor else TextMuted,
                fontSize = 15.sp,
                modifier = Modifier.padding(start = 48.dp, top = 6.dp, bottom = 6.dp),
            )
        } else {
            LazyRow(
                state = rememberLazyListState(),
                contentPadding = PaddingValues(horizontal = 48.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                itemsIndexed(articles, key = { _, a -> a.id }) { index, article ->
                    val isTarget = cardKey(rowKey, article) == targetKey
                    NewsCard(
                        article = article,
                        modifier = if (isTarget) Modifier.focusRequester(focusRequester) else Modifier,
                        onClick = { onOpen(articles, index, rowKey) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewsCard(article: Article, modifier: Modifier, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = modifier
            .width(360.dp)
            .height(214.dp),
        colors = CardDefaults.colors(
            containerColor = CardColor,
            focusedContainerColor = CardFocused,
        ),
        border = CardDefaults.border(
            focusedBorder = Border(border = BorderStroke(2.dp, Accent)),
        ),
        scale = CardDefaults.scale(focusedScale = 1.05f),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            Text(
                "${article.sourceName} · ${timeAgo(article.published)}",
                color = Accent,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                article.title,
                color = TextMain,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                article.summary,
                color = TextMuted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ---- Story: headline, short description, QR code to the full article -----------------

@Composable
private fun StoryScreen(story: Screen.Story, onIndex: (Int) -> Unit, onBack: () -> Unit) {
    val article = story.list[story.index]
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(50)
        runCatching { focusRequester.requestFocus() }
    }

    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 64.dp, vertical = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "${article.sourceName} · ${timeAgo(article.published)}",
                color = Accent,
                fontSize = 18.sp,
            )
            Spacer(Modifier.height(14.dp))
            Text(
                article.title,
                color = TextMain,
                fontSize = 32.sp,
                lineHeight = 40.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(20.dp))
            Text(
                article.summary.ifEmpty { "This feed gives no description. Scan the code for the full story." },
                color = TextMuted,
                fontSize = 20.sp,
                lineHeight = 30.sp,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(32.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(onClick = onBack) { Text("Back") }
                Button(onClick = { if (story.index > 0) onIndex(story.index - 1) }) { Text("Previous") }
                Button(
                    onClick = { if (story.index < story.list.lastIndex) onIndex(story.index + 1) },
                    modifier = Modifier.focusRequester(focusRequester),
                ) { Text("Next story") }
                Text(
                    "${story.index + 1} of ${story.list.size}",
                    color = TextMuted,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            QrCode(article.link, Modifier.size(260.dp))
            Spacer(Modifier.height(14.dp))
            Text("Scan to read the full story", color = TextMain, fontSize = 17.sp)
            Text(hostOf(article.link), color = TextMuted, fontSize = 13.sp)
        }
    }
}

// ---- Sources: switch feeds on and off -------------------------------------------------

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
            .padding(horizontal = 64.dp, vertical = 36.dp)
    ) {
        Text("Sources", color = TextMain, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            "Press OK to switch a feed on or off. Press Back when you're done.",
            color = TextMuted,
            fontSize = 16.sp,
        )
        Spacer(Modifier.height(16.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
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
                        .width(760.dp)
                        .then(if (src == Feeds.all.first()) Modifier.focusRequester(focusRequester) else Modifier),
                    colors = CardDefaults.colors(
                        containerColor = CardColor,
                        focusedContainerColor = CardFocused,
                    ),
                    border = CardDefaults.border(
                        focusedBorder = Border(border = BorderStroke(2.dp, Accent)),
                    ),
                    scale = CardDefaults.scale(focusedScale = 1.02f),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(src.name, color = TextMain, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                status,
                                color = if (on && row?.error != null) ErrorColor else TextMuted,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            if (on) "ON" else "OFF",
                            color = if (on) Accent else TextMuted,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

// ---- Helpers ----------------------------------------------------------------------------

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

private fun hostOf(link: String): String =
    runCatching { URI(link).host?.removePrefix("www.") }.getOrNull().orEmpty()

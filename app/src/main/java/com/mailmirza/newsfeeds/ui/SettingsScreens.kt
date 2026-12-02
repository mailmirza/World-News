@file:OptIn(ExperimentalTvMaterial3Api::class)

package com.mailmirza.newsfeeds.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Text
import com.mailmirza.newsfeeds.data.Regions
import com.mailmirza.newsfeeds.data.Suggested
import com.mailmirza.newsfeeds.server.PhoneServer
import kotlinx.coroutines.delay

@Composable
private fun ScreenTitle(subtitle: String, hint: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text("News", color = Red, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(" Feeds", color = White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text("  ·  $subtitle", color = Muted, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp))
        Spacer(Modifier.weight(1f))
        Text(hint, color = Dim, fontSize = 11.sp, modifier = Modifier.padding(bottom = 3.dp))
    }
}

@Composable
private fun focusCardBorder(radius: Int = 6) = CardDefaults.border(
    focusedBorder = Border(BorderStroke(2.dp, White), shape = RoundedCornerShape(radius.dp)),
)

// ---- Sources ---------------------------------------------------------------------------------

@Composable
internal fun SourcesScreen(
    state: NewsUiState,
    vm: NewsViewModel,
    onAddFromPhone: () -> Unit,
    onSuggested: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Side, end = Side, top = 20.dp)
    ) {
        ScreenTitle("Sources", "OK on/off · ◀ ▶ region · BACK done")
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(top = 14.dp, bottom = 60.dp, start = 4.dp, end = 4.dp),
        ) {
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Card(
                        onClick = onAddFromPhone,
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(firstFocus),
                        shape = CardDefaults.shape(RoundedCornerShape(6.dp)),
                        colors = CardDefaults.colors(
                            containerColor = Color(0xFF2A2A2A),
                            focusedContainerColor = White,
                            contentColor = White,
                            focusedContentColor = Color(0xFF111111),
                        ),
                        border = focusCardBorder(),
                        scale = CardDefaults.scale(focusedScale = 1.03f),
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("+", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text("Add a feed from your phone", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Scan a QR code, paste a link", fontSize = 11.sp)
                            }
                        }
                    }
                    Card(
                        onClick = onSuggested,
                        modifier = Modifier.weight(1f),
                        shape = CardDefaults.shape(RoundedCornerShape(6.dp)),
                        colors = CardDefaults.colors(
                            containerColor = Color(0xFF2A2A2A),
                            focusedContainerColor = White,
                            contentColor = White,
                            focusedContentColor = Color(0xFF111111),
                        ),
                        border = focusCardBorder(),
                        scale = CardDefaults.scale(focusedScale = 1.03f),
                    ) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("☆", color = Amber, fontSize = 20.sp)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text("Browse suggested feeds", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                                Text("Ready-made list by region", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
            item(key = "heading") {
                Text(
                    "YOUR FEEDS · ${state.feeds.size}",
                    color = Dim,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.14.em,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(state.feeds, key = { it.id }) { f ->
                val region = state.region(f.regionId) ?: Regions.WORLD
                val row = state.rows.find { it.feed.id == f.id }
                val status = when {
                    !f.enabled -> "Switched off"
                    row == null -> ""
                    row.error != null && row.articles.isNotEmpty() ->
                        "Problem: ${row.error} · showing ${row.articles.size} saved stories"
                    row.error != null -> "Problem: ${row.error}"
                    row.fetchedAt == 0L -> "Loading…"
                    else -> "${row.articles.size} stories · updated ${timeAgo(row.fetchedAt)}"
                }
                Card(
                    onClick = { vm.toggleSource(f.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { e ->
                            when (e.key) {
                                Key.DirectionLeft, Key.DirectionRight -> {
                                    if (e.type == KeyEventType.KeyDown) vm.cycleRegion(f.id, e.key == Key.DirectionRight)
                                    true
                                }
                                else -> false
                            }
                        },
                    shape = CardDefaults.shape(RoundedCornerShape(5.dp)),
                    colors = CardDefaults.colors(containerColor = Color(0xFF242424), focusedContainerColor = Color(0xFF363636)),
                    border = focusCardBorder(5),
                    scale = CardDefaults.scale(focusedScale = 1.01f),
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
                                .height(46.dp)
                                .background(
                                    if (f.enabled) regionColor(region) else Color(0xFF444444),
                                    RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp),
                                )
                        )
                        Column(
                            Modifier
                                .weight(1f)
                                .padding(start = 14.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(f.name, color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                if (!f.builtIn) {
                                    Text(
                                        "ADDED",
                                        color = Color(0xFF111111),
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = 0.12.em,
                                        modifier = Modifier
                                            .padding(start = 8.dp)
                                            .background(Amber, RoundedCornerShape(2.dp))
                                            .padding(horizontal = 5.dp, vertical = 1.dp),
                                    )
                                }
                            }
                            Text(
                                status,
                                color = if (f.enabled && row?.error != null) ErrorText else Muted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "◀  ${region.label}  ▶",
                            color = if (f.enabled) tint(region) else Dim,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            modifier = Modifier
                                .width(150.dp)
                                .padding(end = 12.dp),
                        )
                        Text(
                            if (f.enabled) "ON" else "OFF",
                            color = if (f.enabled) Green else Dim,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.1.em,
                            modifier = Modifier.width(36.dp),
                        )
                    }
                }
            }
            item(key = "footnote") {
                Text(
                    "Feeds you added can be removed or renamed from your phone (Add a feed from your phone → ⋯).",
                    color = Dim,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

// ---- Add a feed from your phone -----------------------------------------------------------------

@Composable
internal fun AddFromPhoneScreen(
    state: NewsUiState,
    vm: NewsViewModel,
    onDone: () -> Unit,
    onSuggested: () -> Unit,
) {
    val context = LocalContext.current
    var server by remember { mutableStateOf<PhoneServer?>(null) }
    var failed by remember { mutableStateOf(false) }
    val ip = remember { PhoneServer.localIp() }

    DisposableEffect(Unit) {
        vm.clearPhoneActivity()
        val s = PhoneServer.start(context, vm)
        server = s
        failed = s == null
        onDispose {
            runCatching { s?.stop() }
            vm.clearPhoneActivity()
        }
    }

    val doneFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(80)
        runCatching { doneFocus.requestFocus() }
    }

    val address = server?.let { s -> ip?.let { "http://$it:${s.listeningPort}/?k=${s.key}" } }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Side, end = Side, top = 20.dp, bottom = 18.dp)
    ) {
        ScreenTitle("Add a feed", "BACK to Sources")
        Row(
            Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(44.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (address != null) {
                    QrCode(address, Modifier.size(210.dp))
                    Text("or type on your phone:", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                    Text(address.removePrefix("http://"), color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                } else {
                    Box(
                        Modifier
                            .size(210.dp)
                            .background(Color(0xFF242424), RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            when {
                                failed -> "Couldn't start the phone page"
                                ip == null -> "The TV isn't on a home network"
                                else -> "Starting…"
                            },
                            color = Muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Scan with your phone to add a feed",
                    color = White,
                    fontSize = 27.sp,
                    lineHeight = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.height(14.dp))
                listOf(
                    "Phone must be on the same Wi-Fi as the TV",
                    "Paste a feed link or a website, e.g. dawn.com",
                    "Check the preview, pick a region, tap Add",
                ).forEachIndexed { i, s ->
                    Row(Modifier.padding(bottom = 8.dp)) {
                        Text("${i + 1}", color = Amber, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(22.dp))
                        Text(s, color = Color(0xFFDDDDDD), fontSize = 14.sp)
                    }
                }
                Column(
                    Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .background(Color(0xFF1F1F1F), RoundedCornerShape(6.dp))
                        .border(1.dp, Color(0xFF333333), RoundedCornerShape(6.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text("LIVE FROM YOUR PHONE", color = Dim, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.14.em)
                    val lines = state.phoneActivity.ifEmpty { listOf("Waiting for your phone…") }
                    lines.forEachIndexed { i, line ->
                        Text(
                            line,
                            color = if (i == lines.lastIndex) White else Color(0xFF9A9A9A),
                            fontSize = if (i == lines.lastIndex) 14.sp else 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PlayerButton("Done", true, onDone, Modifier.focusRequester(doneFocus))
                    PlayerButton("Browse suggested feeds instead", true, onSuggested)
                }
            }
        }
        Text(
            "The page is served by this TV on your home Wi-Fi only. It closes when you leave this screen.",
            color = Color(0xFF777777),
            fontSize = 10.sp,
        )
    }
}

// ---- Suggested feeds ----------------------------------------------------------------------------

@Composable
internal fun SuggestedScreen(state: NewsUiState, vm: NewsViewModel) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { firstFocus.requestFocus() }
    }
    val groups = Suggested.regionOrder.map { rid ->
        (state.region(rid) ?: Regions.known.first { it.id == rid }) to Suggested.feeds.filter { it.regionId == rid }
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(start = Side, end = Side, top = 20.dp)
    ) {
        ScreenTitle("Suggested feeds", "OK add / remove · BACK done")
        Row(
            Modifier.padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            groups.forEachIndexed { gi, (region, feeds) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isNew = state.region(region.id) == null
                    Text(
                        region.label.uppercase() + if (isNew) " · NEW" else "",
                        color = tint(region),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.12.em,
                    )
                    feeds.forEachIndexed { fi, s ->
                        val existing = state.feeds.find { com.mailmirza.newsfeeds.data.Feeds.sameUrl(it.url, s.url) }
                        val on = existing?.enabled == true
                        Card(
                            onClick = {
                                when {
                                    existing == null -> vm.addSuggested(s)
                                    !existing.enabled -> vm.updateFeed(existing.id, null, null, true)
                                    existing.builtIn -> vm.updateFeed(existing.id, null, null, false)
                                    else -> vm.removeFeed(existing.id)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .then(if (gi == 0 && fi == 0) Modifier.focusRequester(firstFocus) else Modifier),
                            shape = CardDefaults.shape(RoundedCornerShape(6.dp)),
                            colors = CardDefaults.colors(containerColor = Color(0xFF222222), focusedContainerColor = Color(0xFF363636)),
                            border = focusCardBorder(),
                            scale = CardDefaults.scale(focusedScale = 1.04f),
                        ) {
                            Row(
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        s.name,
                                        color = White,
                                        fontSize = 12.sp,
                                        lineHeight = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        when {
                                            existing == null -> hostOf(s.url)
                                            on && existing.builtIn -> "In your feeds"
                                            on -> "Added"
                                            else -> "Switched off"
                                        },
                                        color = Color(0xFF999999),
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                    )
                                }
                                Text(
                                    if (on) "✓" else "+",
                                    color = if (on) Green else Muted,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Every address here was checked to work. Added feeds play in their region straight away.",
            color = Color(0xFF777777),
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

package com.mailmirza.newsfeeds.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mailmirza.newsfeeds.data.Article
import com.mailmirza.newsfeeds.data.ConfigStore
import com.mailmirza.newsfeeds.data.FeedConfig
import com.mailmirza.newsfeeds.data.FeedEntry
import com.mailmirza.newsfeeds.data.FeedSnapshot
import com.mailmirza.newsfeeds.data.Feeds
import com.mailmirza.newsfeeds.data.NewsRepository
import com.mailmirza.newsfeeds.data.Region
import com.mailmirza.newsfeeds.data.Regions
import com.mailmirza.newsfeeds.data.SuggestedFeed
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SourceRow(
    val feed: FeedEntry,
    val articles: List<Article>,
    val error: String?,
    val fetchedAt: Long,
)

data class NewsUiState(
    /** Every feed the user has, on or off, in Sources order. */
    val feeds: List<FeedEntry> = emptyList(),
    /** Regions the user has (not including ALL). */
    val regions: List<Region> = Regions.defaults,
    /** Status of each switched-on feed. */
    val rows: List<SourceRow> = emptyList(),
    val refreshing: Boolean = false,
    val lastRefresh: Long = 0L,
    val loadedCache: Boolean = false,
    /** Stories to play for each region id ("all" included), newest first. */
    val playlists: Map<String, List<Article>> = emptyMap(),
    /** Short message shown for a few seconds, e.g. "Gulf News added to UAE". */
    val toast: String? = null,
    /** What the phone page is doing, shown live on the TV's add-feed screen. */
    val phoneActivity: List<String> = emptyList(),
) {
    val allRegions: List<Region> get() = listOf(Regions.ALL) + regions
    fun region(id: String): Region? = allRegions.find { it.id == id }
    fun regionOfFeed(feedId: String): Region? = feeds.find { it.id == feedId }?.let { region(it.regionId) }
}

class NewsViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NewsRepository(app)
    private val store = ConfigStore(app)
    private var config: FeedConfig = store.load()
    private val snapshots = mutableMapOf<String, FeedSnapshot>()

    private val _state = MutableStateFlow(NewsUiState(feeds = config.feeds, regions = config.regions))
    val state: StateFlow<NewsUiState> = _state.asStateFlow()

    val repository: NewsRepository get() = repo

    init {
        viewModelScope.launch {
            snapshots.putAll(repo.loadCache())
            val newest = snapshots.values.maxOfOrNull { it.fetchedAt } ?: 0L
            _state.update { it.copy(lastRefresh = newest, loadedCache = true) }
            publish()
            refresh()
        }
    }

    // ---- Refreshing ---------------------------------------------------------------------------

    /** Refreshes only if the data is older than [maxAgeMillis]. Called on app start and periodically. */
    fun refreshIfStale(maxAgeMillis: Long = REFRESH_INTERVAL_MS) {
        val s = _state.value
        if (!s.loadedCache || s.refreshing) return
        if (System.currentTimeMillis() - s.lastRefresh >= maxAgeMillis) refresh()
    }

    fun refresh(onlyIds: Set<String>? = null) {
        if (_state.value.refreshing && onlyIds == null) return
        if (onlyIds == null) _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val targets = config.feeds.filter { it.enabled && (onlyIds == null || it.id in onlyIds) }
            val now = System.currentTimeMillis()
            val results = targets.map { f -> async { f to repo.fetch(f) } }.awaitAll()
            for ((f, result) in results) {
                val old = snapshots[f.id]
                snapshots[f.id] = result.fold(
                    onSuccess = { FeedSnapshot(f.id, fresh(it, now), now, null) },
                    onFailure = { e ->
                        FeedSnapshot(
                            sourceId = f.id,
                            articles = fresh(old?.articles.orEmpty(), now),
                            fetchedAt = old?.fetchedAt ?: 0L,
                            error = e.message ?: e.javaClass.simpleName,
                        )
                    },
                )
            }
            // Drop saved stories of feeds that no longer exist.
            snapshots.keys.retainAll(config.feeds.map { it.id }.toSet())
            repo.saveCache(snapshots.values.toList())
            if (onlyIds == null) _state.update { it.copy(refreshing = false, lastRefresh = now) }
            publish()
        }
    }

    /** The 2-week rule: anything published more than 14 days ago is dropped. */
    private fun fresh(list: List<Article>, now: Long): List<Article> =
        list.filter { now - it.published <= MAX_AGE_MS }

    // ---- Feeds and regions ----------------------------------------------------------------------

    private fun saveConfig(next: FeedConfig) {
        config = next
        store.save(next)
        _state.update { it.copy(feeds = next.feeds, regions = next.regions) }
        publish()
    }

    fun toggleSource(id: String) {
        val f = config.feeds.find { it.id == id } ?: return
        saveConfig(config.copy(feeds = config.feeds.map { if (it.id == id) it.copy(enabled = !it.enabled) else it }))
        // A newly switched-on feed with nothing saved gets fetched straight away.
        if (!f.enabled && snapshots[id]?.articles.isNullOrEmpty()) refresh(setOf(id))
    }

    /** Moves a feed to the next (or previous) region. */
    fun cycleRegion(id: String, forward: Boolean) {
        val f = config.feeds.find { it.id == id } ?: return
        val regions = config.regions
        if (regions.isEmpty()) return
        val i = regions.indexOfFirst { it.id == f.regionId }.coerceAtLeast(0)
        val next = regions[(i + (if (forward) 1 else -1) + regions.size) % regions.size]
        saveConfig(config.copy(feeds = config.feeds.map { if (it.id == id) it.copy(regionId = next.id) else it }))
    }

    /** Returns the region with this id, or creates it (from a known region or a new label). */
    @Synchronized
    fun ensureRegion(idOrLabel: String): Region {
        val key = idOrLabel.trim()
        config.regions.find { it.id.equals(key, true) || it.label.equals(key, true) }?.let { return it }
        val known = Regions.known.find { it.id.equals(key, true) || it.label.equals(key, true) }
        val region = known ?: run {
            val slug = key.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "region" }
            var id = slug
            var n = 2
            while (config.regions.any { it.id == id } || id == Regions.ALL.id) id = "$slug-${n++}"
            val color = Regions.palette[config.regions.size % Regions.palette.size]
            Region(id, key.take(20), color)
        }
        saveConfig(config.copy(regions = config.regions + region))
        return region
    }

    /** Adds a feed (from the phone or the suggested list). Returns the new or existing entry. */
    @Synchronized
    fun addFeed(name: String, url: String, regionId: String): FeedEntry {
        config.feeds.find { Feeds.sameUrl(it.url, url) }?.let { existing ->
            val updated = existing.copy(enabled = true, regionId = regionId)
            saveConfig(config.copy(feeds = config.feeds.map { if (it.id == existing.id) updated else it }))
            refresh(setOf(existing.id))
            return updated
        }
        val id = "c" + Integer.toHexString(Feeds.normalize(url).hashCode())
        val entry = FeedEntry(id = id, name = name.trim().take(60).ifEmpty { url }, url = url, regionId = regionId)
        saveConfig(config.copy(feeds = config.feeds + entry))
        refresh(setOf(id))
        return entry
    }

    fun addSuggested(s: SuggestedFeed) {
        val region = ensureRegion(s.regionId)
        addFeed(s.name, s.url, region.id)
        showToast("${s.name} added to ${region.label}")
    }

    /** Removes a feed the user added. Built-in feeds can only be switched off. */
    @Synchronized
    fun removeFeed(id: String): Boolean {
        val f = config.feeds.find { it.id == id } ?: return false
        if (f.builtIn) {
            if (f.enabled) toggleSource(id)
            return true
        }
        snapshots.remove(id)
        saveConfig(config.copy(feeds = config.feeds.filterNot { it.id == id }))
        viewModelScope.launch { repo.saveCache(snapshots.values.toList()) }
        return true
    }

    @Synchronized
    fun updateFeed(id: String, name: String?, regionId: String?, enabled: Boolean?) {
        saveConfig(
            config.copy(
                feeds = config.feeds.map {
                    if (it.id != id) it else it.copy(
                        name = name?.trim()?.takeIf { n -> n.isNotEmpty() }?.take(60) ?: it.name,
                        regionId = regionId ?: it.regionId,
                        enabled = enabled ?: it.enabled,
                    )
                }
            )
        )
        if (enabled == true && snapshots[id]?.articles.isNullOrEmpty()) refresh(setOf(id))
    }

    fun suggestedState(s: SuggestedFeed): FeedEntry? = config.feeds.find { Feeds.sameUrl(it.url, s.url) }

    // ---- Messages -------------------------------------------------------------------------------

    fun showToast(message: String) {
        _state.update { it.copy(toast = message) }
        viewModelScope.launch {
            delay(4500)
            _state.update { if (it.toast == message) it.copy(toast = null) else it }
        }
    }

    fun phoneSays(message: String) {
        _state.update { it.copy(phoneActivity = (it.phoneActivity + message).takeLast(3)) }
    }

    fun clearPhoneActivity() {
        _state.update { it.copy(phoneActivity = emptyList()) }
    }

    // ---- Building what the screens show -----------------------------------------------------

    private fun publish() {
        val now = System.currentTimeMillis()
        val enabled = config.feeds.filter { it.enabled }
        val rows = enabled.map { f ->
            val snap = snapshots[f.id]
            SourceRow(
                feed = f,
                articles = fresh(snap?.articles.orEmpty(), now)
                    .map { if (it.sourceName != f.name) it.copy(sourceName = f.name) else it }
                    .sortedByDescending { it.published },
                error = snap?.error,
                fetchedAt = snap?.fetchedAt ?: 0L,
            )
        }
        val playlists = mutableMapOf<String, List<Article>>()
        playlists[Regions.ALL.id] = rows.flatMap { it.articles }
            .distinctBy { it.id }
            .sortedByDescending { it.published }
            .take(ALL_COUNT)
        for (r in config.regions) {
            playlists[r.id] = rows.filter { it.feed.regionId == r.id }
                .flatMap { it.articles }
                .distinctBy { it.id }
                .sortedByDescending { it.published }
                .take(REGION_COUNT)
        }
        _state.update { it.copy(rows = rows, playlists = playlists) }
    }

    companion object {
        const val REFRESH_INTERVAL_MS = 30 * 60 * 1000L
        const val MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000
        private const val ALL_COUNT = 60
        private const val REGION_COUNT = 40
    }
}

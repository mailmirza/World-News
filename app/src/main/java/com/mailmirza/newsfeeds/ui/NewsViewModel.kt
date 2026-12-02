package com.mailmirza.newsfeeds.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mailmirza.newsfeeds.data.Article
import com.mailmirza.newsfeeds.data.FeedSnapshot
import com.mailmirza.newsfeeds.data.FeedSource
import com.mailmirza.newsfeeds.data.Feeds
import com.mailmirza.newsfeeds.data.NewsRepository
import com.mailmirza.newsfeeds.data.Region
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SourceRow(
    val source: FeedSource,
    val articles: List<Article>,
    val error: String?,
    val fetchedAt: Long,
)

data class NewsUiState(
    val rows: List<SourceRow> = emptyList(),
    val latest: List<Article> = emptyList(),
    val disabled: Set<String> = emptySet(),
    val refreshing: Boolean = false,
    val lastRefresh: Long = 0L,
    val loadedCache: Boolean = false,
    /** Region of every feed (defaults plus changes made in Sources). */
    val regionOf: Map<String, Region> = emptyMap(),
    /** Stories to play for each region, newest first. */
    val playlists: Map<Region, List<Article>> = emptyMap(),
)

class NewsViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NewsRepository(app)
    private val snapshots = mutableMapOf<String, FeedSnapshot>()

    private val _state = MutableStateFlow(
        NewsUiState(disabled = repo.disabledSourceIds(), regionOf = regionMap())
    )
    val state: StateFlow<NewsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            snapshots.putAll(repo.loadCache())
            val newest = snapshots.values.maxOfOrNull { it.fetchedAt } ?: 0L
            _state.update { it.copy(lastRefresh = newest, loadedCache = true) }
            publish()
            refresh()
        }
    }

    /** Refreshes only if the data is older than [maxAgeMillis]. Called on app start and periodically. */
    fun refreshIfStale(maxAgeMillis: Long = REFRESH_INTERVAL_MS) {
        val s = _state.value
        if (!s.loadedCache || s.refreshing) return
        if (System.currentTimeMillis() - s.lastRefresh >= maxAgeMillis) refresh()
    }

    fun refresh() {
        if (_state.value.refreshing) return
        _state.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val enabled = Feeds.all.filter { it.id !in _state.value.disabled }
            val now = System.currentTimeMillis()
            val results = enabled.map { src -> async { src to repo.fetch(src) } }.awaitAll()
            for ((src, result) in results) {
                val old = snapshots[src.id]
                snapshots[src.id] = result.fold(
                    onSuccess = { FeedSnapshot(src.id, it, now, null) },
                    onFailure = { e ->
                        FeedSnapshot(
                            sourceId = src.id,
                            articles = old?.articles.orEmpty(),
                            fetchedAt = old?.fetchedAt ?: 0L,
                            error = e.message ?: e.javaClass.simpleName,
                        )
                    },
                )
            }
            repo.saveCache(snapshots.values.toList())
            _state.update { it.copy(refreshing = false, lastRefresh = now) }
            publish()
        }
    }

    fun toggleSource(id: String) {
        val next = _state.value.disabled.toMutableSet().apply { if (!remove(id)) add(id) }
        repo.setDisabledSourceIds(next)
        _state.update { it.copy(disabled = next) }
        publish()
        // A newly switched-on feed with nothing cached gets fetched straight away.
        if (id !in next && snapshots[id]?.articles.isNullOrEmpty()) refresh()
    }

    /** Moves a feed to the next (or previous) region. */
    fun cycleRegion(id: String, forward: Boolean) {
        val regions = Region.assignable
        val current = _state.value.regionOf[id] ?: return
        val i = regions.indexOf(current)
        val next = regions[(i + (if (forward) 1 else -1) + regions.size) % regions.size]
        repo.setRegion(id, next)
        _state.update { it.copy(regionOf = regionMap()) }
        publish()
    }

    private fun regionMap(): Map<String, Region> {
        val overrides = repo.regionOverrides()
        return Feeds.all.associate { it.id to (overrides[it.id] ?: it.region) }
    }

    private fun publish() {
        val disabled = _state.value.disabled
        val rows = Feeds.all.filter { it.id !in disabled }.map { src ->
            val snap = snapshots[src.id]
            SourceRow(
                source = src,
                articles = snap?.articles.orEmpty().sortedByDescending { it.published },
                error = snap?.error,
                fetchedAt = snap?.fetchedAt ?: 0L,
            )
        }
        val latest = rows.flatMap { it.articles }
            .distinctBy { it.id }
            .sortedByDescending { it.published }
            .take(LATEST_COUNT)
        val regionOf = _state.value.regionOf
        val playlists = mutableMapOf<Region, List<Article>>()
        playlists[Region.ALL] = rows.flatMap { it.articles }
            .distinctBy { it.id }
            .sortedByDescending { it.published }
            .take(ALL_COUNT)
        for (r in Region.assignable) {
            playlists[r] = rows.filter { regionOf[it.source.id] == r }
                .flatMap { it.articles }
                .distinctBy { it.id }
                .sortedByDescending { it.published }
                .take(REGION_COUNT)
        }
        _state.update { it.copy(rows = rows, latest = latest, playlists = playlists) }
    }

    companion object {
        const val REFRESH_INTERVAL_MS = 30 * 60 * 1000L
        private const val LATEST_COUNT = 24
        private const val ALL_COUNT = 60
        private const val REGION_COUNT = 40
    }
}

package com.mailmirza.newsfeeds.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mailmirza.newsfeeds.data.Article
import com.mailmirza.newsfeeds.data.FeedSnapshot
import com.mailmirza.newsfeeds.data.FeedSource
import com.mailmirza.newsfeeds.data.Feeds
import com.mailmirza.newsfeeds.data.NewsRepository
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
)

class NewsViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = NewsRepository(app)
    private val snapshots = mutableMapOf<String, FeedSnapshot>()

    private val _state = MutableStateFlow(NewsUiState(disabled = repo.disabledSourceIds()))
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
        _state.update { it.copy(rows = rows, latest = latest) }
    }

    companion object {
        const val REFRESH_INTERVAL_MS = 30 * 60 * 1000L
        private const val LATEST_COUNT = 24
    }
}

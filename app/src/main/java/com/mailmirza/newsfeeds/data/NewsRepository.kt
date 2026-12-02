package com.mailmirza.newsfeeds.data

import android.content.Context
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Result of the last fetch for one feed, kept on disk so the app opens instantly. */
data class FeedSnapshot(
    val sourceId: String,
    val articles: List<Article>,
    val fetchedAt: Long,
    val error: String?,
)

class NewsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "feeds-cache.json")
    private val prefs = appContext.getSharedPreferences("news_feeds", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // ---- Fetching -------------------------------------------------------------------

    suspend fun fetch(source: FeedSource): Result<List<Article>> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(source.url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                val bytes = response.body?.bytes() ?: throw IOException("Empty response")
                val articles = FeedParser.parse(bytes, Xml.newPullParser(), source, System.currentTimeMillis())
                if (articles.isEmpty()) throw IOException("No stories found in feed")
                articles
            }
        }
    }

    // ---- Disk cache ----------------------------------------------------------------

    suspend fun loadCache(): Map<String, FeedSnapshot> = withContext(Dispatchers.IO) {
        runCatching<Map<String, FeedSnapshot>> {
            if (!cacheFile.exists()) return@runCatching emptyMap()
            val root = JSONObject(cacheFile.readText())
            val result = mutableMapOf<String, FeedSnapshot>()
            for (key in root.keys()) {
                val o = root.getJSONObject(key)
                val arr = o.getJSONArray("articles")
                val list = (0 until arr.length()).map { i ->
                    val a = arr.getJSONObject(i)
                    Article(
                        id = a.getString("id"),
                        sourceId = a.getString("sourceId"),
                        sourceName = a.getString("sourceName"),
                        title = a.getString("title"),
                        summary = a.optString("summary"),
                        link = a.getString("link"),
                        published = a.getLong("published"),
                    )
                }
                result[key] = FeedSnapshot(key, list, o.optLong("fetchedAt"), null)
            }
            result
        }.getOrDefault(emptyMap())
    }

    suspend fun saveCache(snapshots: Collection<FeedSnapshot>) = withContext(Dispatchers.IO) {
        runCatching {
            val root = JSONObject()
            for (s in snapshots) {
                if (s.articles.isEmpty()) continue
                val arr = JSONArray()
                for (a in s.articles) {
                    arr.put(
                        JSONObject()
                            .put("id", a.id)
                            .put("sourceId", a.sourceId)
                            .put("sourceName", a.sourceName)
                            .put("title", a.title)
                            .put("summary", a.summary)
                            .put("link", a.link)
                            .put("published", a.published)
                    )
                }
                root.put(s.sourceId, JSONObject().put("fetchedAt", s.fetchedAt).put("articles", arr))
            }
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(cacheFile)
        }
    }

    // ---- Which feeds are switched on -------------------------------------------------

    fun disabledSourceIds(): Set<String> = prefs.getStringSet(KEY_DISABLED, emptySet())?.toSet() ?: emptySet()

    fun setDisabledSourceIds(ids: Set<String>) {
        prefs.edit().putStringSet(KEY_DISABLED, ids).apply()
    }

    // ---- Which region each feed belongs to (overrides of the defaults in Feeds) ----------

    fun regionOverrides(): Map<String, Region> = Feeds.all.mapNotNull { f ->
        prefs.getString("region_${f.id}", null)
            ?.let { name -> runCatching { Region.valueOf(name) }.getOrNull() }
            ?.let { f.id to it }
    }.toMap()

    fun setRegion(sourceId: String, region: Region) {
        prefs.edit().putString("region_$sourceId", region.name).apply()
    }

    companion object {
        private const val KEY_DISABLED = "disabled_sources"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 9; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0 Safari/537.36 NewsFeedsTV/1.0"
    }
}

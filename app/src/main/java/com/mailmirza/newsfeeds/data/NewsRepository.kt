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
import java.net.URL
import java.util.concurrent.TimeUnit

/** Result of the last fetch for one feed, kept on disk so the app opens instantly. */
data class FeedSnapshot(
    val sourceId: String,
    val articles: List<Article>,
    val fetchedAt: Long,
    val error: String?,
)

/** What the phone page shows after "Check": the feed that was found and a preview. */
data class FeedCheck(
    val url: String,
    val title: String,
    val count: Int,
    val withPhotos: Int,
    val headlines: List<String>,
)

class NewsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "feeds-cache.json")

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    // ---- Fetching -------------------------------------------------------------------

    suspend fun fetch(feed: FeedEntry): Result<List<Article>> = withContext(Dispatchers.IO) {
        runCatching {
            val (bytes, _) = download(feed.url)
            val result = FeedParser.parseFeed(bytes, Xml.newPullParser(), feed.id, feed.name, System.currentTimeMillis())
            if (result.articles.isEmpty()) throw IOException("No stories found in feed")
            result.articles
        }
    }

    private fun download(url: String): Pair<ByteArray, String> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9, text/html;q=0.8, */*;q=0.5")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val bytes = response.body?.bytes() ?: throw IOException("Empty response")
            return bytes to response.request.url.toString()
        }
    }

    /**
     * Finds a feed from whatever the user pasted: a feed address, or a website such as
     * "dawn.com" (looks for the site's advertised feed, then common feed paths).
     * Blocking; call from a background thread.
     */
    fun findFeed(input: String): FeedCheck {
        val first = input.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        val tried = mutableSetOf<String>()

        fun tryFeed(url: String): FeedCheck? {
            if (!tried.add(url)) return null
            return runCatching {
                val (bytes, finalUrl) = download(url)
                val r = FeedParser.parseFeed(bytes, Xml.newPullParser(), "check", "check", System.currentTimeMillis())
                if (r.articles.isEmpty()) null
                else FeedCheck(
                    url = finalUrl,
                    title = r.title.ifBlank { URL(finalUrl).host.removePrefix("www.") },
                    count = r.articles.size,
                    withPhotos = r.articles.count { it.image != null },
                    headlines = r.articles.take(3).map { it.title },
                )
            }.getOrNull()
        }

        tryFeed(first)?.let { return it }

        // Not a feed: read the page and look for <link rel="alternate" type="application/rss+xml" href="…">.
        val page = runCatching { download(first) }.getOrNull()
        if (page != null) {
            val html = String(page.first, Charsets.UTF_8)
            val base = URL(page.second)
            for (m in feedLink.findAll(html)) {
                val href = hrefAttr.find(m.value)?.groupValues?.get(1) ?: continue
                val abs = runCatching { URL(base, TextCleaner.decodeEntities(href)).toString() }.getOrNull() ?: continue
                tryFeed(abs)?.let { return it }
            }
            for (path in listOf("/feed", "/rss", "/rss.xml", "/feed.xml", "/feeds/home", "/atom.xml")) {
                tryFeed(URL(base, path).toString())?.let { return it }
            }
        }
        throw IOException("No news feed found at that address")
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
                        image = a.optString("image").takeIf { it.isNotBlank() },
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
                    val o = JSONObject()
                        .put("id", a.id)
                        .put("sourceId", a.sourceId)
                        .put("sourceName", a.sourceName)
                        .put("title", a.title)
                        .put("summary", a.summary)
                        .put("link", a.link)
                        .put("published", a.published)
                    if (a.image != null) o.put("image", a.image)
                    arr.put(o)
                }
                root.put(s.sourceId, JSONObject().put("fetchedAt", s.fetchedAt).put("articles", arr))
            }
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(cacheFile)
        }
    }

    companion object {
        private val feedLink = Regex(
            """(?is)<link\b[^>]*type\s*=\s*["']application/(rss|atom)\+xml["'][^>]*>"""
        )
        private val hrefAttr = Regex("""(?i)href\s*=\s*["']([^"']+)["']""")
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 9; Android TV) AppleWebKit/537.36 (KHTML, like Gecko) " +
                "Chrome/120.0 Safari/537.36 NewsFeedsTV/1.0"
    }
}

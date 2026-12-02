package com.mailmirza.newsfeeds.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The user's feeds and regions, saved on the TV. */
data class FeedConfig(
    val feeds: List<FeedEntry>,
    val regions: List<Region>,
)

class ConfigStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "feeds-config.json")
    private val oldPrefs = context.applicationContext.getSharedPreferences("news_feeds", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): FeedConfig {
        runCatching {
            if (file.exists()) return fromJson(JSONObject(file.readText()))
        }
        return firstRun()
    }

    @Synchronized
    fun save(config: FeedConfig) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(toJson(config).toString())
            tmp.renameTo(file)
        }
    }

    /** Builds the starting setup, keeping on/off and region choices made in earlier versions. */
    private fun firstRun(): FeedConfig {
        val disabled = oldPrefs.getStringSet("disabled_sources", emptySet()).orEmpty()
        val feeds = Feeds.builtIn.map { f ->
            val oldRegion = oldPrefs.getString("region_${f.id}", null)?.lowercase()
            f.copy(
                enabled = f.id !in disabled,
                regionId = oldRegion?.takeIf { r -> Regions.defaults.any { it.id == r } } ?: f.regionId,
            )
        }
        return FeedConfig(feeds, Regions.defaults).also { save(it) }
    }

    private fun toJson(c: FeedConfig): JSONObject {
        val feeds = JSONArray()
        c.feeds.forEach {
            feeds.put(
                JSONObject()
                    .put("id", it.id)
                    .put("name", it.name)
                    .put("url", it.url)
                    .put("region", it.regionId)
                    .put("enabled", it.enabled)
                    .put("builtIn", it.builtIn)
            )
        }
        val regions = JSONArray()
        c.regions.forEach {
            regions.put(JSONObject().put("id", it.id).put("label", it.label).put("color", it.color))
        }
        return JSONObject().put("feeds", feeds).put("regions", regions)
    }

    private fun fromJson(o: JSONObject): FeedConfig {
        val fa = o.getJSONArray("feeds")
        val feeds = (0 until fa.length()).map { i ->
            val f = fa.getJSONObject(i)
            FeedEntry(
                id = f.getString("id"),
                name = f.getString("name"),
                url = f.getString("url"),
                regionId = f.getString("region"),
                enabled = f.optBoolean("enabled", true),
                builtIn = f.optBoolean("builtIn", false),
            )
        }
        val ra = o.getJSONArray("regions")
        val regions = (0 until ra.length()).map { i ->
            val r = ra.getJSONObject(i)
            Region(r.getString("id"), r.getString("label"), r.getLong("color"))
        }
        return FeedConfig(feeds, regions.ifEmpty { Regions.defaults })
    }
}

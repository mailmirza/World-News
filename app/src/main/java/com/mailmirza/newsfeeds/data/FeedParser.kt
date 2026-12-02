package com.mailmirza.newsfeeds.data

import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream

/** A parsed feed: its own name and its stories. */
data class FeedResult(
    val title: String,
    val articles: List<Article>,
)

/**
 * Reads RSS 2.0 and Atom feeds into [Article]s.
 *
 * Text fields are read only from direct children of each <item>/<entry>, so nested tags such as
 * <media:content><media:title> (Dawn) never overwrite the headline. Photos are picked up at any
 * depth: media:content, media:thumbnail, image enclosures, <image><img src> (Express Tribune),
 * or the first <img> inside the description or full text (CBC, Democracy Now).
 */
object FeedParser {

    const val MAX_ITEMS_PER_FEED = 30
    private const val SUMMARY_CHARS = 300
    private const val MIN_USEFUL_SUMMARY = 60
    private const val FEATURE_RELAXED = "http://xmlpull.org/v1/doc/features.html#relaxed"

    private val imgInHtml = Regex("""(?i)<img[^>]+src\s*=\s*["']([^"']+)["']""")
    private val imageExt = Regex("""(?i)\.(jpe?g|png|webp|gif)(\?|$)""")

    /**
     * @param bytes the raw feed download
     * @param parser a fresh XmlPullParser (Android's own on device; kXML in unit tests)
     * @param now fallback publish time for items without a readable date
     */
    fun parseFeed(bytes: ByteArray, parser: XmlPullParser, sourceId: String, sourceName: String, now: Long): FeedResult {
        // Some servers send a BOM or blank lines before "<?xml", which strict parsers reject.
        val start = bytes.indexOfFirst { it == '<'.code.toByte() }.coerceAtLeast(0)
        try {
            parser.setFeature(FEATURE_RELAXED, true) // tolerate HTML entities like &nbsp;
        } catch (_: Exception) {
            // Not supported by this parser; continue in strict mode.
        }
        parser.setInput(ByteArrayInputStream(bytes, start, bytes.size - start), null)
        return parseItems(parser, sourceId, sourceName, now)
    }

    private class Builder {
        var title = ""
        var link = ""
        var atomLink = ""
        var description = ""
        var content = ""
        var date = ""
        var guid = ""
        var mediaImage: String? = null
        var mediaImageWidth = -1
        var thumbnail: String? = null
        var enclosureImage: String? = null
        var htmlImage: String? = null
    }

    private fun parseItems(p: XmlPullParser, sourceId: String, sourceName: String, now: Long): FeedResult {
        val out = LinkedHashMap<String, Article>()
        var current: Builder? = null
        var itemDepth = -1
        var channelTitle = ""

        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT && out.size < MAX_ITEMS_PER_FEED) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = p.name
                    val b = current
                    if (b == null && (name == "item" || name == "entry")) {
                        current = Builder()
                        itemDepth = p.depth
                    } else if (b == null && name == "title" && channelTitle.isEmpty()) {
                        channelTitle = TextCleaner.clean(readText(p))
                    } else if (b != null) {
                        readImage(p, name, b)
                        if (p.depth == itemDepth + 1) readField(p, name, b)
                    }
                }
                XmlPullParser.END_TAG -> {
                    val b = current
                    if (b != null && p.depth == itemDepth && (p.name == "item" || p.name == "entry")) {
                        toArticle(b, sourceId, sourceName, now)?.let { if (it.id !in out) out[it.id] = it }
                        current = null
                        itemDepth = -1
                    }
                }
            }
            event = p.next()
        }
        return FeedResult(channelTitle, out.values.toList())
    }

    /** Looks for a photo on tags at any depth inside an item. Does not move the parser. */
    private fun readImage(p: XmlPullParser, name: String, b: Builder) {
        val url = p.getAttributeValue(null, "url")
        when (name) {
            "media:content" -> {
                if (url.isNullOrBlank()) return
                val medium = p.getAttributeValue(null, "medium")
                val type = p.getAttributeValue(null, "type")
                val isImage = medium == "image" || type?.startsWith("image") == true ||
                    (medium == null && type == null && imageExt.containsMatchIn(url))
                if (!isImage) return
                val width = p.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                if (b.mediaImage == null || width > b.mediaImageWidth) {
                    b.mediaImage = url
                    b.mediaImageWidth = width
                }
            }
            "media:thumbnail" -> if (!url.isNullOrBlank() && b.thumbnail == null) b.thumbnail = url
            "enclosure" -> {
                val type = p.getAttributeValue(null, "type")
                if (!url.isNullOrBlank() && b.enclosureImage == null &&
                    (type?.startsWith("image") == true || (type == null && imageExt.containsMatchIn(url)))
                ) {
                    b.enclosureImage = url
                }
            }
            "img" -> {
                val src = p.getAttributeValue(null, "src")
                if (!src.isNullOrBlank() && b.htmlImage == null) b.htmlImage = src
            }
        }
    }

    private fun readField(p: XmlPullParser, name: String, b: Builder) {
        when (name) {
            "title" -> b.title = readText(p)
            "link" -> {
                val href = p.getAttributeValue(null, "href")
                if (href != null) {
                    // Atom: prefer rel="alternate" (or no rel) over self/enclosure links.
                    val rel = p.getAttributeValue(null, "rel")
                    if (rel == "enclosure") {
                        val type = p.getAttributeValue(null, "type")
                        if (type?.startsWith("image") == true && b.enclosureImage == null) b.enclosureImage = href
                    } else if (rel == null || rel == "alternate" || b.atomLink.isEmpty()) {
                        b.atomLink = href
                    }
                    readText(p)
                } else {
                    b.link = readText(p)
                }
            }
            "description", "summary" -> b.description = readText(p)
            "content:encoded", "content" -> b.content = readText(p)
            "pubDate", "published", "dc:date" -> b.date = readText(p)
            "updated" -> if (b.date.isEmpty()) b.date = readText(p) else readText(p)
            "guid", "id" -> b.guid = readText(p)
        }
    }

    /** Reads all text inside the current element (including CDATA and nested markup text). */
    private fun readText(p: XmlPullParser): String {
        val sb = StringBuilder()
        val startDepth = p.depth
        while (true) {
            when (p.next()) {
                XmlPullParser.TEXT -> sb.append(p.text)
                XmlPullParser.END_TAG -> if (p.depth == startDepth) return sb.toString()
                XmlPullParser.END_DOCUMENT -> return sb.toString()
            }
        }
    }

    private fun firstImgIn(html: String): String? {
        if (html.isEmpty()) return null
        // The HTML may itself be escaped ("&lt;img src=&quot;…&quot;").
        val decoded = if (html.contains("&lt;")) TextCleaner.decodeEntities(html) else html
        return imgInHtml.find(decoded)?.groupValues?.get(1)?.let { TextCleaner.decodeEntities(it) }
    }

    private fun cleanImageUrl(u: String?): String? {
        val s = u?.trim()?.let { TextCleaner.decodeEntities(it) } ?: return null
        return when {
            s.startsWith("//") -> "https:$s"
            s.startsWith("http://") || s.startsWith("https://") -> s
            else -> null
        }
    }

    private fun toArticle(b: Builder, sourceId: String, sourceName: String, now: Long): Article? {
        val title = TextCleaner.clean(b.title)
        val link = b.link.trim().ifEmpty { b.atomLink.trim() }.ifEmpty {
            b.guid.trim().takeIf { it.startsWith("http") }.orEmpty()
        }
        if (title.isEmpty() || link.isEmpty()) return null

        var summary = TextCleaner.clean(b.description)
        if (summary.length < MIN_USEFUL_SUMMARY) {
            val fromContent = TextCleaner.clean(b.content)
            if (fromContent.length > summary.length) summary = fromContent
        }
        if (summary.equals(title, ignoreCase = true)) summary = ""

        val image = cleanImageUrl(
            b.mediaImage ?: b.enclosureImage ?: b.thumbnail ?: b.htmlImage
                ?: firstImgIn(b.description) ?: firstImgIn(b.content)
        )

        return Article(
            id = link,
            sourceId = sourceId,
            sourceName = sourceName,
            title = title,
            summary = TextCleaner.shorten(summary, SUMMARY_CHARS),
            link = link,
            published = FeedDates.parse(b.date) ?: now,
            image = image,
        )
    }
}

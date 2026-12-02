package com.mailmirza.newsfeeds.data

import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream

/**
 * Reads RSS 2.0 and Atom feeds into [Article]s.
 *
 * Only direct children of each <item>/<entry> are read, so nested tags such as
 * <media:content><media:title> (Dawn) or <image><img/> (Express Tribune) never
 * overwrite the headline.
 */
object FeedParser {

    const val MAX_ITEMS_PER_FEED = 30
    private const val SUMMARY_CHARS = 300
    private const val MIN_USEFUL_SUMMARY = 60
    private const val FEATURE_RELAXED = "http://xmlpull.org/v1/doc/features.html#relaxed"

    /**
     * @param bytes the raw feed download
     * @param parser a fresh XmlPullParser (Android's own on device; kXML in unit tests)
     * @param now fallback publish time for items without a readable date
     */
    fun parse(bytes: ByteArray, parser: XmlPullParser, source: FeedSource, now: Long): List<Article> {
        // Some servers send a BOM or blank lines before "<?xml", which strict parsers reject.
        val start = bytes.indexOfFirst { it == '<'.code.toByte() }.coerceAtLeast(0)
        try {
            parser.setFeature(FEATURE_RELAXED, true) // tolerate HTML entities like &nbsp;
        } catch (_: Exception) {
            // Not supported by this parser; continue in strict mode.
        }
        parser.setInput(ByteArrayInputStream(bytes, start, bytes.size - start), null)
        return parseItems(parser, source, now)
    }

    private class Builder {
        var title = ""
        var link = ""
        var atomLink = ""
        var description = ""
        var content = ""
        var date = ""
        var guid = ""
    }

    private fun parseItems(p: XmlPullParser, source: FeedSource, now: Long): List<Article> {
        val out = LinkedHashMap<String, Article>()
        var current: Builder? = null
        var itemDepth = -1

        var event = p.eventType
        while (event != XmlPullParser.END_DOCUMENT && out.size < MAX_ITEMS_PER_FEED) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = p.name
                    if (current == null && (name == "item" || name == "entry")) {
                        current = Builder()
                        itemDepth = p.depth
                    } else if (current != null && p.depth == itemDepth + 1) {
                        readField(p, name, current)
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (current != null && p.depth == itemDepth && (p.name == "item" || p.name == "entry")) {
                        toArticle(current, source, now)?.let { if (it.id !in out) out[it.id] = it }
                        current = null
                        itemDepth = -1
                    }
                }
            }
            event = p.next()
        }
        return out.values.toList()
    }

    private fun readField(p: XmlPullParser, name: String, b: Builder) {
        when (name) {
            "title" -> b.title = readText(p)
            "link" -> {
                val href = p.getAttributeValue(null, "href")
                if (href != null) {
                    // Atom: prefer rel="alternate" (or no rel) over self/enclosure links.
                    val rel = p.getAttributeValue(null, "rel")
                    if (rel == null || rel == "alternate" || b.atomLink.isEmpty()) b.atomLink = href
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

    private fun toArticle(b: Builder, source: FeedSource, now: Long): Article? {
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

        return Article(
            id = link,
            sourceId = source.id,
            sourceName = source.name,
            title = title,
            summary = TextCleaner.shorten(summary, SUMMARY_CHARS),
            link = link,
            published = FeedDates.parse(b.date) ?: now,
        )
    }
}

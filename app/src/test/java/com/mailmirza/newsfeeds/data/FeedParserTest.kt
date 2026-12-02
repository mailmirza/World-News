package com.mailmirza.newsfeeds.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.kxml2.io.KXmlParser

/** Samples below reproduce the quirks of the real feeds the app ships with. */
class FeedParserTest {

    private val now = 1_800_000_000_000L

    private fun feed(xml: String) = FeedParser.parseFeed(xml.toByteArray(Charsets.UTF_8), KXmlParser(), "test", "Test", now)
    private fun parse(xml: String) = feed(xml).articles

    @Test
    fun dawnStyle_escapedHtmlDescription_andNestedMediaTitle() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/">
<channel><title>Dawn - Home</title><link>https://www.dawn.com</link>
<item>
  <title>Govt announces new budget measures</title>
  <link>https://www.dawn.com/news/2048306/govt-announces</link>
  <description>&lt;p&gt;The federal government on Tuesday &lt;em&gt;announced&lt;/em&gt; measures.&lt;/p&gt;&lt;script&gt;var x = 1;&lt;/script&gt;&lt;p&gt;Second &amp;amp; final paragraph.&lt;/p&gt;</description>
  <content:encoded><![CDATA[<p>Full body</p>]]></content:encoded>
  <guid>https://www.dawn.com/news/2048306</guid>
  <pubDate>Wed, 02 Dec 2026 00:07:04 +0500</pubDate>
  <media:content url="https://images.dawn.com/x.webp" medium="image">
    <media:thumbnail url="https://images.dawn.com/x-thumb.webp"/>
    <media:title>Caption that must NOT replace the headline</media:title>
  </media:content>
</item>
</channel></rss>"""
        val items = parse(xml)
        assertEquals(1, items.size)
        val a = items[0]
        assertEquals("Govt announces new budget measures", a.title)
        assertEquals("https://www.dawn.com/news/2048306/govt-announces", a.link)
        assertEquals("The federal government on Tuesday announced measures. Second & final paragraph.", a.summary)
        assertFalse(a.summary.contains("var x"))
        // 2026-12-02 00:07:04 +05:00 == 2026-12-01T19:07:04Z
        assertEquals(1796152024000L, a.published)
    }

    @Test
    fun tribuneStyle_twoDigitYear_andNonStandardImage() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:atom="http://www.w3.org/2005/Atom">
<channel><title>The Express Tribune</title><atom:link href="https://tribune.com.pk/feed/pakistan" rel="self"/>
<item>
  <title>CDF Munir, Russian military chief discuss regional security</title>
  <link>https://tribune.com.pk/story/2643323/cdf-munir</link>
  <comments>https://tribune.com.pk/story/2643323/cdf-munir#comments</comments>
  <pubDate>Tue, 01 Dec 26 10:30:56 +0500</pubDate>
  <dc:creator><![CDATA[Web Desk]]></dc:creator>
  <guid isPermaLink="false">https://tribune.com.pk/?p=2643323</guid>
  <description><![CDATA[Both sides explore avenues to strengthen defence cooperation and discuss the evolving regional situation in detail]]></description>
  <image><img src="https://i.tribune.com.pk/media/images/x.png" class="featured_image"/></image>
</item>
</channel></rss>"""
        val a = parse(xml).single()
        assertEquals("CDF Munir, Russian military chief discuss regional security", a.title)
        assertTrue(a.summary.startsWith("Both sides explore avenues"))
        // 2026-12-01 10:30:56 +05:00 == 2026-12-01T05:30:56Z
        assertEquals(1796103056000L, a.published)
    }

    @Test
    fun alJazeeraStyle_entitiesInsideCdata_shortDescriptionKept() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel><title>Al Jazeera</title>
<item>
  <link>https://www.aljazeera.com/news/2026/12/1/story?traffic_source=rss</link>
  <title>Israel&#8217;s Eisenkot reaches coalition deal</title>
  <description><![CDATA[This is a breaking news story.]]></description>
  <pubDate>Tue, 01 Dec 2026 12:25:28 +0000</pubDate>
  <guid isPermaLink="false">https://www.aljazeera.com/?t=1796127681</guid>
</item>
<item>
  <link>https://www.aljazeera.com/news/2026/12/1/other</link>
  <title>Second story</title>
  <description><![CDATA[Officials say it&#039;s the country&#039;s largest &amp;quot;reform&amp;quot; package.]]></description>
  <pubDate>Tue, 01 Dec 2026 11:00:00 +0000</pubDate>
</item>
</channel></rss>"""
        val items = parse(xml)
        assertEquals(2, items.size)
        assertEquals("Israel’s Eisenkot reaches coalition deal", items[0].title)
        assertEquals("This is a breaking news story.", items[0].summary)
        assertEquals("Officials say it's the country's largest \"reform\" package.", items[1].summary)
        assertEquals(1796127928000L, items[0].published)
    }

    @Test
    fun wordpressStyle_leadingWhitespace_footerRemoved_andContentFallback() {
        val xml = "﻿\n\n  " + """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/"><channel><title>Global News</title>
<item>
  <title>Council votes on transit plan</title>
  <link>https://globalnews.ca/news/1/council-votes/</link>
  <description><![CDATA[<p>Short.</p><p>The post <a href="https://globalnews.ca/news/1/">Council votes</a> appeared first on Global News.</p>]]></description>
  <content:encoded><![CDATA[<p>London city council voted 9&ndash;5 on Tuesday night to approve the long-debated rapid transit plan for the downtown core.</p>]]></content:encoded>
  <pubDate>Tue, 01 Dec 2026 23:15:00 GMT</pubDate>
</item>
</channel></rss>"""
        val a = parse(xml).single()
        assertEquals(
            "London city council voted 9–5 on Tuesday night to approve the long-debated rapid transit plan for the downtown core.",
            a.summary,
        )
        assertEquals(1796166900000L, a.published)
    }

    @Test
    fun atomFeed_isSupported() {
        val xml = """<?xml version="1.0" encoding="utf-8"?>
<feed xmlns="http://www.w3.org/2005/Atom"><title>Example</title><id>urn:feed</id>
<entry>
  <title type="html">Atom &amp;amp; friends</title>
  <link rel="self" href="https://example.com/self"/>
  <link rel="alternate" href="https://example.com/story"/>
  <id>urn:story:1</id>
  <updated>2026-12-01T10:00:00Z</updated>
  <summary>An Atom summary.</summary>
</entry>
</feed>"""
        val a = parse(xml).single()
        assertEquals("Atom & friends", a.title)
        assertEquals("https://example.com/story", a.link)
        assertEquals("An Atom summary.", a.summary)
        assertEquals(1796119200000L, a.published)
    }

    @Test
    fun duplicatesAndItemsWithoutLinks_areSkipped_andMissingDateUsesNow() {
        val xml = """<rss version="2.0"><channel>
<item><title>A</title><link>https://x.com/a</link></item>
<item><title>A again</title><link>https://x.com/a</link></item>
<item><title>No link</title></item>
</channel></rss>"""
        val items = parse(xml)
        assertEquals(1, items.size)
        assertEquals(now, items[0].published)
    }

    @Test
    fun longDescriptions_areShortenedForTheCard() {
        val long = (1..120).joinToString(" ") { "word$it" }
        val xml = """<rss version="2.0"><channel><item><title>T</title><link>https://x.com/t</link>
<description>$long</description></item></channel></rss>"""
        val s = parse(xml).single().summary
        assertTrue(s.length <= 301)
        assertTrue(s.endsWith("…"))
    }

    @Test
    fun photos_arePickedUpFromEachFeedStyle() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/" xmlns:content="http://purl.org/rss/1.0/modules/content/">
<channel><title>Mixed photos</title>
<item><title>Dawn style</title><link>https://x.com/1</link>
  <media:content url="https://img.x.com/small.webp" type="image/webp" medium="image" width="400"><media:title>cap</media:title></media:content>
  <media:content url="https://img.x.com/big.webp" type="image/webp" medium="image" width="800"/>
</item>
<item><title>Global News style</title><link>https://x.com/2</link>
  <enclosure url="https://img.x.com/g.jpg?quality=65&#038;w=720" length="1" type="image/jpeg"/>
  <media:thumbnail url="https://img.x.com/g-thumb.jpg"/>
</item>
<item><title>Tribune style</title><link>https://x.com/3</link>
  <image><img src="https://img.x.com/t.png" class="featured_image"/></image>
</item>
<item><title>CBC style</title><link>https://x.com/4</link>
  <description><![CDATA[<img src='https://img.x.com/cbc.jpg' alt='x' width='460'/><p>Text of the story.</p>]]></description>
</item>
<item><title>Escaped HTML style</title><link>https://x.com/5</link>
  <description>&lt;p&gt;&lt;img src=&quot;//img.x.com/dn.jpg&quot;&gt;Body&lt;/p&gt;</description>
</item>
<item><title>Audio enclosure, no photo</title><link>https://x.com/6</link>
  <enclosure url="https://x.com/a.mp3" length="1" type="audio/mpeg"/>
</item>
</channel></rss>"""
        val r = feed(xml)
        assertEquals("Mixed photos", r.title)
        val img = r.articles.associate { it.title to it.image }
        assertEquals("https://img.x.com/big.webp", img["Dawn style"])
        assertEquals("https://img.x.com/g.jpg?quality=65&w=720", img["Global News style"])
        assertEquals("https://img.x.com/t.png", img["Tribune style"])
        assertEquals("https://img.x.com/cbc.jpg", img["CBC style"])
        assertEquals("https://img.x.com/dn.jpg", img["Escaped HTML style"])
        assertEquals(null, img["Audio enclosure, no photo"])
        // The photo caption inside <media:content> must not replace the headline.
        assertTrue(r.articles.none { it.title == "cap" })
    }

    @Test
    fun channelTitle_comesFromTheFeedNotFromItsLogo() {
        val xml = """<rss version="2.0"><channel><title>Dawn - Home</title>
<image><title>Logo title</title><url>https://x.com/logo.png</url></image>
<item><title>A</title><link>https://x.com/a</link></item></channel></rss>"""
        assertEquals("Dawn - Home", feed(xml).title)
    }
}

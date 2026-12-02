package com.mailmirza.newsfeeds.data

/**
 * Built-in "Suggested feeds". Every address here was checked (Dec 2026) to load and to have
 * current stories; tools/check_feeds.py re-checks them on GitHub.
 */
object Suggested {
    val feeds = listOf(
        SuggestedFeed("Gulf News", "https://gulfnews.com/feed", "uae"),
        SuggestedFeed("The National", "https://www.thenationalnews.com/arc/outboundfeeds/rss/?outputType=xml", "uae"),

        SuggestedFeed("BBC News · World", "https://feeds.bbci.co.uk/news/world/rss.xml", "world"),
        SuggestedFeed("The Guardian · World", "https://www.theguardian.com/world/rss", "world"),
        SuggestedFeed("Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", "world"),

        SuggestedFeed("CBC · Kitchener-Waterloo", "https://www.cbc.ca/webfeed/rss/rss-canada-kitchenerwaterloo", "canada"),
        SuggestedFeed("CBC · Top Stories", "https://www.cbc.ca/webfeed/rss/rss-topstories", "canada"),
        SuggestedFeed("Global News · London", "https://globalnews.ca/london/feed/", "canada"),

        SuggestedFeed("Geo News · Pakistan", "https://www.geo.tv/rss/1/1", "pakistan"),
        SuggestedFeed("Dawn · Business", "https://www.dawn.com/feeds/business", "pakistan"),
        SuggestedFeed("Express Tribune · Business", "https://tribune.com.pk/feed/business", "pakistan"),

        SuggestedFeed("The Verge", "https://www.theverge.com/rss/index.xml", "tech"),
        SuggestedFeed("Ars Technica", "https://feeds.arstechnica.com/arstechnica/index", "tech"),
        SuggestedFeed("BBC News · Technology", "https://feeds.bbci.co.uk/news/technology/rss.xml", "tech"),
    )

    /** Region order on the Suggested screen. */
    val regionOrder = listOf("uae", "world", "canada", "pakistan", "tech")
}

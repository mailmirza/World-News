package com.mailmirza.newsfeeds.data

/** One news feed the app reads. */
data class FeedSource(
    val id: String,
    val name: String,
    val url: String,
)

/** One headline as shown on screen. */
data class Article(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val title: String,
    val summary: String,
    val link: String,
    /** Publish time in epoch millis (falls back to the time it was fetched). */
    val published: Long,
)

/**
 * The feeds the app starts with. To add, remove or reorder a feed, edit this list.
 * Feeds can also be switched on and off on the TV from the Sources screen.
 */
object Feeds {
    val all = listOf(
        FeedSource("globalnews-london", "Global News · London", "https://globalnews.ca/london/feed/"),
        FeedSource("globalnews-world", "Global News · World", "https://globalnews.ca/world/feed/"),
        FeedSource("cbc-top", "CBC · Top Stories", "https://www.cbc.ca/webfeed/rss/rss-topstories"),
        FeedSource("aljazeera", "Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml"),
        FeedSource("democracynow", "Democracy Now!", "https://www.democracynow.org/democracynow.rss"),
        FeedSource("dawn", "Dawn", "https://www.dawn.com/feeds/home"),
        FeedSource("tribune-pakistan", "Express Tribune · Pakistan", "https://tribune.com.pk/feed/pakistan"),
        FeedSource("tribune-tech", "Express Tribune · Technology", "https://tribune.com.pk/feed/technology"),
    )
}

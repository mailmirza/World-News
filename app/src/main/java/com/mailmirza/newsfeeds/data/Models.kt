package com.mailmirza.newsfeeds.data

/** One news feed the app reads. */
data class FeedSource(
    val id: String,
    val name: String,
    val url: String,
    /** Accent colour (ARGB) for this feed's tiles and hero backdrop. */
    val color: Long = 0xFF3A3A6A,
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
        FeedSource("globalnews-london", "Global News · London", "https://globalnews.ca/london/feed/", 0xFF0B3D6E),
        FeedSource("globalnews-world", "Global News · World", "https://globalnews.ca/world/feed/", 0xFF1B4F8A),
        FeedSource("cbc-top", "CBC · Top Stories", "https://www.cbc.ca/webfeed/rss/rss-topstories", 0xFF8B1A1A),
        FeedSource("aljazeera", "Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", 0xFF8A6412),
        FeedSource("democracynow", "Democracy Now!", "https://www.democracynow.org/democracynow.rss", 0xFF5B2A86),
        FeedSource("dawn", "Dawn", "https://www.dawn.com/feeds/home", 0xFF0E5E5A),
        FeedSource("tribune-pakistan", "Express Tribune · Pakistan", "https://tribune.com.pk/feed/pakistan", 0xFFA0461B),
        FeedSource("tribune-tech", "Express Tribune · Technology", "https://tribune.com.pk/feed/technology", 0xFF7A3A12),
    )

    private val byId = all.associateBy { it.id }
    fun colorOf(sourceId: String): Long = byId[sourceId]?.color ?: 0xFF3A3A6A
}

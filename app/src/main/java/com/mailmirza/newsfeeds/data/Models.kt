package com.mailmirza.newsfeeds.data

/** One news feed the app reads. */
data class FeedSource(
    val id: String,
    val name: String,
    val url: String,
    /** Accent colour (ARGB) for this feed's tiles and hero backdrop. */
    val color: Long = 0xFF3A3A6A,
    /** Default region; can be changed on the TV in Sources. */
    val region: Region = Region.WORLD,
)

/** Groups of feeds the player can play. ALL plays every feed, newest first. */
enum class Region(val label: String, val color: Long) {
    ALL("All", 0xFF7A1018),
    WORLD("World", 0xFF1B4F8A),
    CANADA("Canada", 0xFF8B1A1A),
    PAKISTAN("Pakistan", 0xFF14803F),
    TECH("Tech", 0xFF5B2A86);

    companion object {
        /** The regions a feed can belong to (everything except ALL). */
        val assignable = entries.filter { it != ALL }
    }
}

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
        FeedSource("globalnews-london", "Global News · London", "https://globalnews.ca/london/feed/", 0xFF0B3D6E, Region.CANADA),
        FeedSource("globalnews-world", "Global News · World", "https://globalnews.ca/world/feed/", 0xFF1B4F8A, Region.WORLD),
        FeedSource("cbc-top", "CBC · Top Stories", "https://www.cbc.ca/webfeed/rss/rss-topstories", 0xFF8B1A1A, Region.CANADA),
        FeedSource("aljazeera", "Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", 0xFF8A6412, Region.WORLD),
        FeedSource("democracynow", "Democracy Now!", "https://www.democracynow.org/democracynow.rss", 0xFF5B2A86, Region.WORLD),
        FeedSource("dawn", "Dawn", "https://www.dawn.com/feeds/home", 0xFF0E5E5A, Region.PAKISTAN),
        FeedSource("tribune-pakistan", "Express Tribune · Pakistan", "https://tribune.com.pk/feed/pakistan", 0xFFA0461B, Region.PAKISTAN),
        FeedSource("tribune-tech", "Express Tribune · Technology", "https://tribune.com.pk/feed/technology", 0xFF7A3A12, Region.TECH),
    )

    private val byId = all.associateBy { it.id }
    fun colorOf(sourceId: String): Long = byId[sourceId]?.color ?: 0xFF3A3A6A
}

package com.mailmirza.newsfeeds.data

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
    /** Photo from the feed, if it has one. */
    val image: String? = null,
)

/** A group of feeds the player can play. "all" plays every feed. */
data class Region(
    val id: String,
    val label: String,
    val color: Long,
)

object Regions {
    val ALL = Region("all", "All", 0xFF7A1018)
    val WORLD = Region("world", "World", 0xFF1B4F8A)
    val CANADA = Region("canada", "Canada", 0xFF8B1A1A)
    val PAKISTAN = Region("pakistan", "Pakistan", 0xFF14803F)
    val TECH = Region("tech", "Tech", 0xFF5B2A86)
    val UAE = Region("uae", "UAE", 0xFF8A6412)

    /** Regions every install starts with (besides ALL). */
    val defaults = listOf(WORLD, CANADA, PAKISTAN, TECH)

    /** Colours for regions the user creates, used in turn. */
    val palette = listOf(0xFF8A6412, 0xFF0E5E5A, 0xFFA0461B, 0xFF3A3A8A, 0xFF7A1F5B, 0xFF2F6B2F)

    /** Regions the suggested list may introduce if the user doesn't have them yet. */
    val known = defaults + UAE
}

/** A feed the user has (built-in or added). */
data class FeedEntry(
    val id: String,
    val name: String,
    val url: String,
    val regionId: String,
    val enabled: Boolean = true,
    val builtIn: Boolean = false,
)

/** The feeds a new install starts with. */
object Feeds {
    val builtIn = listOf(
        FeedEntry("globalnews-london", "Global News · London", "https://globalnews.ca/london/feed/", "canada", builtIn = true),
        FeedEntry("globalnews-world", "Global News · World", "https://globalnews.ca/world/feed/", "world", builtIn = true),
        FeedEntry("cbc-top", "CBC · Top Stories", "https://www.cbc.ca/webfeed/rss/rss-topstories", "canada", builtIn = true),
        FeedEntry("aljazeera", "Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml", "world", builtIn = true),
        FeedEntry("democracynow", "Democracy Now!", "https://www.democracynow.org/democracynow.rss", "world", builtIn = true),
        FeedEntry("dawn", "Dawn", "https://www.dawn.com/feeds/home", "pakistan", builtIn = true),
        FeedEntry("tribune-pakistan", "Express Tribune · Pakistan", "https://tribune.com.pk/feed/pakistan", "pakistan", builtIn = true),
        FeedEntry("tribune-tech", "Express Tribune · Technology", "https://tribune.com.pk/feed/technology", "tech", builtIn = true),
    )

    /** Same address, ignoring http/https, "www." and a trailing slash. */
    fun sameUrl(a: String, b: String): Boolean = normalize(a) == normalize(b)

    fun normalize(u: String): String =
        u.trim().lowercase()
            .removePrefix("https://").removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')
}

/** One entry in the built-in "Suggested feeds" list. */
data class SuggestedFeed(
    val name: String,
    val url: String,
    val regionId: String,
)

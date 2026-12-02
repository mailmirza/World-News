package com.mailmirza.newsfeeds.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.mailmirza.newsfeeds.data.Region
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale

internal val Bg = Color(0xFF141414)
internal val Red = Color(0xFFE50914)
internal val Green = Color(0xFF46D369)
internal val Amber = Color(0xFFF5A524)
internal val White = Color.White
internal val Light = Color(0xFFE5E5E5)
internal val Muted = Color(0xFFAAAAAA)
internal val Dim = Color(0xFF8A8A8A)
internal val ErrorText = Color(0xFFFF8A80)

internal val Side = 42.dp

internal fun regionColor(r: Region) = Color(r.color)
internal fun tint(r: Region) = lerp(regionColor(r), White, 0.55f)

/** "just now", "1 minute ago", "20 minutes ago", "1 hour ago", "5 hours ago", "1 day ago", "12 days ago". */
internal fun timeAgo(millis: Long): String {
    if (millis <= 0L) return "never"
    val mins = ((System.currentTimeMillis() - millis) / 60_000L).coerceAtLeast(0)
    fun plural(n: Long, unit: String) = if (n == 1L) "1 $unit ago" else "$n ${unit}s ago"
    return when {
        mins < 1 -> "just now"
        mins < 60 -> plural(mins, "minute")
        mins < 24 * 60 -> plural(mins / 60, "hour")
        else -> plural(mins / (24 * 60), "day")
    }
}

internal fun clockTime(millis: Long): String =
    SimpleDateFormat("h:mm a", Locale.ENGLISH).format(millis)

internal fun hostOf(link: String): String =
    runCatching { URI(link).host?.removePrefix("www.") }.getOrNull().orEmpty()

/** Short publisher name for the faint backdrop watermark, e.g. "Global News · World" -> "GLOBAL NEWS". */
internal fun watermark(sourceName: String): String =
    sourceName.substringBefore(" · ").uppercase(Locale.ENGLISH)

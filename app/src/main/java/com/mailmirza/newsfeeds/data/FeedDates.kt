package com.mailmirza.newsfeeds.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Parses the date formats seen in RSS (RFC 822, incl. 2-digit years) and Atom (ISO 8601). */
object FeedDates {

    private val weekdayPrefix = Regex("^[A-Za-z]{3,9},\\s*")

    private val rfc822Patterns = listOf(
        "dd MMM yy HH:mm:ss Z",
        "dd MMM yy HH:mm:ss z",
        "dd MMM yy HH:mm Z",
        "dd MMM yy HH:mm z",
    )

    private val isoPatterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX",
    )

    fun parse(raw: String?): Long? {
        val s = raw?.trim().orEmpty()
        if (s.isEmpty()) return null
        return if (s.length >= 10 && s[4] == '-' && s[7] == '-') {
            tryPatterns(s.replace(Regex("\\s*Z$"), "+00:00"), isoPatterns)
        } else {
            tryPatterns(weekdayPrefix.replace(s, "").replace(Regex("\\s+UT$"), " GMT"), rfc822Patterns)
        }
    }

    private fun tryPatterns(s: String, patterns: List<String>): Long? {
        for (p in patterns) {
            val fmt = SimpleDateFormat(p, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            val pos = ParsePosition(0)
            val date = fmt.parse(s, pos)
            if (date != null && pos.index > 0) return date.time
        }
        return null
    }
}

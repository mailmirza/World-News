package com.mailmirza.newsfeeds.data

/**
 * Turns feed text (which may be HTML, escaped HTML, or double-escaped entities)
 * into plain, short text suitable for a TV card.
 */
object TextCleaner {

    private val scriptOrStyle = Regex("(?is)<(script|style)[^>]*>.*?</\\1>")
    private val blockBreaks = Regex("(?i)<\\s*(br|/p|/div|/li|/h[1-6])\\s*/?>")
    private val tags = Regex("(?s)<[^>]+>")
    private val entity = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,10});")
    private val whitespace = Regex("\\s+")
    private val wordpressFooter = Regex("(?is)\\s*The post .{1,300}? appeared first on .{1,120}?\\.?\\s*$")

    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to " ", "ndash" to "–", "mdash" to "—", "hellip" to "…",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”",
        "laquo" to "«", "raquo" to "»", "bull" to "•", "middot" to "·",
        "copy" to "©", "reg" to "®", "trade" to "™", "deg" to "°",
        "eacute" to "é", "egrave" to "è", "aacute" to "á", "oacute" to "ó",
        "iacute" to "í", "uacute" to "ú", "ntilde" to "ñ", "ccedil" to "ç",
        "uuml" to "ü", "ouml" to "ö", "auml" to "ä", "zwnj" to "", "zwj" to "",
    )

    fun decodeEntities(input: String): String = entity.replace(input) { m ->
        val body = m.groupValues[1]
        when {
            body.startsWith("#x") || body.startsWith("#X") ->
                body.substring(2).toIntOrNull(16)?.let(::codePointToString) ?: m.value
            body.startsWith("#") ->
                body.substring(1).toIntOrNull()?.let(::codePointToString) ?: m.value
            else -> named[body] ?: m.value
        }
    }

    private fun codePointToString(cp: Int): String? =
        if (Character.isValidCodePoint(cp)) String(Character.toChars(cp)) else null

    private fun stripTags(s: String): String =
        tags.replace(blockBreaks.replace(scriptOrStyle.replace(s, " "), " "), "")

    /** Full clean-up: remove markup, decode entities (twice, for double-escaped feeds), tidy spaces. */
    fun clean(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var s = stripTags(raw)
        repeat(2) {
            if (s.contains('&')) s = decodeEntities(s)
        }
        // Decoding can reveal markup that was escaped in the feed (e.g. "&lt;p&gt;").
        if (s.contains('<')) s = stripTags(s)
        s = whitespace.replace(s, " ").trim()
        s = wordpressFooter.replace(s, "").trim()
        return s
    }

    /** Shortens text to about [maxChars], cutting at a word boundary. */
    fun shorten(text: String, maxChars: Int = 300): String {
        if (text.length <= maxChars) return text
        val cut = text.lastIndexOf(' ', maxChars).takeIf { it > maxChars / 2 } ?: maxChars
        return text.substring(0, cut).trimEnd(',', ';', ':', ' ', '-', '—') + "…"
    }
}

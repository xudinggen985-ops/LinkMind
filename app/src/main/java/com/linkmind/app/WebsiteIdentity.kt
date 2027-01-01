package com.linkmind.app

import java.net.URI

private val titleSeparators = Regex("""\s*[|｜·—–_＿]\s*|\s+-\s+""")
private val titleWhitespace = Regex("""\s+""")
private val genericTitles = setOf("home", "homepage", "welcome", "首页", "主页", "欢迎", "官方网站", "官网", "official website")

/** Local, conservative title shortening. Preserve the original title for classification and search. */
internal fun shortenWebsiteName(title: String, url: String): String {
    val host = runCatching { URI(if (url.contains("://")) url else "https://$url").host }
        .getOrNull()?.removePrefix("www.").orEmpty()
    val fallback = host.ifBlank { url.trim() }.ifBlank { "·" }
    val clean = title.trim().replace(titleWhitespace, " ")
    if (clean.isEmpty() || clean.equals(url.trim(), true) || clean.startsWith("http://", true) || clean.startsWith("https://", true)) return fallback
    val parts = clean.split(titleSeparators).map { it.trim() }.filter { it.isNotEmpty() }
    val meaningful = parts.filterNot { it.lowercase() in genericTitles }
    // Keep a meaningful page title rather than reducing all bookmarks on a domain to one name.
    val name = meaningful.firstOrNull() ?: fallback
    val limit = 42
    if (name.codePointCount(0, name.length) <= limit) return name
    val prefix = name.substring(0, name.offsetByCodePoints(0, limit))
    val lastSpace = prefix.lastIndexOf(' ')
    return (if (lastSpace >= 24) prefix.substring(0, lastSpace) else prefix).trimEnd() + "…"
}

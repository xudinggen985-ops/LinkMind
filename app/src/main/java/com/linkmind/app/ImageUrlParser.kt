package com.linkmind.app

import java.net.URI
import java.text.Normalizer
import java.util.Locale

// A recovery heuristic, not a DNS lookup. Only repair ambiguous spaces when
// there is a URL cue or a familiar domain suffix, and always show the result
// for confirmation. Never guess missing domain letters or a missing suffix.
private val commonImageTlds = setOf(
    "com", "org", "net", "edu", "gov", "mil", "int", "info", "biz", "name", "me",
    "io", "ai", "app", "dev", "tech", "site", "online", "xyz", "top", "live",
    "cloud", "store", "blog", "news", "pro", "cc", "tv", "wiki", "cn", "hk",
    "tw", "jp", "kr", "sg", "uk", "de", "fr", "au", "ca", "us", "ru", "in", "eu",
    "co", "nz", "ch", "nl", "se", "no", "es", "it", "br", "id", "my", "vn", "th"
)
private val hostSpaced = Regex(
    """(?i)(?<![A-Za-z0-9_@./-])(?:https?://)?[A-Za-z0-9-]+(?:[ \t]*\.[ \t]*[A-Za-z0-9-]+)+"""
)
private val candidatePattern = Regex(
    """(?i)(?<![A-Za-z0-9_@./-])(?:https?://[A-Za-z0-9.-]+(?::[0-9]{1,5})?|(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\.)+(?:xn--[A-Za-z0-9-]+|[A-Za-z]{2,63})(?::[0-9]{1,5})?)(?:[/?#][A-Za-z0-9._~:/?#\[\]@!$&'()*+,;=%-]*)?"""
)

private fun repairImageText(text: String): String {
    var cleaned = Normalizer.normalize(text, Normalizer.Form.NFKC)
        .replace("\u200B", "").replace("\u200C", "").replace("\u200D", "").replace("\uFEFF", "")
        .replace('。', '.').replace('∕', '/').replace('⁄', '/')
        // Normalize OCR-separated scheme letters and a missing colon or slash, but not arbitrary words.
        .replace(Regex("""(?i)\bh[ \t]*t[ \t]*t[ \t]*p[ \t]*(s?)[ \t]*(?::[ \t]*[/][ \t]*[/]?|[/][ \t]*[/])[ \t\r\n]*""")) {
            (if (it.groupValues[1].isEmpty()) "http" else "https") + "://"
        }
        // Preserve email boundaries even if OCR separated the @ and the host.
        .replace(Regex("""([A-Za-z0-9._%+-])[ \t]*@[ \t]*(?=[A-Za-z0-9])""")) { it.groupValues[1] + "@" }
    // A scheme or www marker is sufficient evidence to repair a missing dot, but
    // not to invent a suffix. Also accept a colon without slashes before a domain.
    cleaned = cleaned.replace(Regex("""(?i)\b(https?)\s*:\s*(?=[a-z0-9-]+(?:[ \t]*\.|[ \t]+[a-z]{2,24}\b))""")) {
        it.groupValues[1].lowercase(Locale.ROOT) + "://"
    }
    cleaned = cleaned.replace(Regex("""(?i)(https?://)([A-Za-z0-9-]+)[ \t]+([A-Za-z]{2,24})(?![A-Za-z0-9-])""")) {
        if (it.groupValues[3].lowercase(Locale.ROOT) in commonImageTlds)
            it.groupValues[1] + it.groupValues[2] + "." + it.groupValues[3] else it.value
    }
    cleaned = cleaned.replace(Regex("""(?i)\bwww\.[ \t]*\r?\n[ \t]*(?=[A-Za-z0-9-]+\.)"""), "www.")
    // www followed by a word break and known domain ending is a strong domain cue.
    cleaned = cleaned.replace(Regex("""(?i)\bwww[ \t]+([A-Za-z0-9-]+)[ \t]+([A-Za-z]{2,24})(?![A-Za-z0-9-])""")) {
        if (it.groupValues[2].lowercase(Locale.ROOT) in commonImageTlds)
            "www." + it.groupValues[1] + "." + it.groupValues[2] else it.value
    }
    // A URL that wraps directly after a domain dot. Require an explicit URL cue.
    cleaned = cleaned.replace(Regex("""(?i)((?:https?://|www\.)[A-Za-z0-9.-]*)\.[ \t]*\r?\n[ \t]*([A-Za-z]{2,24})(?=[/?#\s,;!?)]|$)""")) {
        if (it.groupValues[2].lowercase(Locale.ROOT) in commonImageTlds)
            it.groupValues[1] + "." + it.groupValues[2] else it.value
    }
    cleaned = hostSpaced.replace(cleaned) {
        val raw = it.value
        val compact = raw.replace(Regex("""[ \t]+"""), "")
        val suffix = compact.substringAfterLast('.').lowercase(Locale.ROOT)
        if (!raw.any { it.isWhitespace() } || suffix in commonImageTlds) compact else raw
    }
    // Whitespace immediately around a slash after a recognizable host is a common OCR layout issue.
    // Join a wrapped path only if its continuation is clearly path-like (slash, dot, query or fragment).
    cleaned = cleaned.replace(Regex("""(?i)((?:https?://)?(?:[a-z0-9-]+\.)+[a-z]{2,24})[ \t]+/(?=[a-z0-9])""")) {
        it.groupValues[1] + "/"
    }
    cleaned = cleaned.replace(Regex("""(?i)((?:https?://)?(?:[a-z0-9-]+\.)+[a-z]{2,24}/)[ \t\r\n]+([a-z0-9_.-]+(?=[/?#]))""")) {
        it.groupValues[1] + it.groupValues[2]
    }
    return cleaned
}

/** Extract complete or conservatively repaired HTTP(S) URLs. */
internal fun extractImageUrls(text: String): List<String> {
    val cleaned = repairImageText(text)
    val found = linkedSetOf<String>()
    for (match in candidatePattern.findAll(cleaned)) {
        val next = cleaned.getOrNull(match.range.last + 1)
        if (next != null && (next.isLetterOrDigit() && next.code < 128 || next == '@' || next == '_')) continue
        // Do not accept an apparent suffix of a longer broken hostname.
        if (next == '.' && cleaned.getOrNull(match.range.last + 2)?.let { it.isLetterOrDigit() && it.code < 128 } == true) continue
        var raw = match.value.trimEnd('.', ',', ';', ':', '!', '?', '\'')
        while (raw.endsWith(')') && raw.count { it == ')' } > raw.count { it == '(' }) raw = raw.dropLast(1)
        while (raw.endsWith(']') && raw.count { it == ']' } > raw.count { it == '[' }) raw = raw.dropLast(1)
        val hasScheme = raw.startsWith("https://", true) || raw.startsWith("http://", true)
        if (!hasScheme) raw = "https://" + raw
        val uri = runCatching { URI(raw) }.getOrNull() ?: continue
        val host = uri.host?.lowercase(Locale.ROOT) ?: continue
        if (uri.userInfo != null || '.' !in host || uri.port > 65535 || uri.port == 0) continue
        if (host.split('.').any { it.isEmpty() || it.length > 63 || it.startsWith('-') || it.endsWith('-') }) continue
        val scheme = uri.scheme.lowercase(Locale.ROOT)
        val authority = host + if (uri.port >= 0) ":" + uri.port else ""
        val suffix = uri.rawPath.orEmpty() + (uri.rawQuery?.let { "?$it" } ?: "") +
            (uri.rawFragment?.let { "#$it" } ?: "")
        found.add(scheme + "://" + authority + suffix)
        if (found.size >= 50) break
    }
    return found.toList()
}

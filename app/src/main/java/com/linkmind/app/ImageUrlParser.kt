package com.linkmind.app

import java.net.URI
import java.util.Locale

/** Pull only complete HTTP(S) URLs or plausible bare domains from recognized text. */
internal fun extractImageUrls(text: String): List<String> {
    val cleaned = text.replace('：', ':').replace('／', '/').replace('．', '.')
        .replace(Regex("""(?i)\b(https?)\s*:\s*/\s*/\s*""")) { it.groupValues[1] + "://" }
    val candidates = Regex("""(?i)(?<![A-Za-z0-9_@./:-])(?:https?://[A-Za-z0-9.-]+(?::[0-9]{1,5})?|(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\.)+(?:xn--[A-Za-z0-9-]+|[A-Za-z]{2,63})(?::[0-9]{1,5})?)(?:[/?#][A-Za-z0-9._~:/?#\[\]@!$&'()*+,;=%-]*)?""")
    val found = linkedMapOf<String, String>()
    for (match in candidates.findAll(cleaned)) {
        // Don't take a prefix of a malformed hostname or email.
        val next = cleaned.getOrNull(match.range.last + 1)
        if (next != null && (next.isLetterOrDigit() && next.code < 128 || next == '@' || next == '_')) continue
        var raw = match.value.trimEnd('.', ',', ';', ':', '!', '?', '\'')
        while (raw.endsWith(')') && raw.count { it == ')' } > raw.count { it == '(' }) raw = raw.dropLast(1)
        while (raw.endsWith(']') && raw.count { it == ']' } > raw.count { it == '[' }) raw = raw.dropLast(1)
        val hasScheme = raw.startsWith("https://", true) || raw.startsWith("http://", true)
        if (!hasScheme) raw = "https://$raw"
        val uri = runCatching { URI(raw) }.getOrNull() ?: continue
        val host = uri.host?.lowercase(Locale.ROOT) ?: continue
        if (uri.userInfo != null || '.' !in host || uri.port > 65535 || uri.port == 0) continue
        if (host.split('.').any { it.isEmpty() || it.length > 63 || it.startsWith('-') || it.endsWith('-') }) continue
        val scheme = uri.scheme.lowercase(Locale.ROOT)
        val authority = host + if (uri.port >= 0) ":${uri.port}" else ""
        val suffix = uri.rawPath.orEmpty() + (uri.rawQuery?.let { "?$it" } ?: "") +
            (uri.rawFragment?.let { "#$it" } ?: "")
        val normalized = "$scheme://$authority$suffix"
        found.putIfAbsent(normalized, normalized)
        if (found.size >= 50) break
    }
    return found.values.toList()
}

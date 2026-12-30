package com.linkmind.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageUrlParserTest {
    @Test fun extractsMultipleUrlsAndKeepsPathQuery() {
        assertEquals(listOf("https://example.com/docs?a=1&b=2", "https://www.example.org"),
            extractImageUrls("网址：https://example.com/docs?a=1&b=2\n另一个 www.example.org。"))
    }
    @Test fun normalizesSchemeAndHostAndRemovesDuplicates() {
        assertEquals(listOf("https://example.com"), extractImageUrls("HTTPS://EXAMPLE.COM https://example.com example.com"))
    }
    @Test fun ignoresEmailAndUnsupportedSchemes() {
        assertEquals(emptyList<String>(), extractImageUrls("contact user@example.com ftp://example.org file:///tmp/example.com"))
    }
    @Test fun handlesFullWidthAndOcrSpaces() {
        assertEquals(listOf("https://example.com/a"), extractImageUrls("https ： ／ ／ example．com/a"))
    }
    @Test fun trimsSentencePunctuationAndKeepsBalancedParentheses() {
        assertEquals(listOf("https://example.com/wiki/Foo_(bar)", "http://example.org"),
            extractImageUrls("(https://example.com/wiki/Foo_(bar)), http://example.org."))
    }
    @Test fun rejectsMalformedHostsAndPorts() {
        assertEquals(emptyList<String>(), extractImageUrls("https://test https://-foo.com http://example.com:99999"))
    }
}

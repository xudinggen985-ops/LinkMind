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
    @Test fun repairsSeparatedDomainLabels() {
        assertEquals(listOf("https://www.example.com", "https://example.org/docs"),
            extractImageUrls("网站 www . example . com\nexample . org /docs"))
    }
    @Test fun repairsMissingSchemePunctuation() {
        assertEquals(listOf("https://example.com/a", "http://example.org"),
            extractImageUrls("h t t p s // example.com/a\nhttp:/ example.org"))
    }
    @Test fun repairsConfidentLineWraps() {
        assertEquals(listOf("https://example.com/docs/start", "https://www.example.org"),
            extractImageUrls("https://example.\ncom/\ndocs/start\nwww.example.org"))
    }
    @Test fun repairsExplicitWwwWithoutDots() {
        assertEquals(listOf("https://www.example.com"), extractImageUrls("www example com"))
    }
    @Test fun neverInventsMissingDomainSuffix() {
        assertEquals(emptyList<String>(), extractImageUrls("https://example\nwebsite example\n普通文字"))
    }
    @Test fun ignoresOcrSeparatedEmail() {
        assertEquals(emptyList<String>(), extractImageUrls("name @ example . com"))
    }
    @Test fun repairsExplicitMissingDotOrSlashes() {
        assertEquals(listOf("https://example.com", "http://example.org"),
            extractImageUrls("https://example com\nhttp:example.org"))
    }
}

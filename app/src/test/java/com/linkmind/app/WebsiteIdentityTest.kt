package com.linkmind.app

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class WebsiteIdentityTest {
    @Test fun shorteningKeepsSpecificPageAndFallsBackToHost() {
        assertEquals("GitHub", shortenWebsiteName("GitHub | Build and ship software", "https://github.com"))
        assertEquals("高考英语复习", shortenWebsiteName("高考英语复习 - 学习网站", "https://example.com/english"))
        assertEquals("Example", shortenWebsiteName("首页 | Example", "https://example.com"))
        assertEquals("example.com", shortenWebsiteName("https://www.example.com/path", "https://www.example.com/path"))
        assertEquals("AC-DC", shortenWebsiteName("AC-DC", "https://example.com"))
    }
    @Test fun customNameAndIntroductionKeepRawMetadata() {
        val link=SavedLink("https://example.com", "Study | Example", "Original metadata", listOf("学习"),alias="  我的资料  ",introduction="自己的简介")
        assertEquals("我的资料",link.displayName)
        assertEquals("自己的简介",link.displayIntroduction)
        assertEquals("Study | Example",link.title)
        assertEquals("Study",link.copy(alias=" ").displayName)
        assertEquals("Original metadata",link.copy(introduction="").displayIntroduction)
        assertEquals(listOf(link),searchLinks(listOf(link),"我的资料","全部"))
        assertEquals(listOf(link),searchLinks(listOf(link),"自己的简介","全部"))
        val saved=JSONObject().details(link)
        assertEquals(link.alias,saved.getString("alias"))
        assertEquals(link.introduction,saved.getString("introduction"))
        assertEquals(link.alias,combine(listOf(link,link.copy(alias="",introduction=""))).alias)
        assertEquals(link.introduction,combine(listOf(link.copy(alias="",introduction=""),link)).introduction)
    }
}

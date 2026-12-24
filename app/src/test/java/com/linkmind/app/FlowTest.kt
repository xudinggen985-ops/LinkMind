package com.linkmind.app

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONObject

class FlowTest {
    private val base=SavedLink("https://github.com/example","GitHub","",listOf("编程"),note="编译 APK",labels=listOf("开发"))
    private val categories=listOf(Category("编程",emptyList()),Category("其他",emptyList()))
    @Test fun partialAndCrossFieldSearch() {
        for(q in listOf("git","HUB","gthb","gihub","githbu","#开","@编","git 编译","开发 apk"))
            assertEquals(q,listOf(base),searchLinks(listOf(base),q,"全部"))
        assertTrue(searchLinks(listOf(base),"zz","全部").isEmpty())
        assertTrue(searchLinks(listOf(base),"git","其他").isEmpty())
        val cn=base.copy(title="免费英语学习资源网")
        assertEquals(listOf(cn),searchLinks(listOf(cn),"英语资源","全部"))
    }
    @Test fun sorting() {
        val pinned=base.copy(title="Learn GitHub",pinned=true)
        assertEquals(base,searchLinks(listOf(pinned,base),"github","全部").first())
    }
    @Test fun deduplication() {
        assertEquals("https://example.com/","https://EXAMPLE.com:443?utm_source=a".linkKey())
        assertEquals("https://example.com/a?id=1#x","https://example.com/a?utm_source=a&id=1#x".linkKey())
        for(suffix in listOf("A","a?id=2","a#top","a/"))
            assertNotEquals("https://example.com/a".linkKey(),"https://example.com/$suffix".linkKey())
    }
    @Test fun habitsOnlyFromDistinctManualSamples() {
        val examples=(1..3).map { base.copy(url="https://example.com/$it",title="Illustration $it",trained=true) }
        fun suggest(data:List<SavedLink>)=Habits(data).suggest("Illustration gallery","https://elsewhere.org",categories)
        assertTrue(suggest(examples.take(2)+examples.first()).isEmpty())
        assertTrue(suggest(examples.map { it.copy(trained=false) }).isEmpty())
        assertEquals(setOf("编程"),suggest(examples).keys)
        val other=examples.first().copy(url="https://other.org/4",categories=listOf("其他"))
        assertTrue("编程" in suggest(examples+other))
        assertTrue(suggest(examples+other+other.copy(url="https://other.org/5")).isEmpty())
        assertTrue("编程" in Habits(examples).suggest("Other","https://example.com/4",categories))
    }
    @Test fun mergeKeepsMetadata() {
        val result=combine(listOf(base,base.copy(note="extra",labels=listOf("app"),categories=listOf("未分类"),pinned=true)))
        assertTrue(result.pinned)
        assertEquals("编译 APK\nextra",result.note)
        assertEquals(listOf("开发","app"),result.labels)
        assertEquals(listOf("编程"),result.categories)
    }
    @Test fun backup() {
        val data=JSONObject(packData(listOf(base.copy(trained=true)),categories).toString())
        val item=data.getJSONArray("links").getJSONObject(0)
        assertEquals(base.labels,item.readLabels())
        assertEquals(base.note,item.getString("note"))
        assertTrue(item.getBoolean("trained"))
        assertTrue(JSONObject("{}").readLabels().isEmpty())
        assertEquals(2,data.getJSONArray("categories").length())
    }
}

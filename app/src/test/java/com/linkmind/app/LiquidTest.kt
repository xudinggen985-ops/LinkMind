package com.linkmind.app

import org.junit.Assert.*
import org.junit.Test
import org.json.*
import java.time.LocalDate

class LiquidTest {
    private val a=SavedLink("https://example.org/a","Art studies | A very long website slogan","desc",listOf("Art","Study"),pinned=true,note="personal",labels=listOf("Learn"))
    private val b=a.copy(url="https://example.org/b",title="Study",pinned=false)
    @Test fun archiveRoundTrip() {
        val rows=packData(listOf(a,b),emptyList()).getJSONArray("links")
        assertEquals(listOf(a,b),unpackLinks(rows))
        assertEquals(1 to 2,previewMerge(listOf(a),rows.put(rows.getJSONObject(1))))
    }
    @Test fun duplicatePolicy(){
        val other=a.copy(title="Remote",note="backup",pinned=false)
        assertEquals(a,mergeOne(a,other,1))
        assertEquals(other,mergeOne(a,other,2))
        assertTrue(mergeOne(a,other,0).pinned)
        assertTrue(mergeOne(a,other,0).note.contains("backup"))
    }
    @Test fun themeAndLimits(){
        repeat(4){ val style=Glass().preset(it)
            assertEquals(style,glassFrom(JSONObject(style.json().toString()))) }
        assertEquals(32f,glassFrom(JSONObject().put("radius",9999)).radius,0f)
    }
    @Test fun titleAndOrder(){
        assertEquals("Art studies",cleanTitle(a,true))
        assertEquals(a.title,cleanTitle(a,false))
        assertEquals(listOf(b,a),listOf(a,b).reordered(0,1))
    }
    @Test fun statusColors(){
        assertEquals(0,SiteState.OK.bucket())
        assertEquals(1,SiteState.LIMITED.bucket())
        assertEquals(2,SiteState.MISSING.bucket())
        assertEquals(3,SiteState.UNKNOWN.bucket())
    }
    @Test fun galaxyLayout(){
        val links=(0..999).map {a.copy(url=a.url+it,categories=listOf("g"+it%13,"Study"))}
        val sky=makeAtlas(links,emptyList())
        assertEquals(1000,sky.stars.size)
        assertEquals(14,sky.names.size)
        assertTrue(sky.stars.all{it.x in -.5f.. .5f && it.y in -.5f.. .5f})
        assertTrue(makeAtlas(emptyList(),emptyList()).stars.isEmpty())
    }
    @Test fun statsCountLinksOnce(){
        val stats=Totals(listOf(a,b),mapOf(a.url to Check(SiteState.OK)),LocalDate.now())
        assertEquals(2,stats.hours.sum())
        assertEquals(2,stats.days.values.sum())
        assertEquals(2,stats.tags["Art"])
        assertArrayEquals(intArrayOf(1,0,0,1),stats.states)
    }
}

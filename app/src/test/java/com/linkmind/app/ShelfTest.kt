package com.linkmind.app

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ShelfTest {
    private val a = SavedLink("https://example.org/a","Alpha","",listOf("Art"),later=true)
    private val b = a.copy(url="https://example.org/b",title="Beta",later=false,pinned=true)

    @Test fun shelvesRespectSearch() {
        val all = listOf(a,b)
        assertEquals(listOf(a), searchLinks(all.onShelf(Shelf.LATER),"Alpha","Art"))
        assertTrue(searchLinks(all.onShelf(Shelf.LATER),"","Other").isEmpty())
        assertEquals(listOf(b), all.onShelf(Shelf.PINNED))
        assertEquals(all, all.onShelf(Shelf.ALL))
    }
    @Test fun mergePreservesReadingList() {
        assertTrue(combine(listOf(a.copy(later=false),a)).later)
        assertTrue(JSONObject().details(a).getBoolean("later"))
        assertFalse(JSONObject().optBoolean("later"))
    }
    @Test fun countsDuplicatesWithinBackup() {
        val rows = JSONArray()
        listOf(a,b,b).forEach { rows.put(JSONObject().put("url",it.url)) }
        assertEquals(1 to 2, previewMerge(listOf(a),rows))
    }
}

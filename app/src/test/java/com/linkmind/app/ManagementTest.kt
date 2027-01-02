package com.linkmind.app

import org.junit.Assert.*
import org.junit.Test

class ManagementTest {
    private val first=SavedLink("https://example.com/a","Example & A","",listOf("A"),addedAt=1,visits=5,lastVisit=10)
    private val second=SavedLink("https://example.com/b","B","",listOf("B"),addedAt=2,readLater=true)
    private val cats=listOf(Category("A",listOf("one")),Category("B",listOf("two")))
    @Test fun sortingAndInactivity(){
        assertEquals(first,sortBookmarks(listOf(second,first),"frequent").first())
        assertEquals(second,sortBookmarks(listOf(first,second),"newest").first())
        assertEquals(listOf(first),inactiveBookmarks(listOf(first,second),30,100*BOOKMARK_DAY_MS))
    }
    @Test fun mergeAndUndo(){
        val merged=mergeCategories(listOf(first,second),cats,"A","B")
        assertEquals(listOf("B"),merged.first.first().categories)
        assertEquals(setOf("one","two"),merged.second.single().keywords.toSet())
        val change=changeEntry("merge",listOf(first,second),merged.first,cats,merged.second)!!
        val restored=undoChange(change,merged.first,merged.second)!!
        assertEquals(setOf(first,second),restored.first.toSet())
        assertEquals(cats.toSet(),restored.second.toSet())
        assertNull(undoChange(change,merged.first.map{it.copy(alias="changed")},merged.second))
    }
    @Test fun htmlAndPersistence(){
        assertTrue(bookmarkHtml(listOf(first,second),cats).contains("Example &amp; A"))
        assertEquals(first,first.toJson().toSavedLink())
        assertEquals("https://example.org",validBookmarkUrl("example.org"))
        assertNull(validBookmarkUrl("javascript:alert(1)"))
        assertEquals(listOf("A","B"),changedCategories(first,listOf("B"),true).categories)
    }
}

package com.linkmind.app

import org.junit.Assert.*
import org.junit.Test

class RefinementTest {
    private val categories=listOf(Category("Code",emptyList()),Category("Art",emptyList()))
    @Test fun domainEvidenceComesFirstAndNormalizesWww() {
        val hostSamples=(1..3).map { SavedLink("https://www.example.org/$it","Different $it","",listOf("Code"),trained=true) }
        val titleSamples=(1..4).map { SavedLink("https://other.org/$it","Illustration $it","",listOf("Art"),trained=true) }
        val result=Habits(hostSamples+titleSamples).suggest("Illustration gallery","https://example.org/new",categories)
        assertEquals(listOf("Code","Art"),result.keys.toList())
    }
    @Test fun neverLearnsFromUnclassifiedOrAutomaticLinks() {
        val examples=(1..4).map { SavedLink("https://example.org/$it","Illustration","",listOf("未分类"),trained=true) }
        assertTrue(Habits(examples).suggest("Illustration","https://example.org/new",categories+Category("未分类",emptyList())).isEmpty())
        assertTrue(Habits(examples.map { it.copy(categories=listOf("Art"),trained=false) }).suggest("Illustration","https://example.org/new",categories).isEmpty())
    }
}

package com.linkmind.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElasticCardDynamicsTest {
    @Test fun stretchIsBoundedAtBothRefreshRates() {
        for (hz in listOf(60, 120)) {
            val spring = ElasticCardDynamics()
            repeat(hz) {
                spring.advance(1f, 1f / hz)
                assertTrue(spring.displacement in -.24f..1.08f)
            }
            assertTrue(spring.displacement > .95f)
            var overshot = false
            repeat(hz * 2) {
                spring.advance(0f, 1f / hz)
                if (spring.displacement < -.01f) overshot = true
                assertTrue(spring.displacement in -.24f..1.08f)
            }
            assertTrue(overshot)
            assertTrue(spring.isAtRest)
            assertEquals(0f, spring.displacement, 0f)
        }
    }

    @Test fun rapidStartStopRemainsBounded() {
        val spring = ElasticCardDynamics()
        repeat(120) { i ->
            spring.advance(if (i % 6 < 3) 1f else 0f, 1f / 120f)
            assertTrue(spring.displacement in -.24f..1.08f)
        }
    }
}

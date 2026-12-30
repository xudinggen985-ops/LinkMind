package com.linkmind.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElasticCardDynamicsTest {
    private val keys = listOf("top", "middle", "bottom")

    @Test fun impactStartsAtTheEdgeAndTravelsInward() {
        val bottomWave = cardImpactWave(keys, true, 1f)
        assertEquals(0f, bottomWave.delays.getValue("bottom"), 0f)
        assertTrue(bottomWave.delays.getValue("middle") < bottomWave.delays.getValue("top"))
        val topWave = cardImpactWave(keys, false, 1f)
        assertEquals(0f, topWave.delays.getValue("top"), 0f)
        assertTrue(topWave.delays.getValue("middle") < topWave.delays.getValue("bottom"))
        assertTrue(bottomWave.at("bottom", 60f) < bottomWave.at("top", 60f))
        assertTrue(topWave.at("top", 60f) < topWave.at("bottom", 60f))
        assertEquals(1f, bottomWave.at("top", 20f), 0f)
    }

    @Test fun compressionThenReboundThenRest() {
        val wave = cardImpactWave(keys, true, .95f)
        assertTrue(wave.at("bottom", 90f) < 0f)
        assertTrue(wave.at("bottom", 190f) > 0f)
        assertEquals(0f, wave.at("bottom", 315f), 0f)
        assertTrue(wave.at("top", 90f) > wave.at("bottom", 90f))
        for (key in keys) {
            assertEquals(0f, wave.at(key, wave.durationMs), 0f)
        }
    }

    @Test fun ongoingScrollHoldsStretchAndMidListStopDoesNotPulse() {
        for (hz in listOf(60, 120)) {
            var value = 0f
            repeat(hz) { value = approachStretch(value, true, 1f/hz) }
            assertTrue(value > .99f)
            repeat(hz) {
                val previous = value
                value = approachStretch(value, false, 1f/hz)
                assertTrue(value in 0f..previous)
            }
            assertEquals(0f, value, 0f)
        }
    }
}

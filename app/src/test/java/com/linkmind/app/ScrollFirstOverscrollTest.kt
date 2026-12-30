package com.linkmind.app

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollFirstOverscrollTest {
    @Test fun reverseDragMovesListBeforeReleasingStretch() {
        val delta = Offset(0f, 30f)
        val events = mutableListOf<String>()
        var listCalls = 0
        val result = dispatchScrollFirst(
            delta,
            { input -> listCalls++; events += "list"; assertEquals(delta, input); input },
            { true },
            { movement, visualScroll ->
                events += "release"
                // Native stretch may consume all the movement before its callback.
                assertEquals(delta, movement)
                visualScroll(Offset.Zero)
                movement
            }
        )
        assertEquals(listOf("list", "release"), events)
        assertEquals(1, listCalls)
        assertEquals(delta, result)
    }

    @Test fun onlyUnconsumedDistancePullsAtEdge() {
        val result = dispatchScrollFirst(
            Offset(0f, -50f), { Offset(0f, -20f) }, { false },
            { remaining, consume ->
                assertEquals(Offset(0f, -30f), remaining)
                assertEquals(Offset.Zero, consume(remaining))
                remaining
            }
        )
        assertEquals(Offset(0f, -50f), result)
    }

    @Test fun normalScrollDoesNotInvokeRenderer() {
        val delta = Offset(0f, 20f)
        assertEquals(delta, dispatchScrollFirst(delta, { it }, { false }) { _, _ ->
            error("Visual effect should not receive fully consumed motion")
        })
    }
}

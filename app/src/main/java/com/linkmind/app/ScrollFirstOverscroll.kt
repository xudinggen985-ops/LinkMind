@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.linkmind.app

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity

/**
 * The list consumes the full incoming delta exactly once before overscroll sees the
 * remainder. If the old edge is still stretched, feed the already-consumed movement
 * to the platform effect so it can visually release without stealing list movement.
 */
internal fun dispatchScrollFirst(
    delta: Offset,
    performScroll: (Offset) -> Offset,
    visualActive: () -> Boolean,
    applyVisual: (Offset, (Offset) -> Offset) -> Offset
): Offset {
    val consumed = performScroll(delta)
    if (consumed != Offset.Zero && visualActive()) {
        // Dummy callback acknowledges only visual movement. Never scroll the list twice.
        applyVisual(consumed) { it }
    }
    val remaining = delta - consumed
    if (remaining == Offset.Zero) return consumed
    return consumed + applyVisual(remaining) { Offset.Zero }
}

/** Keep the real Android stretch renderer and native rebound, not a synthetic effect. */
internal class ScrollFirstOverscroll(private val native: OverscrollEffect) : OverscrollEffect by native {
    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset
    ): Offset = dispatchScrollFirst(delta, performScroll, { native.isInProgress }) { movement, consume ->
        native.applyToScroll(movement, source, consume)
    }

    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity
    ) {
        // Reverse flings get the entire velocity; only leftover velocity hits the renderer.
        val consumed = performFling(velocity)
        native.applyToFling(velocity - consumed) { Velocity.Zero }
    }
}

@Composable
internal fun rememberScrollFirstOverscroll(): OverscrollEffect? {
    val native = rememberOverscrollEffect()
    return remember(native) { native?.let(::ScrollFirstOverscroll) }
}

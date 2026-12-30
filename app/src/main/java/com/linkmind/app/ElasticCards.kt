package com.linkmind.app

import android.provider.Settings
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.exp

/** A wave has a fixed order captured at the actual boundary, not a click-like pulse on each scroll sample. */
internal data class CardImpactWave(
    val delays: Map<Any, Float>,
    val initialStretch: Float,
    val durationMs: Float
) {
    fun at(key: Any, elapsedMs: Float): Float {
        val delay = delays[key] ?: return 0f
        return impactDisplacement(initialStretch, elapsedMs - delay)
    }
}

internal fun cardImpactWave(keysInTopToBottomOrder: List<Any>, hitBottom: Boolean, initial: Float): CardImpactWave {
    val order = if (hitBottom) keysInTopToBottomOrder.asReversed() else keysInTopToBottomOrder
    val interval = if (order.size < 2) 0f else minOf(35f, 210f / (order.size - 1))
    val delays = order.mapIndexed { index, key -> key to (index * interval) }.toMap()
    return CardImpactWave(delays, initial.coerceIn(0f, 1f), 315f + (order.size - 1).coerceAtLeast(0) * interval)
}

private fun smooth(from: Float, to: Float, progress: Float): Float {
    val t = progress.coerceIn(0f, 1f)
    return from + (to - from) * (t * t * (3f - 2f * t))
}

// Hold stretch until the wave reaches the card; compress, overshoot, and settle.
internal fun impactDisplacement(initial: Float, localMs: Float): Float = when {
    localMs <= 0f -> initial
    localMs < 90f -> smooth(initial, -.78f, localMs / 90f)
    localMs < 190f -> smooth(-.78f, .34f, (localMs - 90f) / 100f)
    localMs < 245f -> smooth(.34f, -.10f, (localMs - 190f) / 55f)
    localMs < 315f -> smooth(-.10f, 0f, (localMs - 245f) / 70f)
    else -> 0f
}

internal fun approachStretch(current: Float, active: Boolean, seconds: Float): Float {
    val target = if (active) 1f else 0f
    val factor = (1f - exp((-seconds.coerceIn(0f, .035f) / if (active) .064f else .085f).toDouble()).toFloat())
    val next = current + (target - current) * factor
    return if (!active && abs(next) < .003f) 0f else next
}

internal data class ElasticCardFrame(
    val stretch: Float = 0f,
    val wave: CardImpactWave? = null,
    val elapsedMs: Float = 0f
) {
    fun deformation(key: Any): Float = wave?.at(key, elapsedMs) ?: stretch
}

internal class ElasticCardsState(private val scroll: LazyListState, val enabled: Boolean) {
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private var lastSampleNanos = 0L
    private var edgeLatch = 0 // 1: bottom, -1: top, 0: not at the boundary
    private var stretch = 0f
    private var wave: CardImpactWave? = null
    private var impactNanos = 0L
    val frame = mutableStateOf(ElasticCardFrame())

    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (!enabled) return Offset.Zero
            val delta = if (abs(consumed.y) > .05f) consumed.y else available.y
            if (abs(delta) < .05f) return Offset.Zero
            val now = System.nanoTime()
            if (wave == null && now - lastSampleNanos > 180_000_000L) edgeLatch = 0
            lastSampleNanos = now
            val towardBottom = delta < 0f
            val edge = if (towardBottom) !scroll.canScrollForward else !scroll.canScrollBackward
            val direction = if (towardBottom) 1 else -1

            if (edge) {
                // Repeated unconsumed pixels at the same edge must not start another wave.
                if (edgeLatch != direction) {
                    val visible = scroll.layoutInfo.visibleItemsInfo.sortedBy { it.index }.map { it.key }
                    // No overlap of independent waves: a new edge or reversal supersedes the old one.
                    wave = cardImpactWave(visible, towardBottom, stretch)
                    impactNanos = now
                    edgeLatch = direction
                }
            } else {
                // A new drag away from an edge immediately cancels the visual wave.
                // The native list never waits for the animation.
                if (wave != null) {
                    stretch = (frame.value.wave?.at(
                        frame.value.wave?.delays?.keys?.firstOrNull() ?: "", frame.value.elapsedMs
                    ) ?: stretch).coerceIn(0f, 1f)
                    wave = null
                }
                edgeLatch = 0
            }
            signal.trySend(Unit)
            return Offset.Zero
        }
    }

    suspend fun run() {
        if (!enabled) return
        for (ignored in signal) {
            var previousFrame = 0L
            do {
                withFrameNanos { timestamp ->
                    val dt = if (previousFrame == 0L) 1f / 60f else (timestamp - previousFrame) / 1_000_000_000f
                    previousFrame = timestamp
                    val now = System.nanoTime()
                    val currentWave = wave
                    if (currentWave != null) {
                        val elapsed = ((now - impactNanos) / 1_000_000f).coerceAtLeast(0f)
                        if (elapsed >= currentWave.durationMs) {
                            wave = null
                            stretch = 0f
                            frame.value = ElasticCardFrame()
                        } else {
                            frame.value = ElasticCardFrame(0f, currentWave, elapsed)
                        }
                    } else {
                        val active = edgeLatch == 0 && now - lastSampleNanos < 85_000_000L
                        stretch = approachStretch(stretch, active, dt)
                        frame.value = ElasticCardFrame(stretch)
                    }
                }
            } while (wave != null || stretch != 0f ||
                (edgeLatch == 0 && System.nanoTime() - lastSampleNanos < 85_000_000L))
        }
    }
}

@Composable
internal fun rememberElasticCards(scroll: LazyListState): ElasticCardsState {
    val context = LocalContext.current
    val enabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }.getOrDefault(true)
    }
    val state = remember(scroll, enabled) { ElasticCardsState(scroll, enabled) }
    LaunchedEffect(state) { state.run() }
    return state
}

internal fun Modifier.elasticCard(state: ElasticCardsState, key: Any): Modifier =
    if (!state.enabled) this else graphicsLayer {
        val deformation = state.frame.value.deformation(key)
        // Vertical-only movement, bounded to 5.8dp. No clickable/pointer changes or relayout.
        scaleY = 1f + 5.8.dp.toPx() * deformation / size.height.coerceAtLeast(1f)
    }

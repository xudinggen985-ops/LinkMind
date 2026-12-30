package com.linkmind.app

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs

// One damped spring for all visible cards. Its output is not part of item measurement.
internal class ElasticCardDynamics {
    var displacement = 0f
        private set
    private var velocity = 0f

    fun advance(target: Float, seconds: Float) {
        // Small integration steps stay stable at both 60 Hz and 120 Hz.
        val dt = seconds.coerceIn(0f, .025f)
        velocity += (290f * (target.coerceIn(0f, 1f) - displacement) - 17f * velocity) * dt
        displacement = (displacement + velocity * dt).coerceIn(-.24f, 1.08f)
        if (target == 0f && abs(displacement) < .003f && abs(velocity) < .04f) {
            displacement = 0f
            velocity = 0f
        }
    }

    val isAtRest: Boolean get() = displacement == 0f && velocity == 0f
}

internal class ElasticCardsState(private val density: Float, val enabled: Boolean) {
    private val signal = Channel<Unit>(Channel.CONFLATED)
    private val dynamics = ElasticCardDynamics()
    private var lastSampleNanos = 0L
    private var strength = 0f
    val stretch = mutableFloatStateOf(0f)

    // Passive observation: no drag / fling consumption, no pointer interception.
    val connection = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (enabled) {
                val delta = abs(consumed.y) + .85f * abs(available.y)
                if (delta > .01f) {
                    val now = System.nanoTime()
                    val interval = now - lastSampleNanos
                    val normalized = if (interval in 4_000_000L..40_000_000L)
                        (16_666_667f / interval.toFloat()).coerceIn(.5f, 2f)
                    else 1f
                    strength = (delta / density * normalized / 14f).coerceIn(0f, 1f)
                    lastSampleNanos = now
                    signal.trySend(Unit)
                }
            }
            return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (abs(consumed.y) + abs(available.y) > .01f) lastSampleNanos = 0L
            return Velocity.Zero
        }
    }

    suspend fun run() {
        if (!enabled) return
        for (ignored in signal) {
            var lastFrame = 0L
            do {
                withFrameNanos { frame ->
                    val dt = if (lastFrame == 0L) 1f / 60f else (frame - lastFrame) / 1_000_000_000f
                    lastFrame = frame
                    val fresh = System.nanoTime() - lastSampleNanos < 42_000_000L
                    val target = if (fresh) strength else 0f
                    dynamics.advance(target, dt)
                    stretch.floatValue = dynamics.displacement
                }
            } while (!dynamics.isAtRest || System.nanoTime() - lastSampleNanos < 42_000_000L)
        }
    }
}

@Composable
internal fun rememberElasticCards(): ElasticCardsState {
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val enabled = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        }.getOrDefault(true)
    }
    val state = remember(density, enabled) { ElasticCardsState(density, enabled) }
    LaunchedEffect(state) { state.run() }
    return state
}

internal fun Modifier.elasticCard(state: ElasticCardsState): Modifier =
    if (!state.enabled) this else graphicsLayer {
        val response = state.stretch.floatValue
        // Bound the TOTAL extra height to < 6dp, even for long detail cards.
        // A compact 52dp card stretches visibly without taking its neighbour's space.
        val heightChangePx = 5.4.dp.toPx() * response
        scaleY = 1f + heightChangePx / size.height.coerceAtLeast(1f)
        scaleX = 1f - .007f * response
    }

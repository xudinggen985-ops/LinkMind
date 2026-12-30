package com.linkmind.app

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// Navigation can move independently of scrolling. Short, directional, interruptible transitions.
internal fun linkMindPageMotion(forward: Boolean, compact: Boolean = false): ContentTransform {
    val direction = if (forward) 1 else -1
    val distance = if (compact) 10 else 6
    val duration = if (compact) 190 else 255
    return (slideInHorizontally(tween(duration, easing = FastOutSlowInEasing)) {
        direction * it / distance
    } + fadeIn(tween(duration - 35))) togetherWith
        (slideOutHorizontally(tween(duration - 40, easing = FastOutSlowInEasing)) {
            -direction * it / (distance * 2)
        } + fadeOut(tween(duration - 95)))
}

// Native Material interactions, never a pointerInput modifier. No per-card animation or remeasurement.
@Composable
internal fun Modifier.linkMindPressMotion(
    source: MutableInteractionSource,
    scroll: LazyListState? = null
): Modifier {
    val pressed by source.collectIsPressedAsState()
    val moving = scroll?.isScrollInProgress == true
    val target = when {
        pressed -> 0.91f
        moving -> 0.94f
        else -> 1f
    }
    val scale = animateFloatAsState(
        target, spring(dampingRatio = 0.68f, stiffness = 560f), label = "control scale"
    )
    val lift = animateFloatAsState(
        if (moving && !pressed) 4f else 0f,
        spring(dampingRatio = 0.72f, stiffness = 480f), label = "control settle"
    )
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        translationY = lift.value.dp.toPx()
    }
}

// React only to start/stop, not every list offset; draw a single header layer.
@Composable
internal fun Modifier.linkMindScrollTitle(scroll: LazyListState): Modifier {
    val moving = scroll.isScrollInProgress
    val scale = animateFloatAsState(
        if (moving) 0.965f else 1f,
        spring(dampingRatio = 0.8f, stiffness = 480f), label = "title settle"
    )
    return graphicsLayer {
        transformOrigin = TransformOrigin(0f, 0.5f)
        scaleX = scale.value
        scaleY = scale.value
    }
}

@Composable
internal fun LinkMindMotionIconButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    IconButton(onClick = onClick, modifier = Modifier.linkMindPressMotion(source),
        interactionSource = source, content = content)
}

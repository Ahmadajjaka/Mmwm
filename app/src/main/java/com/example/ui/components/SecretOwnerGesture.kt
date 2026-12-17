package com.example.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private const val MAX_INTERVAL_BETWEEN_TAPS_MS = 2_000L
private const val MAX_SWIPE_DELAY_AFTER_TAPS_MS = 3_000L

/**
 * Secret gesture modifier: requires 3 clean taps followed by a right swipe (+X direction).
 * Leaves vertical scrolling, left swipes, and single long-presses untouched without triggering.
 */
@Composable
fun Modifier.secretTripleTapRightSwipe(
    enabled: Boolean = true,
    minSwipeDistance: Dp = 24.dp,
    onTriggered: () -> Unit
): Modifier {
    if (!enabled) return this
    val haptic = LocalHapticFeedback.current
    val currentOnTriggered by rememberUpdatedState(onTriggered)
    val minSwipePx = with(LocalDensity.current) { minSwipeDistance.toPx() }

    return this.pointerInput(enabled, minSwipePx) {
        var tapCount = 0
        var lastTapTimeMs = 0L

        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val startPos = down.position
            var maxAbsDx = 0f
            var maxAbsDy = 0f
            var finalDx = 0f
            var finalDy = 0f
            var latestTimeMs = down.uptimeMillis
            var horizontalDragDetected = false
            val touchSlop = viewConfiguration.touchSlop

            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                latestTimeMs = change.uptimeMillis
                val dx = change.position.x - startPos.x
                val dy = change.position.y - startPos.y
                finalDx = dx
                finalDy = dy
                if (abs(dx) > maxAbsDx) maxAbsDx = abs(dx)
                if (abs(dy) > maxAbsDy) maxAbsDy = abs(dy)

                if (!change.pressed) {
                    val isCleanTap = !horizontalDragDetected &&
                        maxAbsDx < touchSlop &&
                        maxAbsDy < touchSlop
                    val isRightSwipe = finalDx >= minSwipePx &&
                        abs(finalDx) > abs(finalDy) * 1.2f

                    when {
                        isCleanTap -> {
                            if (latestTimeMs - lastTapTimeMs > MAX_INTERVAL_BETWEEN_TAPS_MS) {
                                tapCount = 0
                            }
                            tapCount++
                            lastTapTimeMs = latestTimeMs
                        }
                        isRightSwipe -> {
                            val withinWindow = (latestTimeMs - lastTapTimeMs) <= MAX_SWIPE_DELAY_AFTER_TAPS_MS
                            if (tapCount >= 3 && withinWindow) {
                                tapCount = 0
                                lastTapTimeMs = 0L
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentOnTriggered()
                            } else {
                                tapCount = 0
                                lastTapTimeMs = 0L
                            }
                        }
                        else -> {
                            tapCount = 0
                            lastTapTimeMs = 0L
                        }
                    }
                    break
                }

                if (abs(dx) > touchSlop && abs(dx) > abs(dy)) {
                    horizontalDragDetected = true
                    change.consume()
                }
            }
        }
    }
}

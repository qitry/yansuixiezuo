package com.yansui.writer.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.yansui.writer.R
import kotlin.math.roundToInt

private val ScrimColor = Color.Black.copy(alpha = 0.68f)
private val SpotlightPadding = 4.dp
private val SpotlightRadius = 24.dp
private val CardGap = 14.dp
private val ScreenMargin = 16.dp

/**
 * A coach-mark tour that dims the screen, cuts a hole around the real control and puts the
 * explanation next to it.
 *
 * The overlay lives in the same composition as the screen it annotates, not in a Dialog, so
 * `boundsInRoot()` coordinates from the anchors line up with the canvas. Callers capture those
 * anchors with `Modifier.onGloballyPositioned` and pass them in.
 */
@Composable
fun CoachTourOverlay(
    steps: List<TourStep>,
    anchors: Map<TourTarget, Rect>,
    onFinish: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    onStepChange: (TourStep) -> Unit = {},
) {
    if (steps.isEmpty()) return
    var index by remember { mutableIntStateOf(0) }
    val safeIndex = index.coerceIn(0, steps.lastIndex)
    val step = steps[safeIndex]
    val isLast = safeIndex >= steps.lastIndex
    val target = step.target?.let { anchors[it] }
    val density = LocalDensity.current
    val paddingPx = with(density) { SpotlightPadding.toPx() }
    val radiusPx = with(density) { SpotlightRadius.toPx() }
    val gapPx = with(density) { CardGap.toPx() }
    val marginPx = with(density) { ScreenMargin.toPx() }
    val strokePx = with(density) { 1.5.dp.toPx() }
    val spotlightBorder = MaterialTheme.colorScheme.outline.copy(alpha = 0.9f)

    var cardSize by remember { mutableStateOf(IntSize.Zero) }

    val currentOnStepChange by rememberUpdatedState(onStepChange)
    LaunchedEffect(safeIndex) { currentOnStepChange(step) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val screenWidth = constraints.maxWidth
        val screenHeight = constraints.maxHeight
        val cardWidth = minOf(screenWidth - marginPx * 2, with(density) { 360.dp.toPx() })
        val cardWidthDp = with(density) { cardWidth.toDp() }
        val cardHeight = if (cardSize.height > 0) cardSize.height.toFloat() else with(density) {
            240.dp.toPx()
        }

        val targetLeft = target?.left?.minus(paddingPx)
        val targetTop = target?.top?.minus(paddingPx)
        val targetRight = target?.right?.plus(paddingPx)
        val targetBottom = target?.bottom?.plus(paddingPx)

        val desiredX = if (target != null) {
            ((targetLeft!! + targetRight!!) / 2f - cardWidth / 2f)
                .coerceIn(marginPx, screenWidth - cardWidth - marginPx)
        } else {
            (screenWidth - cardWidth) / 2f
        }
        val below = targetBottom?.plus(gapPx) ?: (screenHeight - cardHeight - marginPx * 2)
        val above = targetTop?.minus(gapPx + cardHeight) ?: below
        val desiredY = when {
            target == null -> screenHeight - cardHeight - marginPx * 2
            below + cardHeight + marginPx <= screenHeight -> below
            above >= marginPx -> above
            else -> screenHeight - cardHeight - marginPx * 2
        }
        val animatedOffset by animateIntOffsetAsState(
            targetValue = IntOffset(desiredX.roundToInt(), desiredY.roundToInt()),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "coachTourCardOffset"
        )

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent().changes.forEach { it.consume() }
                        }
                    }
                }
        ) {
            if (target == null) {
                drawRect(ScrimColor)
                return@Canvas
            }
            val left = (target.left - paddingPx).coerceIn(0f, size.width)
            val top = (target.top - paddingPx).coerceIn(0f, size.height)
            val right = (target.right + paddingPx).coerceIn(0f, size.width)
            val bottom = (target.bottom + paddingPx).coerceIn(0f, size.height)
            // Four rectangles rather than a clear-blend hole: no offscreen layer, no blend mode
            // support question, and the same undimmed target on every device.
            drawRect(ScrimColor, topLeft = Offset.Zero, size = Size(size.width, top))
            drawRect(
                ScrimColor,
                topLeft = Offset(0f, bottom),
                size = Size(size.width, (size.height - bottom).coerceAtLeast(0f))
            )
            drawRect(
                ScrimColor,
                topLeft = Offset(0f, top),
                size = Size(left, (bottom - top).coerceAtLeast(0f))
            )
            drawRect(
                ScrimColor,
                topLeft = Offset(right, top),
                size = Size((size.width - right).coerceAtLeast(0f), (bottom - top).coerceAtLeast(0f))
            )
            drawRoundRect(
                color = spotlightBorder,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(radiusPx),
                style = Stroke(width = strokePx)
            )
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            shadowElevation = 10.dp,
            modifier = Modifier
                .offset { animatedOffset }
                .width(cardWidthDp)
                .onSizeChanged { cardSize = it }
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                AnimatedContent(
                    targetState = safeIndex,
                    transitionSpec = {
                        (fadeIn() + slideInHorizontally { it / 5 }) togetherWith
                            (fadeOut() + slideOutHorizontally { -it / 5 })
                    },
                    label = "coachTourStep"
                ) { visibleIndex ->
                    val visible = steps[visibleIndex.coerceIn(0, steps.lastIndex)]
                    Column {
                        Text(
                            text = stringResource(
                                R.string.tour_step,
                                visibleIndex + 1,
                                steps.size
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = visible.title,
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = visible.body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onSkip) {
                        Text(stringResource(R.string.tour_skip))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (safeIndex > 0) {
                        TextButton(onClick = { index = safeIndex - 1 }) {
                            Text(stringResource(R.string.onboarding_previous))
                        }
                    }
                    Button(onClick = {
                        if (isLast) onFinish() else index = safeIndex + 1
                    }) {
                        Text(
                            stringResource(
                                if (isLast) R.string.tour_done else R.string.onboarding_next
                            )
                        )
                    }
                }
            }
        }
    }
}

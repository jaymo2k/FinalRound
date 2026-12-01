package com.finalround.ui.common

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

/** Scroll position in pixels: [offset] into [content], of which [viewport] is visible. */
data class ScrollMetrics(val offset: Float, val viewport: Float, val content: Float) {
    val canScroll: Boolean get() = content > viewport && viewport > 0f
}

/** Exact metrics for a plain scroll container. */
fun ScrollState.metrics(): ScrollMetrics =
    ScrollMetrics(value.toFloat(), viewportSize.toFloat(), (maxValue + viewportSize).toFloat())

/**
 * Estimated metrics for a lazy list, assuming items not on screen are the average size of the
 * visible ones. Exact for lists of uniformly sized rows, which is what the score grid has.
 */
fun LazyListState.metrics(): ScrollMetrics? {
    val info = layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty()) return null
    val average = visible.sumOf { it.size }.toFloat() / visible.size
    val viewport = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
    val content = average * info.totalItemsCount + info.beforeContentPadding + info.afterContentPadding
    val offset = firstVisibleItemIndex * average + firstVisibleItemScrollOffset
    return ScrollMetrics(offset, viewport, content)
}

/**
 * A visible, draggable scrollbar. Dragging anywhere on the track moves the content
 * proportionally through [onScrollBy] (content pixels). Draws nothing when the content fits.
 *
 * It is a visual aid only and hidden from accessibility services: the content it controls is
 * already scrollable by swipes and by screen-reader scroll actions.
 */
@Composable
fun Scrollbar(
    metrics: ScrollMetrics?,
    orientation: Orientation,
    onScrollBy: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val vertical = orientation == Orientation.Vertical
    var trackPx by remember { mutableIntStateOf(0) }
    val currentMetrics by rememberUpdatedState(metrics)
    val currentOnScrollBy by rememberUpdatedState(onScrollBy)
    val dragState = rememberDraggableState { delta ->
        val m = currentMetrics ?: return@rememberDraggableState
        if (trackPx > 0 && m.canScroll) currentOnScrollBy(delta * m.content / trackPx)
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val thumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)

    Box(
        modifier = modifier
            .onSizeChanged { trackPx = if (vertical) it.height else it.width }
            .clearAndSetSemantics { }
            .draggable(dragState, orientation)
            .drawBehind {
                val m = metrics ?: return@drawBehind
                if (!m.canScroll) return@drawBehind
                val length = if (vertical) size.height else size.width
                val breadth = if (vertical) size.width else size.height
                val minThumb = MIN_THUMB.toPx().coerceAtMost(length)
                val thumbLength = (length * m.viewport / m.content).coerceIn(minThumb, length)
                val progress = (m.offset / (m.content - m.viewport)).coerceIn(0f, 1f)
                val thumbStart = (length - thumbLength) * progress
                val inset = breadth / 4
                val radius = CornerRadius(breadth / 2)

                drawRoundRect(trackColor, cornerRadius = radius)
                drawRoundRect(
                    color = thumbColor,
                    topLeft = if (vertical) Offset(inset, thumbStart) else Offset(thumbStart, inset),
                    size = if (vertical) {
                        Size(breadth - 2 * inset, thumbLength)
                    } else {
                        Size(thumbLength, breadth - 2 * inset)
                    },
                    cornerRadius = radius,
                )
            },
    )
}

/** Thickness to give a [Scrollbar]. */
val SCROLLBAR_THICKNESS = 12.dp

private val MIN_THUMB = 24.dp

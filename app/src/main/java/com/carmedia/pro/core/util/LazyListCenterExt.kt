package com.carmedia.pro.core.util

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Smoothly centers the item at [targetIndex] in the middle of a vertical LazyColumn.
 */
suspend fun centerOnItem(state: LazyListState, targetIndex: Int) {
    if (targetIndex < 0) return
    val totalCount = state.layoutInfo.totalItemsCount
    if (totalCount == 0 || targetIndex >= totalCount) return

    val viewportHeight = state.layoutInfo.viewportEndOffset - state.layoutInfo.viewportStartOffset
    if (viewportHeight <= 0) return
    val viewportCenter = viewportHeight / 2

    // Look for target in visible items
    var visibleItem = state.layoutInfo.visibleItemsInfo.find { it.index == targetIndex }
    if (visibleItem == null) {
        val approxItemHeight = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 65
        val itemsInHalf = (viewportCenter / approxItemHeight).coerceAtLeast(1)
        val initialScrollIndex = (targetIndex - itemsInHalf).coerceAtLeast(0)
        state.scrollToItem(initialScrollIndex)
        delay(20L)
        visibleItem = state.layoutInfo.visibleItemsInfo.find { it.index == targetIndex }
    }

    if (visibleItem != null) {
        val itemCenter = visibleItem.offset + visibleItem.size / 2
        val diff = itemCenter - viewportCenter
        if (abs(diff) > 4) {
            state.animateScrollBy(diff.toFloat())
        }
    }
}

/**
 * Smoothly centers the item at [targetIndex] in the middle of a horizontal LazyRow.
 */
suspend fun centerOnItemHorizontal(state: LazyListState, targetIndex: Int) {
    if (targetIndex < 0) return
    val totalCount = state.layoutInfo.totalItemsCount
    if (totalCount == 0 || targetIndex >= totalCount) return

    val viewportWidth = state.layoutInfo.viewportEndOffset - state.layoutInfo.viewportStartOffset
    if (viewportWidth <= 0) return
    val viewportCenter = viewportWidth / 2

    var visibleItem = state.layoutInfo.visibleItemsInfo.find { it.index == targetIndex }
    if (visibleItem == null) {
        val approxItemWidth = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 140
        val itemsInHalf = (viewportCenter / approxItemWidth).coerceAtLeast(1)
        val initialScrollIndex = (targetIndex - itemsInHalf).coerceAtLeast(0)
        state.scrollToItem(initialScrollIndex)
        delay(20L)
        visibleItem = state.layoutInfo.visibleItemsInfo.find { it.index == targetIndex }
    }

    if (visibleItem != null) {
        val itemCenter = visibleItem.offset + visibleItem.size / 2
        val diff = itemCenter - viewportCenter
        if (abs(diff) > 4) {
            state.animateScrollBy(diff.toFloat())
        }
    }
}

/**
 * Smoothly centers the item at [targetIndex] in the middle of a LazyHorizontalGrid (2 rows).
 */
suspend fun centerOnGridItemHorizontal(state: androidx.compose.foundation.lazy.grid.LazyGridState, targetIndex: Int) {
    if (targetIndex < 0) return
    val totalCount = state.layoutInfo.totalItemsCount
    if (totalCount == 0 || targetIndex >= totalCount) return

    val viewportWidth = state.layoutInfo.viewportEndOffset - state.layoutInfo.viewportStartOffset
    if (viewportWidth <= 0) return
    val viewportCenter = viewportWidth / 2

    var visibleItem = state.layoutInfo.visibleItemsInfo.find { it.index == targetIndex }
    if (visibleItem == null) {
        val approxItemWidth = state.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.width ?: 140
        val itemsInHalf = (viewportCenter / approxItemWidth).coerceAtLeast(1) * 2
        val initialScrollIndex = (targetIndex - itemsInHalf).coerceAtLeast(0)
        state.scrollToItem(initialScrollIndex)
        delay(20L)
        visibleItem = state.layoutInfo.visibleItemsInfo.find { it.index == targetIndex }
    }

    if (visibleItem != null) {
        val itemCenter = visibleItem.offset.x + visibleItem.size.width / 2
        val diff = itemCenter - viewportCenter
        if (abs(diff) > 4) {
            state.animateScrollBy(diff.toFloat())
        }
    }
}

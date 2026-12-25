package io.github.fate_grand_automata.ui.drag_sort

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

data class DragSortItemStyle(val backgroundColor: Color, val contentColor: Color, val text: String)

/**
 * A horizontal row of labelled chips that the user reorders by dragging one sideways. Dragging
 * writes the new order straight into [items].
 *
 * [key] has to be stable per item, since it is what identifies an item across a move. It does
 * not have to be unique - see [uniqueKeys].
 *
 * Dragging starts on a long press. A plain swipe has to stay free for the row's own scrolling,
 * or items that start off-screen can never be brought into view to be dragged at all. The item
 * being dragged shrinks and vibrates, since the long press is otherwise invisible.
 *
 * @param fillWidth Splits the width evenly between the items instead of scrolling, so that every
 * item stays in view while dragging. Only suits rows with a few short labels.
 * @param onClick Called with the index of a tapped item. Tapping does nothing when it is null.
 */
@Composable
fun <T> DragSort(
    items: SnapshotStateList<T>,
    key: (T) -> Any,
    style: @Composable (T) -> DragSortItemStyle,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
    onClick: ((index: Int) -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    val order = remember(items, items.size) { DragSortOrder(items, key) }
    val reorderableState = androidx.compose.runtime.key(order) {
        rememberReorderableLazyListState(listState) { from, to ->
            order.move(from.index, from.key, to.index, to.key)
        }
    }
    val haptics = LocalHapticFeedback.current

    val displayed = order.rows()

    LazyRow(
        state = listState,
        userScrollEnabled = !fillWidth,
        modifier = modifier,
    ) {
        items(displayed, key = { it.first }) { (itemKey, item) ->
            ReorderableItem(reorderableState, key = itemKey) { isDragging ->
                val itemStyle = style(item)
                val inset by animateColorAsState(
                    if (isDragging) MaterialTheme.colorScheme.background else Color.Transparent,
                )

                Text(
                    text = itemStyle.text,
                    color = itemStyle.contentColor,
                    fontSize = 16.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .then(
                            if (fillWidth) {
                                Modifier.fillParentMaxWidth(1f / displayed.size)
                            } else {
                                Modifier
                            },
                        )
                        .then(
                            if (onClick != null) {
                                Modifier.clickable {
                                    val index = order.indexOf(itemKey)
                                    if (index >= 0) onClick(index)
                                }
                            } else {
                                Modifier
                            },
                        )
                        .longPressDraggableHandle(
                            onDragStarted = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            },
                            onDragStopped = {
                                haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
                            },
                        )
                        .background(itemStyle.backgroundColor)
                        /*
                         * Painted in the page colour so the chip reads as shrinking rather than
                         * gaining an outline. The cue has to stay within the chip's own bounds:
                         * the chips sit edge to edge and the dragged one is not raised above them,
                         * so a shadow or a scale would be painted over by the next chip.
                         */
                        .border(2.dp, inset)
                        .padding(horizontal = if (fillWidth) 4.dp else 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Occurrence keys belong to this editor row only. Move them with their values, even across an equal item. */
internal class DragSortOrder<T>(private val items: SnapshotStateList<T>, key: (T) -> Any) {
    private val keys = items.uniqueKeys(key).toMutableStateList()

    fun rows() = keys.toList().zip(items.toList())

    fun indexOf(itemKey: Any) = keys.indexOf(itemKey)

    fun move(fromIndex: Int, fromKey: Any, toIndex: Int, toKey: Any) {
        val from = indexOf(fromKey)
        val to = indexOf(toKey)
        if (from < 0 || to < 0 || from == to || fromIndex == toIndex) return
        // Layout indices describe the requested direction, not necessarily the current positions.
        // If the item has already crossed this target, replaying the callback would undo the move.
        if ((fromIndex < toIndex) != (from < to)) return
        Snapshot.withMutableSnapshot {
            items.add(to, items.removeAt(from))
            keys.add(to, keys.removeAt(from))
        }
    }
}

/**
 * Numbers repeats of the same key apart, so that two equal items still get one key each.
 *
 * A duplicate key crashes [LazyRow], and nothing upstream rules duplicates out: a battle config
 * is free to hold nine identical cards or repeat a team slot. Positional keys are not an option
 * instead, because a key that changes when the list is reordered ends the drag that reordered it.
 */
private fun <T> List<T>.uniqueKeys(key: (T) -> Any): List<String> {
    val occurrences = mutableMapOf<Any, Int>()

    return map { item ->
        val itemKey = key(item)
        val occurrence = occurrences.getOrElse(itemKey) { 0 }
        occurrences[itemKey] = occurrence + 1

        "$itemKey#$occurrence"
    }
}

package de.sascha.voice

import android.view.View
import android.widget.ScrollView
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.roundToInt

/** Measures the stationary slots, not the translated content following the finger. */
@Stable
internal class ShortcutReorderState(val horizontal: Boolean) {
    var draggedId by mutableStateOf<String?>(null)
        private set
    private var pointer by mutableStateOf(Offset.Zero)
    private var grabOffset = Offset.Zero
    private var startPointer = Offset.Zero
    var hasMoved = false
        private set
    var container: LayoutCoordinates? = null
    private val slots = mutableMapOf<String, LayoutCoordinates>()
    private val bounds = mutableStateMapOf<String, Rect>()

    private fun LayoutCoordinates.windowRect(): Rect = Rect(localToWindow(Offset.Zero), size.toSize())
    fun containerRect(): Rect? = container?.takeIf { it.isAttached }?.windowRect()
    fun place(id: String, coordinates: LayoutCoordinates) {
        slots[id] = coordinates
        refresh()
    }
    fun refresh() {
        slots.forEach { (id, coordinates) ->
            if (coordinates.isAttached) bounds[id] = coordinates.windowRect() else bounds.remove(id)
        }
    }
    fun begin(local: Offset, order: List<String>): Boolean {
        refresh()
        val coordinates = container?.takeIf { it.isAttached } ?: return false
        pointer = coordinates.localToWindow(local)
        val id = order.firstOrNull { bounds[it]?.contains(pointer) == true } ?: return false
        grabOffset = pointer - bounds.getValue(id).topLeft
        startPointer = pointer
        hasMoved = false
        draggedId = id
        return true
    }
    fun move(local: Offset) {
        val coordinates = container?.takeIf { it.isAttached } ?: return
        pointer = coordinates.localToWindow(local)
        if (abs(axis(pointer - startPointer)) > 2f) hasMoved = true
    }
    private fun axis(offset: Offset) = if (horizontal) offset.x else offset.y
    fun pointerAxis() = axis(pointer)
    fun proposedOrder(order: List<String>): List<String> {
        val id = draggedId ?: return order
        if (!hasMoved || id !in order || order.any { it !in bounds }) return order
        val slot = bounds.getValue(id)
        val center = axis(pointer - grabOffset) + if (horizontal) slot.width / 2 else slot.height / 2
        val rest = order.filterNot { it == id }
        val insertion = rest.count { axis(bounds.getValue(it).center) < center }
        return rest.toMutableList().apply { add(insertion, id) }
    }
    fun translation(id: String): Offset {
        if (draggedId != id) return Offset.Zero
        val slot = bounds[id] ?: return Offset.Zero
        val delta = pointer - grabOffset - slot.topLeft
        return if (horizontal) Offset(delta.x, 0f) else Offset(0f, delta.y)
    }
    fun finish() { draggedId = null; hasMoved = false }
    fun slotModifier(id: String) = Modifier
        .zIndex(if (draggedId == id) 1f else 0f)
        .onGloballyPositioned { place(id, it) }
    fun contentModifier(id: String) = Modifier.graphicsLayer {
        val delta = translation(id)
        translationX = delta.x
        translationY = delta.y
    }
}

private fun View.enclosingScrollView(): ScrollView? {
    var ancestor = parent
    while (ancestor != null) {
        if (ancestor is ScrollView) return ancestor
        ancestor = ancestor.parent
    }
    return null
}

/** One gesture owner per surface keeps the drag alive while its keyed children change positions. */
@Composable
internal fun ShortcutReorderHost(
    order: List<String>,
    horizontalScroll: ScrollState? = null,
    onBegin: () -> Boolean,
    onMove: (List<String>) -> Unit,
    onFinish: (cancelled: Boolean) -> Unit,
    content: @Composable (ShortcutReorderState) -> Unit,
) {
    val horizontal = horizontalScroll != null
    val state = remember(horizontal) { ShortcutReorderState(horizontal) }
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val currentOrder by rememberUpdatedState(order)
    val begin by rememberUpdatedState(onBegin)
    val move by rememberUpdatedState(onMove)
    val finish by rememberUpdatedState(onFinish)
    val edge = with(LocalDensity.current) { 40.dp.toPx() }
    val speed = with(LocalDensity.current) { 8.dp.toPx() }
    fun reorder() {
        val next = state.proposedOrder(currentOrder)
        if (next != currentOrder) move(next)
    }
    fun end(cancelled: Boolean) {
        if (state.draggedId != null) {
            finish(cancelled)
            state.finish()
            view.parent?.requestDisallowInterceptTouchEvent(false)
        }
    }
    DisposableEffect(state, view) { onDispose { end(true) } }
    LaunchedEffect(state.draggedId) {
        if (state.draggedId == null) return@LaunchedEffect
        val nativeScroll = if (horizontal) null else view.enclosingScrollView()
        while (state.draggedId != null) {
            withFrameNanos { }
            state.refresh()
            if (!state.hasMoved) continue
            val surface = state.containerRect() ?: continue
            val viewport = if (nativeScroll != null) {
                val location = IntArray(2)
                nativeScroll.getLocationInWindow(location)
                Rect(location[0].toFloat(), location[1].toFloat(),
                    (location[0] + nativeScroll.width).toFloat(), (location[1] + nativeScroll.height).toFloat())
            } else surface
            val start = if (horizontal) viewport.left else viewport.top
            val end = if (horizontal) viewport.right else viewport.bottom
            val at = state.pointerAxis()
            val delta = when {
                at < start + edge -> -speed * ((start + edge - at) / edge).coerceIn(0f, 1f)
                at > end - edge -> speed * ((at - end + edge) / edge).coerceIn(0f, 1f)
                else -> 0f
            }
            if (horizontalScroll != null) horizontalScroll.scrollBy(delta)
            else if (nativeScroll != null &&
                ((delta < 0 && surface.top < viewport.top) || (delta > 0 && surface.bottom > viewport.bottom))) {
                nativeScroll.scrollBy(0, delta.roundToInt())
            }
            state.refresh()
            reorder()
        }
    }
    Box(Modifier.fillMaxWidth()
        .onGloballyPositioned { state.container = it; state.refresh() }
        .pointerInput(state) {
            detectDragGesturesAfterLongPress(
                onDragStart = { local ->
                    if (state.begin(local, currentOrder)) {
                        if (begin()) {
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        } else state.finish()
                    }
                },
                onDragEnd = { end(false) },
                onDragCancel = { end(true) },
                onDrag = { change, _ ->
                    if (state.draggedId != null) {
                        change.consume()
                        state.move(change.position)
                        state.refresh()
                        reorder()
                    }
                },
            )
        }) { content(state) }
}

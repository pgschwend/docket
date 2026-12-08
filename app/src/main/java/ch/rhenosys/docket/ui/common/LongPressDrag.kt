package ch.rhenosys.docket.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope

/**
 * Long press followed by an optional drag, detected in the initial pass so that, once the long
 * press fired, children (checkboxes, clickable text) no longer receive the release as a tap.
 *
 * [onStart] returns false to ignore the gesture. [onDrag] gets the movement delta.
 */
suspend fun PointerInputScope.detectLongPressDrag(
    onStart: (Offset) -> Boolean,
    onDrag: (Offset) -> Unit,
    onEnd: () -> Unit,
    onCancel: () -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var last = down.position
        // Returns null on timeout (= long press), false if the gesture turned into something else.
        val aborted = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) return@withTimeoutOrNull false
                val c = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                if (!c.pressed || c.isConsumed) return@withTimeoutOrNull false
                if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                last = c.position
            }
            @Suppress("UNREACHABLE_CODE")
            false
        }
        if (aborted != null) return@awaitEachGesture
        if (!onStart(last)) return@awaitEachGesture
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val c = event.changes.firstOrNull { it.id == down.id }
            event.changes.forEach { it.consume() }
            if (c == null) { onCancel(); return@awaitEachGesture }
            if (!c.pressed) { onEnd(); return@awaitEachGesture }
            onDrag(c.position - last)
            last = c.position
        }
    }
}

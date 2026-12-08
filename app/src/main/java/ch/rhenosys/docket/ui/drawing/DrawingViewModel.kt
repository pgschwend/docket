package ch.rhenosys.docket.ui.drawing

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ch.rhenosys.docket.Graph
import ch.rhenosys.docket.data.Sketch
import ch.rhenosys.docket.drawing.Stroke
import ch.rhenosys.docket.drawing.StrokeCodec
import ch.rhenosys.docket.drawing.Tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pen settings survive between drawing sessions while the app runs. */
private object LastPen {
    var tool = Tool.PEN
    var color = 0xFF1F1F1F.toInt()
    var sizeIndex = 1
}

val PenColors = listOf(
    0xFF1F1F1F, 0xFF7A7A7A, 0xFFFFFFFF, 0xFFE53935, 0xFFFB8C00,
    0xFFFDD835, 0xFF43A047, 0xFF00897B, 0xFF1E88E5, 0xFF8E24AA,
).map { it.toInt() }

/** Relative stroke sizes; multiplied with a factor derived from the canvas width. */
val PenSizes = listOf(2.5f, 5f, 10f, 20f)

private data class Snapshot(val strokes: List<Stroke>, val height: Int)

class DrawingViewModel(private val graph: Graph, private val sketchId: String) : ViewModel() {

    var sketch by mutableStateOf<Sketch?>(null); private set
    var background by mutableStateOf<ImageBitmap?>(null); private set
    private var backgroundBitmap: Bitmap? = null

    var strokes by mutableStateOf<List<Stroke>>(emptyList()); private set
    var canvasHeight by mutableIntStateOf(0); private set
    var tool by mutableStateOf(LastPen.tool); private set
    var color by mutableIntStateOf(LastPen.color); private set
    var sizeIndex by mutableIntStateOf(LastPen.sizeIndex); private set

    /** Points of the stroke in progress (freehand) or start/end (shapes). */
    val currentPoints = mutableStateListOf<Offset>()
    var currentTool by mutableStateOf<Tool?>(null); private set

    private val undo = ArrayDeque<Snapshot>()
    private val redo = ArrayDeque<Snapshot>()
    var canUndo by mutableStateOf(false); private set
    var canRedo by mutableStateOf(false); private set
    private var dirty = false
    private var gestureChanged = false

    init {
        viewModelScope.launch {
            val s = graph.repo.getSketch(sketchId) ?: return@launch
            val bmp = withContext(Dispatchers.IO) { graph.media.decode(s.backgroundFile) }
            backgroundBitmap = bmp
            background = bmp?.asImageBitmap()
            strokes = withContext(Dispatchers.Default) { StrokeCodec.decode(s.strokes) }
            canvasHeight = s.height
            sketch = s
        }
    }

    private val unit: Float get() = (sketch?.width ?: Sketch.DEFAULT_WIDTH) / 1200f

    fun strokeWidth(t: Tool = tool): Float {
        val base = PenSizes[sizeIndex] * unit
        return if (t == Tool.MARKER) base * 3.5f else base
    }

    fun selectTool(t: Tool) { tool = t; LastPen.tool = t }
    fun selectColor(c: Int) {
        color = c; LastPen.color = c
        if (tool == Tool.ERASER) selectTool(Tool.PEN)
    }
    fun selectSize(i: Int) { sizeIndex = i; LastPen.sizeIndex = i }

    private fun pushUndo() {
        undo.addLast(Snapshot(strokes, canvasHeight))
        if (undo.size > 100) undo.removeFirst()
        redo.clear()
        canUndo = true; canRedo = false
    }

    fun undo() {
        val s = undo.removeLastOrNull() ?: return
        redo.addLast(Snapshot(strokes, canvasHeight))
        strokes = s.strokes; canvasHeight = s.height
        dirty = true
        canUndo = undo.isNotEmpty(); canRedo = true
    }

    fun redo() {
        val s = redo.removeLastOrNull() ?: return
        undo.addLast(Snapshot(strokes, canvasHeight))
        strokes = s.strokes; canvasHeight = s.height
        dirty = true
        canUndo = true; canRedo = redo.isNotEmpty()
    }

    // ------------------------------------------------------------ gestures

    fun onDown(p: Offset, eraserTip: Boolean, eraseRadius: Float) {
        pushUndo()
        gestureChanged = false
        val t = if (eraserTip) Tool.ERASER else tool
        currentTool = t
        currentPoints.clear()
        currentPoints.add(p)
        if (t == Tool.ERASER) erase(p, eraseRadius)
    }

    fun onMove(p: Offset, eraseRadius: Float) {
        val t = currentTool ?: return
        when {
            t == Tool.ERASER -> erase(p, eraseRadius)
            t.freehand -> {
                val last = currentPoints.lastOrNull()
                // Skip points that are too close together to keep strokes small.
                if (last == null || (last - p).getDistance() > 0.8f * unit) currentPoints.add(p)
            }
            else -> {
                if (currentPoints.size < 2) currentPoints.add(p) else currentPoints[1] = p
            }
        }
    }

    fun onUp() {
        val t = currentTool ?: return
        when {
            t == Tool.ERASER -> Unit
            t.freehand -> {
                strokes = strokes + Stroke(t, color, strokeWidth(t), currentPoints.toList())
                gestureChanged = true
            }
            currentPoints.size == 2 && (currentPoints[0] - currentPoints[1]).getDistance() > 2f -> {
                strokes = strokes + Stroke(t, color, strokeWidth(t), currentPoints.toList())
                gestureChanged = true
            }
        }
        finishGesture()
    }

    /** A second finger touched down: the started stroke is discarded. */
    fun onCancel() {
        if (currentTool == Tool.ERASER && gestureChanged) {
            finishGesture(); return
        }
        gestureChanged = false
        finishGesture()
    }

    private fun finishGesture() {
        if (gestureChanged) dirty = true else {
            // Nothing changed: drop the snapshot taken on touch down.
            undo.removeLastOrNull()
            canUndo = undo.isNotEmpty()
        }
        currentTool = null
        currentPoints.clear()
    }

    private fun erase(p: Offset, radius: Float) {
        val remaining = strokes.filterNot { it.hits(p, radius) }
        if (remaining.size != strokes.size) {
            strokes = remaining
            gestureChanged = true
        }
    }

    fun extendPage() {
        val s = sketch ?: return
        pushUndo()
        canvasHeight += (s.width * 0.75f).toInt()
        dirty = true
    }

    fun clearAll() {
        if (strokes.isEmpty()) return
        pushUndo()
        strokes = emptyList()
        dirty = true
    }

    /** Persists the drawing in the background; safe to call when leaving the screen. */
    fun save() {
        val s = sketch ?: return
        if (!dirty) return
        dirty = false
        val snapshotStrokes = strokes
        val snapshotHeight = canvasHeight
        val bg = backgroundBitmap
        graph.write { graph.repo.saveSketch(s, snapshotStrokes, snapshotHeight, bg) }
    }

    override fun onCleared() {
        save()
    }
}

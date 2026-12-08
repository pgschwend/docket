package ch.rhenosys.docket.drawing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.unit.IntSize
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

enum class Tool(val freehand: Boolean) {
    PEN(true), MARKER(true), ERASER(true), LINE(false), ARROW(false), RECT(false), ELLIPSE(false)
}

/** Paper color of every canvas, also used for exports. */
val PaperColor = Color(0xFFFFFFFF)

/**
 * One stroke in canvas coordinates. Freehand strokes keep all points, shapes keep start and end.
 */
class Stroke(
    val tool: Tool,
    val color: Int,
    val width: Float,
    val points: List<Offset>,
) {
    /** Cached path; strokes are immutable so this is safe. */
    val path: Path by lazy { buildPath(tool, points) }

    val bounds: Rect by lazy {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        points.forEach { l = minOf(l, it.x); t = minOf(t, it.y); r = maxOf(r, it.x); b = maxOf(b, it.y) }
        val pad = width
        Rect(l - pad, t - pad, r + pad, b + pad)
    }

    /** True if the stroke passes within [radius] of [p]. Used by the stroke eraser. */
    fun hits(p: Offset, radius: Float): Boolean {
        if (!bounds.inflate(radius).contains(p)) return false
        val r = radius + width / 2f
        return when (tool) {
            Tool.RECT -> {
                val a = points.first(); val c = points.last()
                val corners = listOf(a, Offset(c.x, a.y), c, Offset(a.x, c.y), a)
                corners.zipWithNext().any { (u, v) -> distToSegment(p, u, v) <= r }
            }
            Tool.ELLIPSE -> {
                val a = points.first(); val c = points.last()
                val cx = (a.x + c.x) / 2f; val cy = (a.y + c.y) / 2f
                val rx = kotlin.math.abs(c.x - a.x) / 2f; val ry = kotlin.math.abs(c.y - a.y) / 2f
                if (rx < 1f || ry < 1f) return distToSegment(p, a, c) <= r
                // Sample the outline; precise enough for erasing.
                (0..48).map { i ->
                    val ang = i / 48.0 * 2 * Math.PI
                    Offset(cx + rx * cos(ang).toFloat(), cy + ry * sin(ang).toFloat())
                }.zipWithNext().any { (u, v) -> distToSegment(p, u, v) <= r }
            }
            else -> {
                if (points.size == 1) (points[0] - p).getDistance() <= r
                else points.zipWithNext().any { (u, v) -> distToSegment(p, u, v) <= r }
            }
        }
    }
}

private fun distToSegment(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x; val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return (p - a).getDistance()
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

fun buildPath(tool: Tool, pts: List<Offset>): Path {
    val path = Path()
    if (pts.isEmpty()) return path
    when (tool) {
        Tool.LINE -> { path.moveTo(pts.first().x, pts.first().y); path.lineTo(pts.last().x, pts.last().y) }
        Tool.ARROW -> {
            val a = pts.first(); val b = pts.last()
            path.moveTo(a.x, a.y); path.lineTo(b.x, b.y)
            val len = (b - a).getDistance()
            if (len > 1f) {
                val head = (len * 0.25f).coerceIn(18f, 60f)
                val ang = atan2(b.y - a.y, b.x - a.x)
                for (d in listOf(-0.5f, 0.5f)) {
                    val x = b.x - head * cos(ang + d); val y = b.y - head * sin(ang + d)
                    path.moveTo(b.x, b.y); path.lineTo(x, y)
                }
            }
        }
        Tool.RECT -> {
            val a = pts.first(); val b = pts.last()
            path.addRect(Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y)))
        }
        Tool.ELLIPSE -> {
            val a = pts.first(); val b = pts.last()
            path.addOval(Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y)))
        }
        else -> {
            path.moveTo(pts[0].x, pts[0].y)
            if (pts.size == 1) {
                path.lineTo(pts[0].x + 0.01f, pts[0].y)
            } else {
                // Smooth the polyline with quadratic curves through segment midpoints.
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]; val cur = pts[i]
                    val mid = Offset((prev.x + cur.x) / 2f, (prev.y + cur.y) / 2f)
                    if (i == 1) path.lineTo(mid.x, mid.y) else path.quadraticTo(prev.x, prev.y, mid.x, mid.y)
                }
                path.lineTo(pts.last().x, pts.last().y)
            }
        }
    }
    return path
}

fun DrawScope.drawStroke(s: Stroke) = drawStrokePath(s.tool, s.color, s.width, s.path)

fun DrawScope.drawStrokePath(tool: Tool, color: Int, width: Float, path: Path) {
    val c = Color(color)
    when (tool) {
        Tool.MARKER -> drawPath(
            path, c.copy(alpha = 0.38f),
            style = StrokeStyle(width = width, cap = StrokeCap.Square, join = StrokeJoin.Round),
        )
        Tool.ERASER -> Unit
        else -> drawPath(
            path, c,
            style = StrokeStyle(width = width, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Draws a whole sketch in canvas coordinates: paper, optional photo and strokes. */
fun DrawScope.drawSketchContent(
    width: Int,
    height: Int,
    background: ImageBitmap?,
    strokes: List<Stroke>,
) {
    drawRect(PaperColor, size = Size(width.toFloat(), height.toFloat()))
    if (background != null) {
        // The photo fills the canvas width; the canvas may extend below it.
        val h = (background.height * (width.toFloat() / background.width)).toInt()
        drawImage(background, dstSize = IntSize(width, h))
    }
    strokes.forEach { drawStroke(it) }
}

object StrokeCodec {
    fun encode(strokes: List<Stroke>): String {
        val arr = JSONArray()
        strokes.forEach { s ->
            val pts = JSONArray()
            s.points.forEach { p ->
                pts.put(Math.round(p.x * 10) / 10.0)
                pts.put(Math.round(p.y * 10) / 10.0)
            }
            arr.put(
                JSONObject()
                    .put("t", s.tool.name)
                    .put("c", s.color)
                    .put("w", s.width.toDouble())
                    .put("p", pts)
            )
        }
        return JSONObject().put("v", 1).put("strokes", arr).toString()
    }

    fun decode(json: String?): List<Stroke> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(json).getJSONArray("strokes")
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val tool = runCatching { Tool.valueOf(o.getString("t")) }.getOrNull() ?: return@mapNotNull null
                val p = o.getJSONArray("p")
                val points = (0 until p.length() / 2).map { k ->
                    Offset(p.getDouble(2 * k).toFloat(), p.getDouble(2 * k + 1).toFloat())
                }
                Stroke(tool, o.getInt("c"), o.getDouble("w").toFloat(), points)
            }
        }.getOrDefault(emptyList())
    }
}

package ch.rhenosys.docket.drawing

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import ch.rhenosys.docket.data.Sketch
import ch.rhenosys.docket.media.MediaStore

/** Renders sketches into bitmaps, reusing the same drawing code as the on-screen canvas. */
object SketchRenderer {

    fun render(
        width: Int,
        height: Int,
        background: Bitmap?,
        strokes: List<Stroke>,
        maxWidth: Int? = null,
    ): Bitmap {
        val factor = if (maxWidth != null && width > maxWidth) maxWidth.toFloat() / width else 1f
        val outW = (width * factor).toInt().coerceAtLeast(1)
        val outH = (height * factor).toInt().coerceAtLeast(1)
        val image = ImageBitmap(outW, outH)
        val bg = background?.asImageBitmap()
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(outW.toFloat(), outH.toFloat())) {
            scale(factor, factor, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawSketchContent(width, height, bg, strokes)
            }
        }
        return image.asAndroidBitmap()
    }

    /** Full resolution rendering of a stored sketch, e.g. for sharing. */
    fun renderFull(sketch: Sketch, media: MediaStore): Bitmap {
        val bg = media.decode(sketch.backgroundFile)
        val bmp = render(sketch.width, sketch.height, bg, StrokeCodec.decode(sketch.strokes))
        bg?.recycle()
        return bmp
    }
}

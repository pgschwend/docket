package ch.rhenosys.docket.ui.common

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import ch.rhenosys.docket.R
import ch.rhenosys.docket.data.Note
import ch.rhenosys.docket.data.Sketch
import ch.rhenosys.docket.drawing.SketchRenderer
import ch.rhenosys.docket.graph
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Builds share intents for notes (text + images, or a PDF) for WhatsApp, mail and others. */
object Sharing {

    private fun safeName(title: String): String =
        title.trim().ifBlank { Res.str(R.string.note_fallback) }.replace(Regex("[^\\p{L}\\p{N} _-]"), "").take(40).trim().ifBlank { Res.str(R.string.note_fallback) }

    fun noteText(note: Note): String =
        listOf(note.title.trim(), note.body.trim()).filter { it.isNotEmpty() }.joinToString("\n\n")

    suspend fun shareNote(context: Context, note: Note, sketches: List<Sketch>) {
        val media = context.graph.media
        val uris = withContext(Dispatchers.Default) {
            sketches.mapIndexed { i, s ->
                val bmp = SketchRenderer.renderFull(s, media)
                val f = File(media.shareDir, "${safeName(note.title)}-${i + 1}.png")
                withContext(Dispatchers.IO) { FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                bmp.recycle()
                media.uriFor(f)
            }
        }
        val text = noteText(note)
        val intent = when {
            uris.isEmpty() -> Intent(Intent.ACTION_SEND).setType("text/plain")
            uris.size == 1 -> Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uris[0])
            else -> Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/png")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }
        if (text.isNotEmpty()) intent.putExtra(Intent.EXTRA_TEXT, text)
        intent.putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { Res.str(R.string.note_fallback) })
        launch(context, intent, uris, Res.str(R.string.share_note_chooser))
    }

    suspend fun shareNoteAsPdf(context: Context, note: Note, sketches: List<Sketch>) {
        val media = context.graph.media
        val file = File(media.shareDir, "${safeName(note.title)}.pdf")
        withContext(Dispatchers.Default) { writePdf(context, note, sketches, file) }
        val uri = media.uriFor(file)
        val intent = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, note.title.ifBlank { Res.str(R.string.note_fallback) })
        launch(context, intent, listOf(uri), Res.str(R.string.share_pdf_chooser))
    }

    private fun launch(context: Context, intent: Intent, uris: List<Uri>, title: String) {
        if (uris.isNotEmpty()) {
            val clip = ClipData.newRawUri(null, uris.first())
            uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            intent.clipData = clip
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** A4 PDF with title, text (paginated) and all drawings scaled to the page width. */
    private fun writePdf(context: Context, note: Note, sketches: List<Sketch>, out: File) {
        val media = context.graph.media
        val pageW = 595; val pageH = 842; val margin = 48
        val contentW = pageW - 2 * margin
        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = 0f

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            y = margin.toFloat()
        }
        newPage()

        fun drawLayout(layout: StaticLayout) {
            for (line in 0 until layout.lineCount) {
                val top = layout.getLineTop(line); val bottom = layout.getLineBottom(line)
                if (y + (bottom - top) > pageH - margin) newPage()
                val c = page!!.canvas
                c.save()
                c.translate(margin.toFloat(), y - top)
                c.clipRect(0, top, contentW, bottom)
                layout.draw(c)
                c.restore()
                y += bottom - top
            }
        }

        fun layoutOf(text: String, paint: TextPaint) =
            StaticLayout.Builder.obtain(text, 0, text.length, paint, contentW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1f)
                .build()

        if (note.title.isNotBlank()) {
            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 20f; color = Color.BLACK; typeface = Typeface.DEFAULT_BOLD
            }
            drawLayout(layoutOf(note.title.trim(), titlePaint))
            y += 12f
        }
        if (note.body.isNotBlank()) {
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11.5f; color = Color.rgb(30, 30, 30) }
            drawLayout(layoutOf(note.body.trimEnd(), bodyPaint))
            y += 16f
        }
        val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        sketches.forEach { s ->
            val bmp = SketchRenderer.render(
                s.width, s.height, media.decode(s.backgroundFile),
                ch.rhenosys.docket.drawing.StrokeCodec.decode(s.strokes), maxWidth = 1400,
            )
            var w = contentW.toFloat()
            var h = bmp.height * (w / bmp.width)
            val maxH = (pageH - 2 * margin).toFloat()
            if (h > maxH) { w *= maxH / h; h = maxH }
            if (y + h > pageH - margin) newPage()
            val left = margin + (contentW - w) / 2f
            page!!.canvas.drawBitmap(bmp, null, Rect(left.toInt(), y.toInt(), (left + w).toInt(), (y + h).toInt()), imgPaint)
            y += h + 16f
            bmp.recycle()
        }
        page?.let { doc.finishPage(it) }
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
    }
}

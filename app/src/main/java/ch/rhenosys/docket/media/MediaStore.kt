package ch.rhenosys.docket.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import ch.rhenosys.docket.data.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class ImportedImage(val fileName: String, val width: Int, val height: Int)

/**
 * Stores photos and rendered drawings in the app's private files directory.
 */
class MediaStore(private val context: Context) {

    val dir: File = File(context.filesDir, "media").apply { mkdirs() }
    private val cameraDir: File get() = File(context.cacheDir, "camera").apply { mkdirs() }
    val shareDir: File get() = File(context.cacheDir, "share").apply { mkdirs() }

    val authority: String = "${context.packageName}.files"

    fun file(name: String): File = File(dir, name)

    fun uriFor(file: File): Uri = FileProvider.getUriForFile(context, authority, file)

    /** Creates an empty file the camera app can write into and returns its content uri. */
    fun newCameraTarget(): Uri {
        val f = File(cameraDir, "${newId()}.jpg")
        return uriFor(f)
    }

    fun delete(name: String?) {
        if (name.isNullOrBlank()) return
        file(name).delete()
    }

    fun clearShareCache() {
        shareDir.listFiles()?.forEach { it.delete() }
    }

    fun clearCameraCache() {
        cameraDir.listFiles()?.forEach { it.delete() }
    }

    /**
     * Copies an image from [uri] into the media directory, applying the EXIF rotation and
     * scaling it down so the longer edge is at most [maxEdge] pixels.
     */
    suspend fun importImage(uri: Uri, maxEdge: Int = 2048): ImportedImage? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                ?: return@runCatching null

            val orientation = resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
            }
            val longEdge = maxOf(decoded.width, decoded.height)
            if (longEdge > maxEdge) {
                val s = maxEdge.toFloat() / longEdge
                matrix.postScale(s, s)
            }
            val result = if (matrix.isIdentity) decoded
            else Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)

            val name = "${newId()}.jpg"
            FileOutputStream(file(name)).use { result.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            val out = ImportedImage(name, result.width, result.height)
            if (result !== decoded) decoded.recycle()
            result.recycle()
            out
        }.getOrNull()
    }

    fun decode(name: String?): Bitmap? {
        if (name.isNullOrBlank()) return null
        val f = file(name)
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.absolutePath)
    }

    /** Writes [bitmap] as PNG into the media directory and returns the new file name. */
    fun savePng(bitmap: Bitmap, prefix: String): String {
        val name = "$prefix-${System.currentTimeMillis()}.png"
        FileOutputStream(file(name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return name
    }
}

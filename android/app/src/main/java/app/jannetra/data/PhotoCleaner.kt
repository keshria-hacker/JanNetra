package app.jannetra.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.security.MessageDigest
import kotlin.math.max

/**
 * Re-encodes a picked photo so no EXIF data (GPS, phone model, time) survives.
 * Applies the rotation first so the picture is not sideways.
 * The optional mask editor works on this local copy before any upload.
 */
class CleanPhoto(val file: File, val sha256: String)

object PhotoCleaner {
    fun clean(ctx: Context, uri: Uri): CleanPhoto? = runCatching {
        val resolver = ctx.contentResolver
        val orientation = resolver.openInputStream(uri)!!.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val src = resolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, opts) }!!
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            else -> Unit
        }
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        save(ctx, out)
    }.getOrNull()

    fun redact(ctx: Context, file: File, masks: List<Mask>): CleanPhoto? = runCatching {
        require(masks.isNotEmpty())
        val image = requireNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inMutable = true }))
        try {
            val canvas = android.graphics.Canvas(image)
            val paint = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
            masks.forEach { mask ->
                val (x1, y1, x2, y2) = mask.pixels(image.width, image.height)
                canvas.drawRect(x1.toFloat(), y1.toFloat(), x2.toFloat(), y2.toFloat(), paint)
            }
            save(ctx, image)
        } finally {
            image.recycle()
        }
    }.getOrNull()

    private fun save(ctx: Context, image: Bitmap): CleanPhoto {
        val file = File.createTempFile("upload_", ".jpg", ctx.cacheDir)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            java.security.DigestOutputStream(file.outputStream(), digest).use {
                check(image.compress(Bitmap.CompressFormat.JPEG, 85, it))
            }
            return CleanPhoto(file, digest.digest().joinToString("") { "%02x".format(it) })
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }
}

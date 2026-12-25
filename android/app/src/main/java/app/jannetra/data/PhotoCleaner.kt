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
 * Face and number plate blur is NOT done here yet. See README, phase 2.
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
        val file = File(ctx.cacheDir, "upload_${System.nanoTime()}.jpg")
        file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        val hash = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        CleanPhoto(file, hash)
    }.getOrNull()
}

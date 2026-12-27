package app.jannetra.data

import kotlin.math.ceil
import kotlin.math.floor

/** Fractions of the displayed photo, independent of screen dimensions and orientation. */
data class Mask(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun pixels(width: Int, height: Int): IntArray {
        require(width > 0 && height > 0 && right > left && bottom > top)
        // Round outwards so edge pixels under a preview mask are covered in the exported JPEG.
        return intArrayOf(floor(left * width).toInt(), floor(top * height).toInt(),
            ceil(right * width).toInt(), ceil(bottom * height).toInt())
    }

    companion object {
        fun fromDrag(x: Float, y: Float, endX: Float, endY: Float): Mask? {
            val mask = Mask(minOf(x, endX).coerceIn(0f, 1f), minOf(y, endY).coerceIn(0f, 1f),
                maxOf(x, endX).coerceIn(0f, 1f), maxOf(y, endY).coerceIn(0f, 1f))
            return mask.takeIf { it.right > it.left && it.bottom > it.top }
        }
    }
}

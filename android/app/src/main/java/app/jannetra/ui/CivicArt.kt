package app.jannetra.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform

/** Decorative, local vector illustration. All coordinates use a 300 × 146 artboard. */
@Composable
internal fun CivicArt(modifier: Modifier = Modifier, inverted: Boolean = false) {
    val ink = if (inverted) Color(0xFFCEE0CA) else Color(0xFF102E2A)
    val paper = if (inverted) Color(0xFF102E2A) else Color(0xFFF9F3DC)
    val stone = if (inverted) Color(0xFF467369) else Color(0xFFB0C8B7)
    val sky = if (inverted) Color(0xFF8AA99B) else Color(0xFF7D9C90)
    Canvas(modifier.aspectRatio(300f / 146f)) {
        val scale = size.width / 300f
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            fun rect(x: Int, y: Int, w: Int, h: Int, c: Color = ink) =
                drawRect(c, Offset(x.toFloat(), y.toFloat()), Size(w.toFloat(), h.toFloat()))
            fun triangle(x: Int, y: Int, w: Int, h: Int, c: Color) {
                drawPath(Path().apply {
                    moveTo(x.toFloat(), y.toFloat())
                    relativeLineTo(w / 2f, -h.toFloat())
                    relativeLineTo(w / 2f, h.toFloat())
                    close()
                }, c)
            }
            drawCircle(Color(0xFFE46B40), 62f, Offset(177f, 72f))
            for (i in 0..6) rect(71 + i * 4, 79 + i * 7, 178, 1, paper.copy(alpha = .35f))
            for (i in 0..2) {
                val x = 45f + i * 24
                val y = if (i == 1) 32f else 44f + i * 3
                drawPath(Path().apply {
                    moveTo(x, y)
                    relativeQuadraticTo(6f, 0f, 9f, 4f)
                    relativeQuadraticTo(3f, -6f, 10f, -6f)
                    relativeQuadraticTo(-7f, 3f, -10f, 10f)
                    close()
                }, if (inverted) Color(0xFF8AA99B) else ink)
            }
            for (side in 0..1) {
                fun wing(x: Int, w: Int) = if (side == 0) x else 300 - x - w
                for (i in 0..5) {
                    val h = listOf(29, 41, 34, 57, 49, 62)[i]
                    val x = wing(12 + 14 * i, 15)
                    rect(x, 134 - h, 15, h, sky.copy(alpha = .38f))
                    for (j in 1..3) rect(x + 3, 130 - h + j * 6, 8, 2, sky)
                }
                val x = wing(51, 55)
                rect(x, 92, 55, 42, stone)
                rect(x - 2, 89, 59, 4)
                rect(x, 94, 55, 2)
                for (i in 0..4) {
                    rect(x + 4 + i * 10, 100, 6, 24)
                    rect(x + 4 + i * 10, 100, 1, 24, paper)
                }
            }
            // Cupola, ribs, and lantern.
            rect(149, 13, 2, 16)
            rect(144, 23, 12, 9)
            triangle(141, 24, 18, 5, ink)
            rect(147, 25, 2, 6, paper)
            drawCircle(ink, 34f, Offset(150f, 66f))
            for (w in listOf(62, 50, 34, 15)) {
                drawOval(if (w == 62) stone else ink, Offset(150f - w / 2, 34f), Size(w.toFloat(), 65f))
                drawOval(if (w == 15) paper else stone, Offset(152f - w / 2, 34f), Size(w - 4f, 65f))
            }
            rect(112, 61, 76, 4)
            rect(114, 65, 72, 12, paper)
            for (x in 116..184 step 6) rect(x, 66, 4, 10)
            // Portico with deep shadows, fluted columns and stepped plinth.
            rect(93, 84, 114, 44)
            for (x in listOf(96, 112, 128, 164, 180, 196)) {
                rect(x - 2, 88, 12, 3, stone)
                rect(x, 92, 8, 32, paper)
                rect(x + 5, 92, 3, 32, stone)
                rect(x - 2, 124, 12, 3, paper)
            }
            triangle(85, 86, 130, 25, ink)
            triangle(89, 85, 122, 22, paper)
            triangle(96, 83, 108, 18, ink)
            triangle(102, 82, 96, 15, stone)
            drawCircle(ink, 5f, Offset(150f, 76f))
            drawCircle(paper, 3f, Offset(150f, 76f))
            for (i in 0..3) {
                rect(92 - 5 * i, 128 + i * 3, 116 + i * 10, 3)
                rect(93 - 5 * i, 128 + i * 3, 114 + i * 10, 1, paper)
            }
            for (x in listOf(20, 40, 58, 242, 260, 280)) {
                val y = if (x % 20 == 0) 112 else 119
                drawCircle(ink, 14f, Offset(x.toFloat(), y.toFloat()))
                drawCircle(ink, 11f, Offset(x - 5f, y - 10f))
                rect(x - 1, y, 3, 138 - y)
                rect(x, y - 4, 1, 18, sky)
            }
            rect(1, 136, 298, 2)
            rect(23, 141, 254, 1, sky)
            rect(72, 145, 156, 1, sky)
        }
    }
}

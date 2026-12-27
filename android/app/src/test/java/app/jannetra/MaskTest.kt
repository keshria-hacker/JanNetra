package app.jannetra

import app.jannetra.data.Mask
import org.junit.Assert.*
import org.junit.Test

class MaskTest {
    @Test fun bounds() {
        val box = Mask.fromDrag(.807f, .99f, .206f, .23f)!!
        assertArrayEquals(intArrayOf(20, 11, 81, 50), box.pixels(100, 50))
        assertArrayEquals(intArrayOf(0, 0, 500, 800), Mask.fromDrag(1.1f, -1f, -2f, 2f)!!.pixels(500, 800))
        assertNull(Mask.fromDrag(0f, 0f, 0f, 1f))
        assertNull(Mask.fromDrag(-2f, .1f, -1f, .4f))
    }
}

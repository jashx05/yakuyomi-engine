package li.joye.yakuyomi.engine

import org.junit.Assert.*
import org.junit.Test

class AdaptiveRemovalTest {
    private val w = 80
    private val h = 60
    private fun rgb(r: Int, g: Int, b: Int) = (0xff shl 24) or (r shl 16) or (g shl 8) or b
    private val mask = IntArray(w * h) { i ->
        if (i % w in 15..63 && i / w in 25..32) -1 else 0
    }
    private fun fixture(background: (Int, Int) -> Int): IntArray = IntArray(w * h) { i ->
        if (mask[i] != 0) rgb(0, 0, 0) else background(i % w, i / w)
    }

    @Test fun uniformWhiteBlackAndColour() {
        for (color in listOf(rgb(255,255,255), rgb(0,0,0), rgb(215,190,115))) {
            val plan = AdaptiveRemoval.classify(w, h, fixture { _, _ -> color }, mask)
            assertNotNull(plan)
            assertEquals(AdaptiveRemoval.Mode.SOLID, plan!!.mode)
            assertEquals(color, plan.color(40, 28, w, h))
        }
    }

    @Test fun linearColourGradient() {
        val plan = AdaptiveRemoval.classify(w, h, fixture { x, y -> rgb(80+x, 70+y, 90+x/2) }, mask)
        assertNotNull(plan)
        assertEquals(AdaptiveRemoval.Mode.GRADIENT, plan!!.mode)
        assertEquals(rgb(120,98,110), plan.color(40,28,w,h))
    }

    @Test fun patternAndClippedMaskRequireAot() {
        assertNull(AdaptiveRemoval.classify(w,h,fixture { x,y -> if ((x+y)%2==0) -1 else rgb(0,0,0) },mask))
        val clipped = mask.copyOf().apply { this[0] = -1 }
        assertNull(AdaptiveRemoval.classify(w,h,fixture { _,_ -> -1 },clipped))
        assertNull(AdaptiveRemoval.classify(w,h,fixture { _,_ -> -1 },IntArray(w*h)))
    }
}

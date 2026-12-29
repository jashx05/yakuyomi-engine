package li.joye.yakuyomi.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LatinTextLayoutTest {
    @Test
    fun restoresSpacesAndKeepsPunctuation() {
        assertEquals("Thanks to your advice!", joinOcrLines(listOf("Thanks", "to your", "advice", "!")))
        assertEquals("Well-being", joinOcrLines(listOf("Well-", "being")))
        assertEquals("L'acqua è fredda.", joinOcrLines(listOf("L'", "acqua è", "fredda.")))
    }

    @Test
    fun preservesCjkJoining() {
        assertEquals("こんにちは世界！", joinOcrLines(listOf("こんにちは", "世界", "！")))
        assertEquals("你好世界！", joinOcrLines(listOf("你好", "世界", "！")))
    }

    @Test
    fun wrapsWordsAndKeepsPunctuation() {
        assertEquals(listOf("Ciao,", "come", "stai?"), wrapLatinText("Ciao, come stai?", 6f, true) { it.length.toFloat() })
        assertEquals(listOf("Ciao!", "", "Come va?"), wrapLatinText("Ciao!\n\nCome va?", 12f, true) { it.length.toFloat() })
    }

    @Test
    fun prefersWholeWordsDuringSizeSearch() {
        assertEquals(listOf("straordinario!"), wrapLatinText("straordinario!", 7f, false) { it.length.toFloat() })
        assertEquals(listOf("straor-", "dinari-", "o!"), wrapLatinText("straordinario!", 7f, true) { it.length.toFloat() })
    }

    private fun metrics(size: Int): LatinMetrics = LatinMetrics(
        measure = { it.length * size * 0.55f },
        top = -size * 0.82f,
        bottom = size * 0.24f,
        lineStep = size * 1.12f,
        strokeWidth = size * 0.1f,
    )

    @Test
    fun fitsNarrowBoxWithVisibleHyphensAtNormalFontSize() {
        val layout = fitLatinText("Straordinario!", 32f, 60f, 12, 9, ::metrics)
        assertTrue(layout.lines.size > 1)
        assertTrue(layout.lines.dropLast(1).all { it.endsWith("-") })
        assertEquals("Straordinario!", layout.lines.joinToString("") { it.removeSuffix("-") })
        assertTrue(layout.width * layout.scale <= 32.001f)
        assertTrue(layout.height * layout.scale <= 60.001f)
        assertTrue(layout.size >= 9)
    }

    @Test
    fun shrinksInsteadOfOverflowingSmallBoxes() {
        for ((w, h) in listOf(14f to 14f, 80f to 18f, 6f to 6f, 0.1f to 0.1f)) {
            val layout = fitLatinText("Non possiamo assolutamente dimenticarcene!", w, h, 40, 9, ::metrics)
            assertTrue("horizontal overflow $w x $h", layout.width * layout.scale <= w + 0.001f)
            assertTrue("vertical overflow $w x $h", layout.height * layout.scale <= h + 0.001f)
            assertTrue(layout.lines.last().endsWith("!"))
        }
    }

    @Test
    fun doesNotDuplicateAnExistingHyphen() {
        assertEquals(listOf("auto-", "stima"), wrapLatinText("auto-stima", 5f, true) { it.length.toFloat() })
    }
}

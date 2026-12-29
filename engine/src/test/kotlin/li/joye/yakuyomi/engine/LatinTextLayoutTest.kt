package li.joye.yakuyomi.engine

import org.junit.Assert.assertEquals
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
}

package app.avefiles.core

import java.nio.charset.Charset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LettersTest {
    @Test fun accentedNamesStayInTheAlphabet() {
        val names = listOf("zorro", "Árbol", "ñu", "nube", "oso", "arco")
        val sorted = listOf("Árbol", "arco", "nube", "ñu", "oso", "zorro")
        assertEquals(sorted, names.sortedWith(Letters.order))
        assertEquals(sorted, names.sortedWith(NaturalOrder))
        assertEquals("A", Headings.letter("Árbol"))
        assertEquals("Ñ", Headings.letter("ñu"))
        assertEquals("Й", Headings.letter("йод"))
    }

    @Test fun searchIgnoresAccents() {
        assertTrue(Letters.contains("Canción.mp3", "cancion"))
    }

    @Test fun portugueseAndChineseSubtitlesAreNotReadAsRussian() {
        val portuguese = "Ação, coração, então não"
        assertEquals(portuguese, Subtitles.decode(portuguese.toByteArray(Charsets.ISO_8859_1), "pt"))
        val chinese = "你好，世界"
        assertEquals(chinese, Subtitles.decode(chinese.toByteArray(Charset.forName("GB18030")), "zh"))
    }
}

package app.avefiles.core

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class TurkishTest {
    @Before fun on() { Letters.turkish = true }

    @After fun off() { Letters.turkish = false }

    @Test fun oldTurkishSubtitles() {
        val text = "Işık söndü, ağaç düştü"
        assertEquals(text, Subtitles.decode(text.toByteArray(java.nio.charset.Charset.forName("windows-1254")), "tr"))
    }

    @Test fun turkishAlphabetOrder() {
        val names = listOf("iz", "çay", "ırmak", "dere", "can", "hava")
        assertEquals(listOf("can", "çay", "dere", "hava", "ırmak", "iz"), names.sortedWith(Letters.order))
    }

    @Test fun headingsKeepBothLettersI() {
        assertEquals("İ", Headings.letter("iz"))
        assertEquals("I", Headings.letter("ırmak"))
        assertEquals("Ç", Headings.letter("çay"))
    }
}

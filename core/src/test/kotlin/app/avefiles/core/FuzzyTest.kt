package app.avefiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzyTest {
    private fun found(token: String, text: String) = Fuzzy.ranges(token, text).isNotEmpty()

    @Test fun findsPartsSlipsAndShortenedWords() {
        assertTrue(found("play", "Playlists have icons"))
        assertTrue(found("vualt", "Vault categories"))
        assertTrue(found("plylist", "New playlist page"))
        assertTrue(found("equaliser", "Equalizer presets"))
    }

    @Test fun numbersStayExact() {
        assertEquals(false, found("1.73", "1.75.1-alpha"))
        assertTrue(found("1.73", "1.73.6-beta"))
    }

    @Test fun marksEveryExactPlace() {
        assertEquals(listOf(0..2, 9..11), Fuzzy.ranges("tag", "Tags and tags"))
        assertEquals(listOf("a", "b"), Fuzzy.tokens("  A   b "))
    }
}

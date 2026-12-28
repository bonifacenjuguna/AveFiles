package app.avefiles.core

import java.text.Normalizer

/** Unicode numbers put ё, á and ñ after the whole alphabet. This puts them where readers expect them. */
object Letters {
    /** Set by the app when its language is Turkish. */
    @Volatile var turkish = false

    private const val OWN_IN_TURKISH = "çğöşü"

    /** The language whose rules change the case of a letter. */
    val casing: java.util.Locale get() = if (turkish) java.util.Locale.forLanguageTag("tr") else java.util.Locale.ROOT

    /** The letter without its accent: á is a, ё is е. Other scripts, and й, are left alone. */
    private fun base(c: Char): Char = when {
        c == 'ё' -> 'е'
        c == 'Ё' -> 'Е'
        c in '\u00C0'..'\u024F' -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first()
        else -> c
    }

    private fun fold(text: String) = buildString(text.length) { text.forEach { append(base(it)) } }

    /** A search that ignores case and accents: "елка" finds "Ёлка", "cancion" finds "Canción". */
    fun contains(name: String, query: String): Boolean {
        val folded = fold(name)
        // Every word must be there, in any order: "2024 report" finds "Report final 2024".
        return fold(query).split(' ').all { folded.contains(it, ignoreCase = true) }
    }

    /** Where a character sorts. Accented letters sit with their base; ё and ñ are letters after е and n. */
    fun rank(c: Char): Int {
        val small = if (turkish && c == 'I') 'ı' else c.lowercaseChar()
        // Dotless ı comes just before i, after h.
        if (turkish && small == 'ı') return 'i'.code * 2 - 1
        val own = small == 'ё' || small == 'ñ' || (turkish && small in OWN_IN_TURKISH)
        val plain = when (small) {
            'ё' -> 'е'
            'ñ' -> 'n'
            else -> base(small)
        }
        return plain.code * 2 + if (own) 1 else 0
    }

    /** Order by name, ignoring case. */
    val order = Comparator<String> { a, b ->
        var i = 0
        while (i < a.length && i < b.length && rank(a[i]) == rank(b[i])) i++
        if (i < a.length && i < b.length) rank(a[i]).compareTo(rank(b[i])) else a.length.compareTo(b.length)
    }

    /** The heading letter: Á is listed under A, while Ñ and Ё keep their own. */
    fun heading(c: Char): Char {
        val big = if (turkish && c == 'i') 'İ' else c.uppercaseChar()
        val own = big == 'Ñ' || big == 'Ё' || (turkish && (big == 'İ' || big.lowercaseChar() in OWN_IN_TURKISH))
        return if (own) big else base(big)
    }
}

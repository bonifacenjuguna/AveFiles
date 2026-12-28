package app.avefiles.core

import java.text.Normalizer

/** Unicode numbers put ё, á and ñ after the whole alphabet. This puts them where readers expect them. */
object Letters {
    /** The letter without its accent: á is a, ё is е. Other scripts, and й, are left alone. */
    private fun base(c: Char): Char = when {
        c == 'ё' -> 'е'
        c == 'Ё' -> 'Е'
        c in '\u00C0'..'\u024F' -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first()
        else -> c
    }

    private fun fold(text: String) = buildString(text.length) { text.forEach { append(base(it)) } }

    /** A search that ignores case and accents: "елка" finds "Ёлка", "cancion" finds "Canción". */
    fun contains(name: String, query: String) = fold(name).contains(fold(query), ignoreCase = true)

    /** Where a character sorts. Accented letters sit with their base; ё and ñ are letters after е and n. */
    fun rank(c: Char): Int {
        val small = c.lowercaseChar()
        val own = small == 'ё' || small == 'ñ'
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
    fun heading(c: Char): Char = c.uppercaseChar().let { if (it == 'Ñ' || it == 'Ё') it else base(it) }
}

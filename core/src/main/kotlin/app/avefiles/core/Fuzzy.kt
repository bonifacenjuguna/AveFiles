package app.avefiles.core

/** Forgiving word search: parts of words, shortened words and small typing slips all count. */
object Fuzzy {
    fun tokens(query: String): List<String> = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** Where [token] (lower case) is found in [text]; empty when it is not. */
    /**
     * Whether a name is a near miss for what was typed: every word must be found, slips allowed.
     * Long pastes are never guessed at, and neither are short words or numbers (see [ranges]).
     */
    fun close(query: String, name: String): Boolean {
        val words = tokens(query)
        return query.length <= 60 && words.size in 1..6 && words.all { ranges(it, name).isNotEmpty() }
    }

    fun ranges(token: String, text: String): List<IntRange> {
        val low = text.lowercase()
        // A letter that changes length in lower case would shift every position after it.
        if (token.isEmpty() || low.length != text.length) return emptyList()
        val exact = generateSequence(low.indexOf(token).takeIf { it >= 0 }) { at ->
            low.indexOf(token, at + token.length).takeIf { it >= 0 }
        }.map { it until it + token.length }.toList()
        // Numbers are never guessed at: 1.73 must not find 1.75.
        if (exact.isNotEmpty() || token.length < 4 || token.any { it.isDigit() }) return exact
        return Regex("[^\\s,.;:()/\"-]+").findAll(low).filter { it.value.length <= 40 && near(token, it.value) }.map { it.range }.toList()
    }

    private fun near(token: String, word: String): Boolean {
        val slips = if (token.length >= 7) 2 else 1
        if (distance(token, word) <= slips) return true
        // A slip while the word is still being typed.
        if (token.length >= 5 && word.length > token.length && distance(token, word.take(token.length)) <= slips) return true
        // Letters left out, as in "plylist".
        if (word.first() != token.first() || token.length * 2 < word.length) return false
        var at = 0
        for (letter in word) if (at < token.length && letter == token[at]) at++
        return at == token.length
    }

    /** Edits between two words, counting two swapped neighbours as one. */
    private fun distance(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }
}

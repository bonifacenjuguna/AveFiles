package app.avefiles.core

/** What a search line means: "videos 100mb today" asks for large new videos. */
data class SmartQuery(
    val raw: String,
    val words: String,
    val kind: FileKind?,
    val minSize: Long,
    val since: Long,
    val until: Long,
    /** The parts that were understood, to show under the search field. */
    val terms: List<String>,
) {
    /** A file whose name holds the whole line is always found, so no name can be hidden by a keyword. */
    fun matches(name: String, isFolder: Boolean, size: Long, modified: Long): Boolean {
        if (Letters.contains(name, raw)) return true
        if (terms.isEmpty()) return false
        if ((kind != null || minSize > 0) && isFolder) return false
        return (kind == null || FileKinds.of(name) == kind) && size >= minSize &&
            (since == 0L || modified in since until until) && (words.isEmpty() || Letters.contains(name, words))
    }

    companion object {
        private val SIZE = Regex(">?(\\d{1,6}(?:[.,]\\d{1,2})?)(kb|mb|gb)")

        /** [kinds] and [days] are keyed by lower-case words in any language; a day is its start and end. */
        fun read(line: String, kinds: Map<String, FileKind>, days: Map<String, Pair<Long, Long>>): SmartQuery {
            var kind: FileKind? = null
            var minSize = 0L
            var day: Pair<Long, Long>? = null
            val words = mutableListOf<String>()
            val terms = mutableListOf<String>()
            for (word in line.trim().split(' ').filter { it.isNotEmpty() }) {
                val low = word.lowercase(Letters.casing)
                val size = SIZE.matchEntire(word.lowercase())
                val asKind = kinds[low]
                val asDay = days[low]
                if (size != null) {
                    val unit = when (size.groupValues[2]) { "kb" -> 1L shl 10; "mb" -> 1L shl 20; else -> 1L shl 30 }
                    minSize = (size.groupValues[1].replace(',', '.').toDouble() * unit).toLong()
                    terms += "≥ " + word.removePrefix(">")
                } else if (asKind != null) {
                    kind = asKind
                    terms += word
                } else if (asDay != null) {
                    day = asDay
                    terms += word
                } else {
                    words += word
                }
            }
            return SmartQuery(line.trim(), words.joinToString(" "), kind, minSize, day?.first ?: 0L, day?.second ?: 0L, terms)
        }
    }
}

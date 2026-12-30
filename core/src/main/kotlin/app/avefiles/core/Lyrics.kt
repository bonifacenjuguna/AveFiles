package app.avefiles.core

/** One sung line. [at] is in milliseconds, or -1 when the words carry no timing. */
data class LyricLine(val at: Int, val text: String)

/** Reads LRC (also with word timings), SRT, VTT, TTML and plain text. */
object Lyrics {
    private val stamp = Regex("\\[(\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?)]")
    private val cue = Regex("([\\d:.,]+)\\s*-->")
    private val paragraph = Regex("<p\\b[^>]*?\\bbegin=\"([^\"]+)\"[^>]*>(.*?)</p>", RegexOption.DOT_MATCHES_ALL)
    private val markup = Regex("<[^>]*>")

    fun timed(lines: List<LyricLine>) = lines.isNotEmpty() && lines.all { it.at >= 0 }

    fun parse(raw: String): List<LyricLine> {
        val text = raw.removePrefix("\uFEFF").replace("\r", "")
        if (paragraph.containsMatchIn(text)) {
            return paragraph.findAll(text).map { LyricLine(millis(it.groupValues[1]), clean(it.groupValues[2])) }.toList()
        }
        if (cue.containsMatchIn(text)) {
            return text.split(Regex("\n\\s*\n")).mapNotNull { block ->
                val rows = block.trim().lines()
                val i = rows.indexOfFirst { cue.containsMatchIn(it) }
                if (i < 0) null else LyricLine(millis(cue.find(rows[i])!!.groupValues[1]), clean(rows.drop(i + 1).joinToString(" ")))
            }
        }
        if (stamp.containsMatchIn(text)) {
            val shift = Regex("\\[offset:\\s*([+-]?\\d+)]").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            // A line may carry several stamps: a chorus written once.
            return text.lines().flatMap { row ->
                val words = clean(row.replace(stamp, ""))
                stamp.findAll(row).map { LyricLine((millis(it.groupValues[1]) - shift).coerceAtLeast(0), words) }.toList()
            }.sortedBy { it.at }
        }
        return text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { LyricLine(-1, it) }
    }

    fun write(lines: List<LyricLine>): String = lines.joinToString("\n") {
        if (it.at < 0) it.text else "[%02d:%02d.%02d]%s".format(java.util.Locale.ROOT, it.at / 60000, it.at / 1000 % 60, it.at / 10 % 100, it.text)
    }

    private fun clean(s: String) = s.replace(markup, "").replace("&apos;", "'").replace("&quot;", "\"")
        .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").trim()

    private fun millis(time: String): Int {
        val seconds = time.removeSuffix("s").replace(',', '.').split(':')
            .fold(0.0) { sum, part -> sum * 60 + (part.toDoubleOrNull() ?: 0.0) }
        return Math.round(seconds * 1000).toInt()
    }
}

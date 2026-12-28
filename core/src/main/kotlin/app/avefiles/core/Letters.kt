package app.avefiles.core

/** Russian writes ё and е almost interchangeably, so search and sorting treat them as neighbours. */
object Letters {
    private fun fold(text: String) = text.replace('ё', 'е').replace('Ё', 'Е')

    /** A search that ignores case, and finds "Ёлка" when "елка" is typed. */
    fun contains(name: String, query: String) = fold(name).contains(fold(query), ignoreCase = true)

    /** For sorting by name: Unicode puts ё after я, the alphabet puts it after е. */
    fun sortKey(name: String) = name.lowercase().replace("ё", "е\uFFFF")
}

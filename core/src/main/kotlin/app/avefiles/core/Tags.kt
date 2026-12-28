package app.avefiles.core

/** [colour] is an index into the app's tag colours, so the core needs no colour type. */
data class Tag(val id: Long, val name: String, val colour: Int)

/**
 * A search worth repeating. Every filled part must match. [folder] limits it to one folder
 * and everything inside; [days] to files changed that recently (0 is any time).
 */
data class SavedSearch(
    val id: Long,
    val name: String,
    val query: String = "",
    val kind: FileKind? = null,
    val tags: Set<Long> = emptySet(),
    val folder: String = "",
    val days: Int = 0,
) {
    /** True when it would list every file, which is not a search. */
    val empty get() = query.isBlank() && kind == null && tags.isEmpty() && folder.isEmpty() && days == 0

    private fun criteria() = copy(id = 0, name = "", query = query.trim().lowercase())

    fun sameAs(other: SavedSearch) = criteria() == other.criteria()

    fun matches(path: String, name: String, modified: Long, tagged: Set<Long>, now: Long): Boolean =
        (kind == null || FileKinds.of(name) == kind) &&
            tagged.containsAll(tags) &&
            (folder.isEmpty() || path.startsWith("$folder/")) &&
            (days == 0 || modified >= now - days * DAY) &&
            matchesText(name, query)

    companion object {
        private const val DAY = 86_400_000L

        /** Words in any order, ignoring accents. A word such as ".pdf" means that file type. */
        fun matchesText(name: String, query: String): Boolean = query.trim().split(' ').filter { it.isNotEmpty() }.all { word ->
            if (word.length > 1 && word.startsWith(".")) FileKinds.extensionOf(name).equals(word.drop(1), ignoreCase = true)
            else Letters.contains(name, word)
        }
    }
}

enum class TagProblem { EMPTY, TAKEN }

/**
 * Tags, which files carry them, and saved searches. Immutable: every change returns a new book.
 * Files are known by path, so moves and renames must be told through [moved].
 */
data class TagBook(
    val tags: List<Tag> = emptyList(),
    val files: Map<String, Set<Long>> = emptyMap(),
    val searches: List<SavedSearch> = emptyList(),
) {
    fun clean(name: String): String = name.replace(Regex("\\s+"), " ").trim().take(MAX_NAME)

    /** Why [name] cannot be used for a tag; [except] is the tag being renamed. */
    fun problem(name: String, except: Long? = null): TagProblem? {
        val typed = clean(name)
        return when {
            typed.isEmpty() -> TagProblem.EMPTY
            tags.any { it.id != except && it.name.equals(typed, ignoreCase = true) } -> TagProblem.TAKEN
            else -> null
        }
    }

    fun tag(id: Long): Tag? = tags.firstOrNull { it.id == id }

    /** Adds a tag with [id], or returns this book unchanged when the name cannot be used. */
    fun add(id: Long, name: String, colour: Int): TagBook =
        if (problem(name) != null) this else copy(tags = tags + Tag(id, clean(name), colour))

    fun edit(id: Long, name: String, colour: Int): TagBook =
        if (problem(name, except = id) != null) this
        else copy(tags = tags.map { if (it.id == id) Tag(id, clean(name), colour) else it })

    /** Removes the tag everywhere. A saved search that only asked for it goes too. */
    fun delete(id: Long): TagBook = TagBook(
        tags.filter { it.id != id },
        files.mapValues { it.value - id }.filterValues { it.isNotEmpty() },
        searches.map { it.copy(tags = it.tags - id) }.filterNot { it.empty },
    )

    /** Puts tag [id] on [paths], or takes it off. */
    fun mark(paths: Collection<String>, id: Long, on: Boolean): TagBook {
        if (tag(id) == null) return this
        val next = files.toMutableMap()
        paths.forEach { path ->
            val now = next[path].orEmpty()
            val after = if (on) now + id else now - id
            if (after.isEmpty()) next.remove(path) else next[path] = after
        }
        return copy(files = next)
    }

    fun idsOf(path: String): Set<Long> = files[path].orEmpty()

    /** In the order the tags were made. */
    fun of(path: String): List<Tag> {
        val ids = files[path] ?: return emptyList()
        return tags.filter { it.id in ids }
    }

    fun paths(id: Long): List<String> = files.filterValues { id in it }.keys.toList()

    /**
     * Follows moved and renamed items, including everything inside a moved folder.
     * All [moves] happen at once, so two files may swap names.
     */
    fun moved(moves: List<Pair<String, String>>): TagBook {
        val real = moves.filter { it.first != it.second }
        if (real.isEmpty() || (files.isEmpty() && searches.isEmpty())) return this
        fun target(path: String) = follow(path, real)
        val leaving = files.keys.mapNotNull { key -> target(key)?.let { key to it } }.toMap()
        // Whatever was remembered at a destination belonged to something that is no longer there.
        val arriving = real.map { it.second }
        val next = files.filterKeys { key -> key !in leaving && arriving.none { key == it || key.startsWith("$it/") } }.toMutableMap()
        leaving.forEach { (from, to) -> next[to] = files.getValue(from) }
        return copy(files = next, searches = searches.map { s -> target(s.folder)?.let { s.copy(folder = it) } ?: s })
    }

    /** Drops deleted items and everything that was inside them. */
    fun forget(gone: Collection<String>): TagBook {
        if (gone.isEmpty() || files.isEmpty()) return this
        val next = files.filterKeys { key -> gone.none { key == it || key.startsWith("$it/") } }
        return if (next.size == files.size) this else copy(files = next)
    }

    /** The saved search with these criteria, if there is one. */
    fun saved(like: SavedSearch): SavedSearch? = searches.firstOrNull { it.sameAs(like) }

    /** Adds, or renames the one that already asks for the same thing. */
    fun save(search: SavedSearch): TagBook {
        val name = clean(search.name)
        if (search.empty || name.isEmpty()) return this
        val old = searches.firstOrNull { it.id == search.id } ?: saved(search)
        return if (old == null) copy(searches = searches + search.copy(name = name))
        else copy(searches = searches.map { if (it.id == old.id) search.copy(id = old.id, name = name) else it })
    }

    fun drop(searchId: Long): TagBook = copy(searches = searches.filter { it.id != searchId })

    /** One line per thing, tab separated, so the file stays readable and needs no library. */
    fun encode(): String = buildString {
        appendLine(HEADER)
        tags.forEach { appendLine(line("T", it.id, it.name, it.colour)) }
        files.forEach { (path, ids) -> appendLine(line("F", path, ids.joinToString(","))) }
        searches.forEach { appendLine(line("S", it.id, it.name, it.query, it.kind?.name.orEmpty(), it.tags.joinToString(","), it.folder, it.days)) }
    }

    companion object {
        const val MAX_NAME = 40
        const val COLOURS = 8
        private const val HEADER = "tags 1"

        /** Where [path] went, if it or a folder above it is among [moves]. */
        fun follow(path: String, moves: List<Pair<String, String>>): String? {
            for ((from, to) in moves) {
                if (path == from) return to
                if (path.startsWith("$from/")) return to + path.substring(from.length)
            }
            return null
        }

        private fun line(vararg parts: Any) = parts.joinToString("\t") { escape(it.toString()) }

        private fun escape(text: String) = text.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

        private fun unescape(text: String): String {
            if ('\\' !in text) return text
            val out = StringBuilder(text.length)
            var i = 0
            while (i < text.length) {
                var c = text[i++]
                if (c == '\\' && i < text.length) c = when (val next = text[i++]) { 't' -> '\t'; 'n' -> '\n'; 'r' -> '\r'; else -> next }
                out.append(c)
            }
            return out.toString()
        }

        private fun ids(text: String) = text.split(',').mapNotNull { it.toLongOrNull() }.toSet()

        /** Damaged lines are skipped, so one bad line never loses the rest. */
        fun decode(text: String): TagBook {
            val tags = mutableListOf<Tag>()
            val files = LinkedHashMap<String, Set<Long>>()
            val searches = mutableListOf<SavedSearch>()
            text.split('\n').forEach { raw ->
                val p = raw.split('\t').map(::unescape)
                when {
                    p[0] == "T" && p.size >= 4 -> p[1].toLongOrNull()?.let { tags += Tag(it, p[2], p[3].toIntOrNull()?.coerceIn(0, COLOURS - 1) ?: 0) }
                    p[0] == "F" && p.size >= 3 -> ids(p[2]).takeIf { it.isNotEmpty() }?.let { files[p[1]] = it }
                    p[0] == "S" && p.size >= 8 -> p[1].toLongOrNull()?.let { id ->
                        searches += SavedSearch(id, p[2], p[3], FileKind.entries.firstOrNull { it.name == p[4] }, ids(p[5]), p[6], p[7].toIntOrNull() ?: 0)
                    }
                }
            }
            val known = tags.map { it.id }.toSet()
            return TagBook(tags, files.mapValues { it.value intersect known }.filterValues { it.isNotEmpty() }, searches)
        }
    }
}

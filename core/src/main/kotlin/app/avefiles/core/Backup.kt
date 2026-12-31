package app.avefiles.core

/** What a backup is divided into, and when the next one is due. */
object Backup {
    enum class Part(val keys: Set<String> = emptySet()) {
        LOOK(setOf("message_time", "text_size", "dark", "amoled", "follow_phone", "haptics", "reduce_motion")),
        LISTS(setOf("grid_columns", "row_dates", "row_previews", "row_size", "show_endings", "show_hidden", "preview_limit", "app_bundle", "app_folder")),
        START(setOf("back_twice", "reopen_folder", "start_tab", "backup_every")),
        PLAYBACK(setOf("controls_millis", "hold_speed", "jump_seconds", "keep_history", "lyrics_down", "lyrics_show", "lyrics_size", "video_resume", "video_swipes")),
        SAFETY(setOf("block_screenshots", "hold_millis")),
        PLAYLISTS(setOf("x.playlists")),
        LIKED(setOf("x.liked")),
        TAGS(setOf("x.tags")),
    }

    /** Only the entries that belong to a part not left out. */
    fun chosen(values: Map<String, String>, left: Set<Part>): Map<String, String> {
        val wanted = Part.entries.filterNot { it in left }.flatMap { it.keys }.toSet()
        return values.filterKeys { it in wanted }
    }

    /** [every] is 0 for never, 1 for weekly, 2 for monthly. */
    fun due(every: Int, last: Long?, now: Long): Boolean {
        val days = when (every) { 1 -> 7L; 2 -> 30L; else -> return false }
        // A date in the future means the clock was changed, so take a fresh one.
        return last == null || last > now || now - last >= days * 86_400_000L
    }

    /** Adds the saved tags to the ones here. Nothing is taken away; tags of one name become one. */
    fun merge(here: TagBook, saved: TagBook): TagBook {
        var next = (here.tags.maxOfOrNull { it.id } ?: 0L) + 1
        val tags = here.tags.toMutableList()
        val ids = saved.tags.associate { tag ->
            val same = tags.firstOrNull { it.name.equals(tag.name, ignoreCase = true) }
            tag.id to (same?.id ?: run {
                val id = if (tags.none { it.id == tag.id }) tag.id else next
                next = maxOf(next, id) + 1
                tags += tag.copy(id = id)
                id
            })
        }
        fun now(old: Set<Long>) = old.mapNotNull { ids[it] }.toSet()
        val files = here.files.toMutableMap()
        saved.files.forEach { (path, marks) ->
            val all = files[path].orEmpty() + now(marks)
            if (all.isNotEmpty()) files[path] = all
        }
        val searches = here.searches.toMutableList()
        saved.searches.forEach { old ->
            val search = old.copy(tags = now(old.tags))
            if (search.empty || searches.any { it.sameAs(search) }) return@forEach
            val id = if (searches.none { it.id == search.id }) search.id else searches.maxOf { it.id } + 1
            searches += search.copy(id = id)
        }
        return TagBook(tags, files, searches)
    }
}

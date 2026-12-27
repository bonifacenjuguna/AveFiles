package app.avefiles

import android.app.Application
import androidx.annotation.StringRes

/** Translated text for code that is not a screen: messages, lists and background work. */
object Words {
    internal lateinit var app: Application

    fun of(@StringRes id: Int, vararg args: Any?): String {
        val words = app.createConfigurationContext(AppLanguage.override(AppLanguage.tag(app)))
        return if (args.isEmpty()) words.getString(id) else words.getString(id, *args)
    }

    private var english: Triple<String, Map<String, String>, List<Pair<Regex, String>>>? = null

    /**
     * The English behind a translated label, so that icons and short words are chosen the same way in
     * every language. Text that is not one of the app's strings comes back unchanged.
     */
    fun english(label: String): String {
        val tag = AppLanguage.tag(app)
        if (tag.startsWith("en")) return label
        val (_, exact, filled) = english?.takeIf { it.first == tag } ?: table(tag).also { english = it }
        return exact[label] ?: filled.firstOrNull { it.first.matches(label) }?.second ?: label
    }

    @android.annotation.SuppressLint("ResourceType")
    private fun table(tag: String): Triple<String, Map<String, String>, List<Pair<Regex, String>>> {
        val here = app.createConfigurationContext(AppLanguage.override(tag)).resources
        val source = app.createConfigurationContext(AppLanguage.override(AppLanguage.BRITISH)).resources
        val same = HashMap<String, MutableList<String>>()
        val filled = ArrayList<Pair<Regex, String>>()
        val slot = Regex("%(\\d\\$)?[.\\d]*[sdf]")
        // String ids are numbered without gaps, so this walks them all without reflection.
        var id = R.string.app_name and 0xFFFF0000.toInt()
        while (true) {
            val text = try { here.getString(id) } catch (_: android.content.res.Resources.NotFoundException) { break }
            val plain = source.getString(id)
            val parts = text.split(slot)
            if (parts.size == 1) same.getOrPut(text) { mutableListOf() }.add(plain)
            else if (parts.any { it.isNotBlank() }) filled.add(Regex(parts.joinToString(".+") { Regex.escape(it) }) to plain)
            id++
        }
        // One translated word can stand for two English ones; the commoner use wins.
        val exact = same.mapValues { (_, all) -> all.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key }
        return Triple(tag, exact, filled)
    }

    fun count(@androidx.annotation.PluralsRes id: Int, n: Int): String =
        app.createConfigurationContext(AppLanguage.override(AppLanguage.tag(app))).resources.getQuantityString(id, n, n)
}

class AveFilesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Words.app = this
    }
}

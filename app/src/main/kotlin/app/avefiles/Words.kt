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
            // Unit templates would match any label that ends the same way.
            if (here.getResourceEntryName(id).startsWith("z_unit_")) { id++; continue }
            val plain = source.getString(id)
            // A template writes a literal percent twice; the filled label has it once.
            val parts = text.split(slot).map { it.replace("%%", "%") }
            if (parts.size == 1) same.getOrPut(text) { mutableListOf() }.add(plain)
            // A template with no words, such as "%1$s · %2$s", would match almost any label.
            else if (parts.any { part -> part.any(Char::isLetter) }) filled.add(Regex(parts.joinToString(".+") { Regex.escape(it) }) to plain)
            id++
        }
        // One translated word can stand for two English ones; the commoner use wins.
        val exact = same.mapValues { (_, all) -> all.groupingBy { it }.eachCount().maxByOrNull { it.value }!!.key }
        return Triple(tag, exact, filled)
    }

    /** Dates follow the app's language. The phone's region is kept when the language is the same. */
    fun locale(): java.util.Locale {
        val chosen = java.util.Locale.forLanguageTag(AppLanguage.tag(app))
        val phone = AppLanguage.phone()
        // A Traditional Chinese phone shares the language code, but its dates would use the other script.
        val same = phone.language == chosen.language && (phone.language != "zh" || AppLanguage.simplifiedChinese(phone))
        return AppLanguage.latinDigits(if (same) phone else chosen)
    }

    fun date(time: Long, style: Int = java.text.DateFormat.MEDIUM): String =
        java.text.DateFormat.getDateInstance(style, locale()).format(java.util.Date(time))

    /** Where the sign goes differs: 50% in English, %50 in Turkish. */
    fun percent(value: Int): String = of(R.string.z_unit_percent, value.toString())

    /** A speed or step such as 1.5 or 0.25, with the language's decimal mark. */
    fun number(value: Float): String = java.text.NumberFormat.getInstance(locale()).run {
        minimumFractionDigits = 1
        maximumFractionDigits = 2
        format(value.toDouble())
    }

    /** "5 minutes ago" in the app's language; older than a week shows the date. */
    fun ago(time: Long): String {
        val minutes = (System.currentTimeMillis() - time) / 60_000
        if (minutes < 0 || minutes >= 7 * 24 * 60) return date(time)
        val (amount, unit) = when {
            minutes < 60 -> minutes to android.icu.text.RelativeDateTimeFormatter.RelativeUnit.MINUTES
            minutes < 24 * 60 -> minutes / 60 to android.icu.text.RelativeDateTimeFormatter.RelativeUnit.HOURS
            else -> minutes / (24 * 60) to android.icu.text.RelativeDateTimeFormatter.RelativeUnit.DAYS
        }
        return android.icu.text.RelativeDateTimeFormatter.getInstance(android.icu.util.ULocale.forLocale(locale()))
            .format(amount.toDouble(), android.icu.text.RelativeDateTimeFormatter.Direction.LAST, unit)
    }

    fun count(@androidx.annotation.PluralsRes id: Int, n: Int): String =
        app.createConfigurationContext(AppLanguage.override(AppLanguage.tag(app))).resources.getQuantityString(id, n, n)
}

class AveFilesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Words.app = this
        // A new process has no jobs, so any progress still showing is left over.
        Jobs.clear(this)
        ExportTrace.watch(this)
        app.avefiles.data.Options.load(this)
        AppLanguage.applyLetters(this)
        CacheJanitor.tidy(this)
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLanguage.applyLetters(this)
    }
}

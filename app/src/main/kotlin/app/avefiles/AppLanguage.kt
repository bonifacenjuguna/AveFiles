package app.avefiles

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** Which language the screens are written in. */
object AppLanguage {
    /** Follow the phone. This is what a new install does. */
    const val DEVICE = "device"
    const val BRITISH = "en-GB"
    const val AMERICAN = "en-US"
    const val CHINESE_SIMPLIFIED = "zh-CN"
    const val HINDI = "hi-IN"
    const val BENGALI = "bn"
    const val PORTUGUESE_BRAZIL = "pt-BR"
    const val SPANISH = "es"
    const val INDONESIAN = "id"
    const val RUSSIAN = "ru"

    const val TURKISH = "tr"

    // Planned. The language screen lists these, but they cannot be chosen until their strings exist.
    const val SWAHILI = "sw"
    const val VIETNAMESE = "vi"
    const val ITALIAN = "it"
    const val GERMAN = "de"
    const val FRENCH = "fr"
    const val THAI = "th"

    private val OWN_DIGITS = setOf("ar", "as", "bn", "fa", "mr", "my", "ne")

    private fun preferences(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

    fun choice(context: Context): String = preferences(context).getString("choice", DEVICE) ?: DEVICE

    fun choose(activity: Activity, tag: String) {
        if (tag == choice(activity)) return
        preferences(activity).edit().putString("choice", tag).apply()
        applyLetters(activity)
        // The home screen widget is drawn outside the app, so it is told to redraw.
        activity.sendBroadcast(android.content.Intent(activity, StorageWidget::class.java).setAction("app.avefiles.WIDGET_REFRESH"))
        activity.recreate()
    }

    /** Sorting, headings and the reading of old files follow the app's language. */
    fun applyLetters(context: Context) {
        val tag = tag(context)
        app.avefiles.core.Letters.turkish = tag == TURKISH
        app.avefiles.core.Legacy.appLanguage = tag.substringBefore('-')
    }

    fun phone(): Locale = Resources.getSystem().configuration.locales[0]

    /** The language to show: the choice, or on Device default the nearest one to the phone's. */
    fun tag(context: Context): String {
        val chosen = choice(context)
        if (chosen != DEVICE) return chosen
        val phone = phone()
        if (simplifiedChinese(phone)) return CHINESE_SIMPLIFIED
        if (phone.language == "hi") return HINDI
        if (phone.language == "bn") return BENGALI
        // Brazilian is the only Portuguese so far, so every Portuguese phone gets it.
        if (phone.language == "pt") return PORTUGUESE_BRAZIL
        if (phone.language == "es") return SPANISH
        if (phone.language == "ru") return RUSSIAN
        if (phone.language == "tr") return TURKISH
        // Android 14 and older call Indonesian "in", newer versions "id". This gives whichever is in use.
        if (assetCode(phone) == INDONESIAN) return INDONESIAN
        return if (phone.language == "en" && phone.country == "US") AMERICAN else BRITISH
    }

    /** The code used in asset file names, the same on every Android version. */
    fun assetCode(locale: Locale): String = if (locale.language == "in") "id" else locale.language

    /** Traditional Chinese readers are not given Simplified by default. */
    fun simplifiedChinese(locale: Locale) = locale.language == "zh" &&
        (locale.script == "Hans" || (locale.script != "Hant" && locale.country !in setOf("TW", "HK", "MO")))

    /** Changes the language only, so that font size, rotation and the rest still follow the phone. */
    fun override(tag: String) = Configuration().apply {
        fontScale = 0f
        setLocale(latinDigits(Locale.forLanguageTag(tag)))
    }

    /** Some languages count in their own digits, but much of the app writes 0-9, so one kind is kept throughout. */
    fun latinDigits(locale: Locale): Locale =
        if (locale.language !in OWN_DIGITS) locale
        else Locale.Builder().setLocale(locale).setUnicodeLocaleKeyword("nu", "latn").build()
}

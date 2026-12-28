package app.avefiles.core

import java.nio.charset.Charset
import java.util.Locale

/** Guesses the old encoding of text that is not UTF-8. */
object Legacy {
    /**
     * [high] says whether a byte is a letter in the Cyrillic encoding being considered.
     * Russian words are long runs of such bytes. Accented Latin letters come singly, or in
     * pairs such as the Portuguese "ção", so only runs of three or more count.
     */
    fun cyrillic(bytes: ByteArray, high: (Int) -> Boolean): Boolean {
        var all = 0
        var inWords = 0
        var run = 0
        for (i in 0..bytes.size) {
            if (i < bytes.size && high(bytes[i].toInt() and 0xFF)) {
                run++
                continue
            }
            all += run
            if (run >= 3) inWords += run
            run = 0
        }
        return inWords * 2 > all
    }

    /** Set by the app, whose language can differ from the phone's. */
    @Volatile var appLanguage: String? = null

    fun language(): String = appLanguage ?: Locale.getDefault().language

    fun chinese(language: String = language()) = language == "zh"

    /** Turkish code pages differ from the Western European ones in ğ, ş and the two letters i. */
    fun latin(language: String, windows: Boolean): String = when {
        language == "tr" -> if (windows) "windows-1254" else "IBM857"
        else -> if (windows) "windows-1252" else "IBM437"
    }

    fun charset(name: String): Charset? = runCatching { Charset.forName(name) }.getOrNull()
}

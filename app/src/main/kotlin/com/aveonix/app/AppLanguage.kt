package com.aveonix.app

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

/** Which English the screens are written in. */
object AppLanguage {
    /** Follow the phone. This is what a new install does. */
    const val DEVICE = "device"
    const val BRITISH = "en-GB"
    const val AMERICAN = "en-US"

    private fun preferences(context: Context) = context.getSharedPreferences("language", Context.MODE_PRIVATE)

    fun choice(context: Context): String = preferences(context).getString("choice", DEVICE) ?: DEVICE

    fun choose(activity: Activity, tag: String) {
        if (tag == choice(activity)) return
        preferences(activity).edit().putString("choice", tag).apply()
        activity.recreate()
    }

    fun phone(): Locale = Resources.getSystem().configuration.locales[0]

    /** The language to show: the choice, or on Device default the nearest one to the phone's. */
    fun tag(context: Context): String {
        val chosen = choice(context)
        if (chosen != DEVICE) return chosen
        val phone = phone()
        return if (phone.language == "en" && phone.country == "US") AMERICAN else BRITISH
    }

    /** Changes the language only, so that font size, rotation and the rest still follow the phone. */
    fun override(tag: String) = Configuration().apply {
        fontScale = 0f
        setLocale(Locale.forLanguageTag(tag))
    }
}

package com.aveonix.app

import android.app.Application
import androidx.annotation.StringRes

/** Translated text for code that is not a screen: messages, lists and background work. */
object Words {
    internal lateinit var app: Application

    fun of(@StringRes id: Int, vararg args: Any?): String {
        val words = app.createConfigurationContext(AppLanguage.override(AppLanguage.tag(app)))
        return if (args.isEmpty()) words.getString(id) else words.getString(id, *args)
    }

    fun count(@androidx.annotation.PluralsRes id: Int, n: Int): String =
        app.createConfigurationContext(AppLanguage.override(AppLanguage.tag(app))).resources.getQuantityString(id, n, n)
}

class AveonixApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Words.app = this
    }
}

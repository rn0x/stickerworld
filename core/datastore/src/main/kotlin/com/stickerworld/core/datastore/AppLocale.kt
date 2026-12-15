package com.stickerworld.core.datastore

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/**
 * In-app language selection. The choice lives in SharedPreferences because
 * [wrap] runs in Activity.attachBaseContext, before any coroutine can start.
 */
object AppLocale {
    const val SYSTEM_TAG = "system"

    private const val PREFS_NAME = "app_language"
    private const val KEY_TAG = "language_tag"

    fun currentTag(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TAG, SYSTEM_TAG)
            ?: SYSTEM_TAG

    fun setTag(
        context: Context,
        tag: String,
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TAG, tag)
            .apply()
    }

    /** Applies the stored language to an activity base context. */
    fun wrap(base: Context): Context {
        val tag = currentTag(base)
        if (tag == SYSTEM_TAG) {
            base.resources.configuration.locales[0]?.let(Locale::setDefault)
            return base
        }
        val locale = Locale.forLanguageTag(tag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return base.createConfigurationContext(configuration)
    }
}

package com.example.ui.i18n

import android.content.Context
import java.util.Locale

enum class AppLanguage(val code: String, val nativeName: String) {
    AUTO("auto", "System"),
    EN("en", "English"),
    ZH_TW("zh-TW", "繁體中文"),
    ZH_CN("zh-CN", "简体中文"),
    JA("ja", "日本語"),
    KO("ko", "한국어"),
    ES("es", "Español"),
    FR("fr", "Français"),
    DE("de", "Deutsch"),
    PT("pt", "Português");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AUTO

        fun resolveEffective(selected: AppLanguage, locale: Locale = Locale.getDefault()): AppLanguage {
            if (selected != AUTO) return selected
            val lang = locale.language.lowercase(Locale.ROOT)
            val country = locale.country.uppercase(Locale.ROOT)
            val script = locale.script.lowercase(Locale.ROOT)
            return when (lang) {
                "zh" -> if (script == "hant" || country in setOf("TW", "HK", "MO")) ZH_TW else ZH_CN
                "ja" -> JA
                "ko" -> KO
                "es" -> ES
                "fr" -> FR
                "de" -> DE
                "pt" -> PT
                else -> EN
            }
        }
    }
}

object LanguagePreferences {
    private const val PREFS_NAME = "web2apk_prefs"
    private const val KEY_LANGUAGE = "app_language"

    fun load(context: Context): AppLanguage {
        val code = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, AppLanguage.AUTO.code)
        return AppLanguage.fromCode(code)
    }

    fun save(context: Context, language: AppLanguage) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.code)
            .apply()
    }
}

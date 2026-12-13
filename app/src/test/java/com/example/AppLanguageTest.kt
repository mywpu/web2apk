package com.example

import com.example.ui.i18n.AppLanguage
import com.example.ui.i18n.stringsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppLanguageTest {

    @Test
    fun resolveEffective_mapsSystemLocalesCorrectly() {
        assertEquals(AppLanguage.ZH_TW, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale.TAIWAN))
        assertEquals(AppLanguage.ZH_TW, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale("zh", "HK")))
        assertEquals(AppLanguage.ZH_TW, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale("zh", "MO")))
        assertEquals(AppLanguage.ZH_CN, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale.SIMPLIFIED_CHINESE))
        assertEquals(AppLanguage.JA, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale.JAPAN))
        assertEquals(AppLanguage.KO, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale.KOREA))
        assertEquals(AppLanguage.ES, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale("es", "ES")))
        assertEquals(AppLanguage.FR, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale.FRANCE))
        assertEquals(AppLanguage.DE, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale.GERMANY))
        assertEquals(AppLanguage.PT, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale("pt", "BR")))
        assertEquals(AppLanguage.EN, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale.US))
        assertEquals(AppLanguage.EN, AppLanguage.resolveEffective(AppLanguage.AUTO, Locale("th", "TH")))
    }

    @Test
    fun resolveEffective_respectsExplicitSelection() {
        assertEquals(AppLanguage.JA, AppLanguage.resolveEffective(AppLanguage.JA, Locale.US))
        assertEquals(AppLanguage.ZH_TW, AppLanguage.resolveEffective(AppLanguage.ZH_TW, Locale.GERMANY))
    }

    @Test
    fun fromCode_parsesKnownAndFallsBackToAuto() {
        assertEquals(AppLanguage.ZH_TW, AppLanguage.fromCode("zh-TW"))
        assertEquals(AppLanguage.ZH_TW, AppLanguage.fromCode("ZH-tw"))
        assertEquals(AppLanguage.KO, AppLanguage.fromCode("ko"))
        assertEquals(AppLanguage.AUTO, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.AUTO, AppLanguage.fromCode("unknown"))
    }

    @Test
    fun stringsFor_populatesAllLanguages() {
        val concreteLanguages = AppLanguage.entries.filter { it != AppLanguage.AUTO }
        assertEquals(9, concreteLanguages.size)

        concreteLanguages.forEach { lang ->
            val s = stringsFor(lang)
            assertTrue("greeting blank for $lang", s.greeting.isNotBlank())
            assertTrue("languageTitle blank for $lang", s.languageTitle.isNotBlank())
            assertTrue("buildExportApk blank for $lang", s.buildExportApk.isNotBlank())
            assertTrue("saveApk blank for $lang", s.saveApk.isNotBlank())
            assertTrue("checkUpdate blank for $lang", s.checkUpdate.isNotBlank())
            assertTrue("workspaceStats blank for $lang", s.workspaceStats(2, 3).contains("2"))
        }
    }
}

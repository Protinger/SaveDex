package com.savedex.app.i18n

import com.savedex.core.domain.Term
import com.savedex.core.domain.Texts
import com.savedex.core.domain.boxLabel
import com.savedex.core.domain.slotLabel
import com.savedex.core.domain.tr
import java.io.File
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every Spanish text of the code must have a translation in every language, with the same placeholders. */
class CataloguesTest {

    private val assets = File("src/main/assets")
    private val translated = AppLanguage.entries - AppLanguage.SPANISH

    @After
    fun backToSpanish() {
        Texts.install(AppLanguage.SPANISH.tag, emptyMap())
        Term.install(emptySequence())
    }

    private fun catalogue(language: AppLanguage) =
        File(assets, "i18n/${language.tag}.tsv").useLines { parseCatalogue(it) }

    /** The literals given to `tr` and `msg`, joined when they are written in pieces. */
    private fun textsInCode(): Set<String> {
        val literal = "\"((?:[^\"\\\\]|\\\\.)*)\""
        val call = Regex("\\b(?:tr|msg)\\(\\s*($literal(?:\\s*\\+\\s*$literal)*)")
        return listOf("src/main/java", "../core-domain/src/main", "../core-pkhex-bridge/src/main")
            .flatMap { File(it).walk().filter { file -> file.extension == "kt" } }
            .flatMap { file ->
                call.findAll(file.readText()).map { match ->
                    Regex(literal).findAll(match.groupValues[1]).joinToString("") { it.groupValues[1] }
                        .replace("\\n", "\n").replace("\\\"", "\"")
                }
            }.toSet()
    }

    private fun textsInData(): Set<String> =
        File(assets, "badges/wikidex.tsv").readLines().map { it.split('|') }.filter { it.size > 3 }.map { it[2] }.toSet() +
            File(assets, "dex/regional.tsv").readLines().map { it.split('\t') }.filter { it.size > 3 }.map { it[1] }

    @Test
    fun everyTextIsTranslatedToEveryLanguage() {
        val texts = textsInCode() + textsInData()
        assertTrue("Only ${texts.size} texts found", texts.size > 600)
        translated.forEach { language ->
            assertEquals("Missing in ${language.tag}", emptySet<String>(), texts - catalogue(language).keys)
        }
    }

    @Test
    fun translationsKeepPlaceholders() {
        val placeholder = Regex("\\{\\d}")
        fun String.placeholders() = placeholder.findAll(this).map { it.value }.toSet()
        translated.forEach { language ->
            catalogue(language).forEach { (text, translation) ->
                assertTrue("$language: $text", translation.isNotBlank())
                assertEquals("$language: $text", text.placeholders(), translation.placeholders())
            }
        }
    }

    @Test
    fun theSystemListsTheSameLanguages() {
        val listed = Regex("android:name=\"([^\"]+)\"").findAll(File("src/main/res/xml/locales_config.xml").readText())
            .map { it.groupValues[1].substringBefore('-') }.toSet()
        assertEquals(AppLanguage.entries.map { it.tag }.toSet(), listed)
    }

    @Test
    fun theDeviceChoosesTheLanguage() {
        fun of(vararg tags: String) = AppLanguage.forDevice(tags.map(Locale::forLanguageTag))
        assertEquals(AppLanguage.SPANISH, of("es-MX"))
        assertEquals(AppLanguage.SPANISH, of("ca-ES", "en-GB"))
        assertEquals(AppLanguage.PORTUGUESE, of("pt-PT"))
        assertEquals(AppLanguage.CHINESE, of("zh-Hant-TW"))
        assertEquals(AppLanguage.GERMAN, of("nl-NL", "de-DE"))
        assertEquals(AppLanguage.ENGLISH, of("tr-TR"))
        assertEquals(AppLanguage.ENGLISH, of())
    }

    @Test
    fun namesOfTheGamesAreTranslatedOnlyToBeShown() {
        val terms = File(assets, "i18n/terms-de.tsv")
        terms.useLines { Term.install(it) }
        Texts.install("de", catalogue(AppLanguage.GERMAN))
        assertEquals("Bisasam", Term.SPECIES.of("Bulbasaur"))
        assertEquals("Box 3", boxLabel("Caja 3", 2))
        assertEquals("Mis fuertes", boxLabel("Mis fuertes", 2))
        assertEquals("Hauptstand", slotLabel("Partida principal"))
        assertEquals("Reto sin curas", slotLabel("Reto sin curas"))
        assertEquals("Team von Dex", tr("Equipo de {0}", "Dex"))
    }

    @Test
    fun spanishNeedsNoCatalogue() {
        assertEquals("Equipo de Dex", tr("Equipo de {0}", "Dex"))
        assertEquals("Colmillo Ígneo", Term.MOVE.of("Colmillo Ígneo"))
    }
}

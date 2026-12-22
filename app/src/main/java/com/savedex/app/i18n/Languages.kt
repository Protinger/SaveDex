package com.savedex.app.i18n

import android.content.Context
import android.util.Log
import com.savedex.app.tutorial.TutorialSaves
import com.savedex.core.domain.Term
import com.savedex.core.domain.Texts
import com.savedex.core.domain.tr
import java.util.Locale
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The languages SaveDex speaks. [endonym] is how each one calls itself; it is never translated. */
enum class AppLanguage(val tag: String, val endonym: String) {
    SPANISH("es", "Español"),
    ENGLISH("en", "English"),
    FRENCH("fr", "Français"),
    GERMAN("de", "Deutsch"),
    ITALIAN("it", "Italiano"),
    PORTUGUESE("pt", "Português"),
    JAPANESE("ja", "日本語"),
    KOREAN("ko", "한국어"),
    CHINESE("zh", "简体中文"),
    ;

    /** Portuguese has no official game text, so names from the games are the English ones, as in the games themselves. */
    val termsTag: String get() = if (this == PORTUGUESE) ENGLISH.tag else tag

    companion object {
        fun ofTag(tag: String?): AppLanguage? = entries.firstOrNull { it.tag == tag }

        /** The first of the user's [preferred] languages that SaveDex speaks; English when it speaks none. */
        fun forDevice(preferred: List<Locale>): AppLanguage = preferred.firstNotNullOfOrNull { locale ->
            ofTag(locale.language) ?: SPANISH.takeIf { locale.language in SpokenWithSpanish }
        } ?: ENGLISH

        private val SpokenWithSpanish = setOf("ca", "gl", "eu", "ast")
    }
}

/** Puts a language in place for the whole app. The texts live in the assets, one catalogue per language. */
object Languages {
    private val _current = MutableStateFlow(AppLanguage.SPANISH)
    val current: StateFlow<AppLanguage> = _current.asStateFlow()

    /** Follows the device unless the user [chosen] one. Cheap when nothing changes. */
    @Synchronized
    fun apply(context: Context, chosen: AppLanguage?) {
        val locales = context.resources.configuration.locales
        val preferred = List(locales.size()) { locales[it] }
        val language = chosen ?: AppLanguage.forDevice(preferred)
        // Dates and numbers keep the user's regional habits when the region speaks the same language.
        Locale.setDefault(preferred.firstOrNull { it.language == language.tag } ?: Locale.forLanguageTag(language.tag))
        if (language.tag == Texts.language) return
        runCatching { load(context, language) }
            .onSuccess { _current.value = language }
            .onFailure { Log.w("SaveDexLanguages", "Could not load ${language.tag}", it) }
    }

    private fun load(context: Context, language: AppLanguage) {
        if (language == AppLanguage.SPANISH) {
            Texts.install(language.tag, emptyMap())
            Term.install(emptySequence())
            return
        }
        val texts = read(context, "i18n/${language.tag}.tsv") { parseCatalogue(it) }
        // Thousands of names nobody sees until the library is up: read meanwhile, waited for only if needed before.
        val app = context.applicationContext ?: context
        Term.installLater { install ->
            runCatching { read(app, "i18n/terms-${language.termsTag}.tsv", install) }
                .onFailure { Log.w("SaveDexLanguages", "Could not load the terms of ${language.tag}", it) }
        }
        thread(name = "savedex-terms", isDaemon = true) { Term.prepare() }
        Texts.install(language.tag, texts)
    }

    private fun <T> read(context: Context, path: String, block: (Sequence<String>) -> T): T =
        context.assets.open(path).bufferedReader(Charsets.UTF_8).useLines(block)
}

/** `Spanish text, tab, translation`, with line breaks written as `\n`. */
internal fun parseCatalogue(lines: Sequence<String>): Map<String, String> = buildMap {
    lines.forEach { line ->
        val tab = line.indexOf('\t')
        if (tab > 0) put(line.substring(0, tab).unescaped(), line.substring(tab + 1).unescaped())
    }
}

private fun String.unescaped(): String = replace("\\n", "\n")

/** A game's title as shown. Stored titles are Spanish, whatever the language. */
fun gameTitle(title: String): String = if (TutorialSaves.isExampleTitle(title)) tr(title) else Term.GAME.of(title)

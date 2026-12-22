package com.savedex.core.domain

/**
 * The app's texts are written in Spanish in the code and that sentence is the key of its translation, so there is no
 * second name to keep in step. With no catalogue installed every text stays as written.
 */
object Texts {
    @Volatile
    private var catalogue: Map<String, String> = emptyMap()

    /** ISO code of the language in use. */
    @Volatile
    var language: String = "es"
        private set

    fun install(language: String, translations: Map<String, String>) {
        catalogue = translations
        this.language = language
    }

    fun find(text: String): String = catalogue[text] ?: text
}

/** [text] in the language in use, with `{0}`, `{1}`… replaced by [args]. */
fun tr(text: String, vararg args: Any?): String {
    val found = Texts.find(text)
    return if (args.isEmpty()) found else fill(found, args)
}

/** Marks a text that is stored in Spanish and translated later with [tr], so the catalogues include it. */
fun msg(text: String): String = text

/** One pass, so a value that happens to contain `{1}` is left alone. */
private fun fill(template: String, args: Array<out Any?>): String {
    if ('{' !in template) return template
    val out = StringBuilder(template.length + 16)
    var i = 0
    while (i < template.length) {
        val end = if (template[i] == '{') template.indexOf('}', i) else -1
        val index = if (end > 0) template.substring(i + 1, end).toIntOrNull() else null
        if (index != null && index in args.indices) {
            out.append(args[index])
            i = end + 1
        } else {
            out.append(template[i++])
        }
    }
    return out.toString()
}

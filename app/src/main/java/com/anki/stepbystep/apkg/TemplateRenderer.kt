package com.anki.stepbystep.apkg

/**
 * Renders an Anki card template into HTML.
 *
 * Anki templates are a Mustache dialect: `{{Field}}` substitutions, `{{#Field}}…{{/Field}}`
 * / `{{^Field}}…{{/Field}}` sections, a few filters (`cloze:`, `text:`, `hint:`, `type:`),
 * and the `{{FrontSide}}` back-of-card reference. We render once at import time and store
 * the resulting HTML, so showing a card at 3 a.m. over Instagram is a plain string read.
 */
object TemplateRenderer {

    private val SECTION = Regex(
        "\\{\\{([#^])([^{}]+)\\}\\}(.*?)\\{\\{/\\2\\}\\}",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )
    private val REPLACEMENT = Regex("\\{\\{([^{}]+)\\}\\}")
    private val CLOZE = Regex("\\{\\{c(\\d+)::(.*?)\\}\\}", setOf(RegexOption.DOT_MATCHES_ALL))
    private val SOUND = Regex("\\[sound:([^]]+)]")
    private val TAG = Regex("<[^>]+>")
    private val CSS_URL = Regex("""url\(\s*(['"]?)([^)'"]+)\1\s*\)""", RegexOption.IGNORE_CASE)
    private val RENDERED_MEDIA = Regex(
        """<(img|audio|video|svg|canvas|object|embed)\b""",
        setOf(RegexOption.IGNORE_CASE)
    )

    /**
     * @param format the `qfmt` or `afmt` of the template
     * @param fields note field values keyed by field name
     * @param ordinal the card's template ordinal — for cloze note types this selects which
     *   deletion is the question (`c{ordinal + 1}`)
     * @param frontSide rendered question HTML, so `{{FrontSide}}` works on the answer side
     * @param isQuestion whether we are rendering the question side (cloze is masked)
     */
    fun render(
        format: String,
        fields: Map<String, String>,
        ordinal: Int,
        deckName: String,
        tags: String,
        frontSide: String? = null,
        isQuestion: Boolean = true
    ): String {
        var out = expandSections(format, fields)
        out = REPLACEMENT.replace(out) { m ->
            val token = m.groupValues[1].trim()
            resolve(token, fields, ordinal, deckName, tags, frontSide, isQuestion)
        }
        // Cloze markers can also arrive inside a field that was substituted verbatim.
        out = renderCloze(out, ordinal, isQuestion)
        return out
    }

    private fun expandSections(input: String, fields: Map<String, String>): String {
        var text = input
        // Innermost-first is not required: the non-greedy body stops at the first matching
        // close tag, so repeated passes collapse nesting from the outside in.
        var guard = 0
        while (guard++ < 32) {
            val next = SECTION.replace(text) { m ->
                val negate = m.groupValues[1] == "^"
                val name = m.groupValues[2].trim()
                val body = m.groupValues[3]
                // An image-only field is not empty. Treating `<img ...>` as blank removes the
                // entire {{#Image}} section before media rewriting, leaving exactly the
                // text-only cards reported by image-heavy medical decks.
                val filled = fields[name]?.let(::hasRenderableContent) ?: false
                if (filled != negate) body else ""
            }
            if (next == text) break
            text = next
        }
        return text
    }

    private fun resolve(
        token: String,
        fields: Map<String, String>,
        ordinal: Int,
        deckName: String,
        tags: String,
        frontSide: String?,
        isQuestion: Boolean
    ): String {
        val parts = token.split(":")
        val name = parts.last().trim()
        val filters = parts.dropLast(1).map { it.trim().lowercase() }

        val raw = when (name) {
            "FrontSide" -> frontSide ?: ""
            "Tags" -> tags
            "Deck", "Subdeck" -> deckName.substringAfterLast("::").ifEmpty { deckName }
            "Card" -> "Card ${ordinal + 1}"
            "Type" -> ""
            else -> fields[name] ?: return ""
        }

        var value = raw
        for (filter in filters) {
            value = when {
                filter == "text" -> stripHtml(value)
                filter == "cloze" || filter.startsWith("cloze") -> renderCloze(value, ordinal, isQuestion)
                filter == "hint" -> if (value.isBlank()) "" else hintHtml(value)
                // `type:` renders an answer box in Anki. We have our own typing mode, so the
                // placeholder is dropped rather than shown as literal text.
                filter.startsWith("type") -> ""
                else -> value
            }
        }
        return value
    }

    /**
     * Masks or reveals cloze deletions. On the question side the active deletion becomes
     * `[...]` (or its hint); every other deletion shows its answer, which is what Anki does.
     */
    fun renderCloze(text: String, ordinal: Int, isQuestion: Boolean): String {
        val active = ordinal + 1
        return CLOZE.replace(text) { m ->
            val index = m.groupValues[1].toIntOrNull() ?: return@replace m.value
            val payload = m.groupValues[2]
            val sep = payload.indexOf("::")
            val answer = if (sep >= 0) payload.substring(0, sep) else payload
            val hint = if (sep >= 0) payload.substring(sep + 2) else ""
            when {
                index != active -> answer
                isQuestion -> "<span class=\"cloze\">[${hint.ifBlank { "..." }}]</span>"
                else -> "<span class=\"cloze\">$answer</span>"
            }
        }
    }

    private fun hintHtml(value: String): String =
        "<details class=\"hint\"><summary>؟</summary>$value</details>"

    fun stripHtml(value: String): String =
        TAG.replace(value, " ").replace("&nbsp;", " ").replace("&amp;", "&").trim()

    private fun hasRenderableContent(value: String): Boolean =
        stripHtml(value).isNotBlank() || RENDERED_MEDIA.containsMatchIn(value) || SOUND.containsMatchIn(value)

    /**
     * Points every relative `src`/`href` and `[sound:…]` reference at the deck's extracted
     * media folder so the WebView can load images and audio from local storage.
     */
    fun rewriteMedia(html: String, mediaBaseUrl: String): String {
        var out = SOUND.replace(html) { m ->
            val file = mediaName(m.groupValues[1])
            "<audio class=\"anki-audio\" controls preload=\"none\" src=\"$mediaBaseUrl/${encode(file)}\"></audio>"
        }
        out = Regex("(src|href)\\s*=\\s*\"([^\"]*)\"").replace(out) { m ->
            val attr = m.groupValues[1]
            val value = m.groupValues[2]
            if (isAbsolute(value)) m.value else "$attr=\"$mediaBaseUrl/${encode(mediaName(value))}\""
        }
        out = Regex("(src|href)\\s*=\\s*'([^']*)'").replace(out) { m ->
            val attr = m.groupValues[1]
            val value = m.groupValues[2]
            if (isAbsolute(value)) m.value else "$attr='$mediaBaseUrl/${encode(mediaName(value))}'"
        }
        out = Regex("""(src|href)\s*=\s*([^\s>"']+)""", RegexOption.IGNORE_CASE).replace(out) { m ->
            val attr = m.groupValues[1]
            val value = m.groupValues[2]
            if (isAbsolute(value)) m.value else "$attr=\"$mediaBaseUrl/${encode(mediaName(value))}\""
        }
        out = Regex("""(data-src|poster)\s*=\s*"([^"]*)""", RegexOption.IGNORE_CASE).replace(out) { m ->
            val attr = m.groupValues[1]
            val value = m.groupValues[2]
            if (isAbsolute(value)) m.value else "$attr=\"$mediaBaseUrl/${encode(mediaName(value))}\""
        }
        // Anki decks commonly put artwork in CSS `background-image: url(...)` or inline styles.
        // The old renderer only rewrote <img src>, which made those cards appear text-only.
        out = CSS_URL.replace(out) { m ->
            val value = m.groupValues[2].trim()
            if (isAbsolute(value)) m.value
            else "url(\"$mediaBaseUrl/${encode(mediaName(value))}\")"
        }
        return out
    }

    private fun mediaName(value: String): String =
        decodePercent(value.trim()).removePrefix("./").substringBefore('#').substringBefore('?')
            .substringAfterLast('/').substringAfterLast('\\')

    private fun decodePercent(value: String): String = runCatching {
        java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    }.getOrDefault(value)

    private fun isAbsolute(value: String): Boolean {
        val v = value.trim().lowercase()
        return v.isEmpty() || v.startsWith("http:") || v.startsWith("https:") ||
            v.startsWith("file:") || v.startsWith("data:") || v.startsWith("#") ||
            v.startsWith("content:")
    }

    private fun encode(name: String): String =
        name.replace("%", "%25").replace(" ", "%20").replace("#", "%23").replace("?", "%3F")
}

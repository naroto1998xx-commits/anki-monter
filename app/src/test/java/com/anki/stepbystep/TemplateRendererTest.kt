package com.anki.stepbystep

import com.anki.stepbystep.apkg.TemplateRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateRendererTest {

    private fun render(
        format: String,
        fields: Map<String, String>,
        ordinal: Int = 0,
        frontSide: String? = null,
        isQuestion: Boolean = true
    ) = TemplateRenderer.render(
        format = format,
        fields = fields,
        ordinal = ordinal,
        deckName = "Deck",
        tags = "tag1 tag2",
        frontSide = frontSide,
        isQuestion = isQuestion
    )

    @Test
    fun `substitutes plain fields`() {
        assertEquals("Bonjour", render("{{Front}}", mapOf("Front" to "Bonjour")))
    }

    @Test
    fun `unknown field renders empty rather than leaking the token`() {
        assertEquals("", render("{{Nope}}", mapOf("Front" to "x")))
    }

    @Test
    fun `positive section only renders when the field has content`() {
        val template = "{{Front}}{{#Extra}}[{{Extra}}]{{/Extra}}"
        assertEquals("q[note]", render(template, mapOf("Front" to "q", "Extra" to "note")))
        assertEquals("q", render(template, mapOf("Front" to "q", "Extra" to "")))
    }

    @Test
    fun `negative section is the inverse`() {
        val template = "{{^Extra}}no extra{{/Extra}}"
        assertEquals("no extra", render(template, mapOf("Extra" to "")))
        assertEquals("", render(template, mapOf("Extra" to "here")))
    }

    @Test
    fun `a field holding only html counts as empty`() {
        assertEquals("", render("{{#Extra}}x{{/Extra}}", mapOf("Extra" to "<br>")))
    }

    @Test
    fun `an image-only field keeps its conditional section`() {
        val html = render(
            "{{#Image}}<figure>{{Image}}</figure>{{/Image}}",
            mapOf("Image" to "<img src=\"lesion.jpg\">")
        )
        assertEquals("<figure><img src=\"lesion.jpg\"></figure>", html)
    }

    @Test
    fun `a sound-only field keeps its conditional section`() {
        val html = render("{{#Audio}}{{Audio}}{{/Audio}}", mapOf("Audio" to "[sound:heart.mp3]"))
        assertEquals("[sound:heart.mp3]", html)
    }

    @Test
    fun `nested sections collapse from the outside in`() {
        val template = "{{#A}}outer {{#B}}inner{{/B}} end{{/A}}"
        assertEquals("outer inner end", render(template, mapOf("A" to "1", "B" to "1")))
        assertEquals("outer  end", render(template, mapOf("A" to "1", "B" to "")))
        assertEquals("", render(template, mapOf("A" to "", "B" to "1")))
    }

    @Test
    fun `FrontSide brings the question onto the answer`() {
        val answer = render(
            format = "{{FrontSide}}<hr>{{Back}}",
            fields = mapOf("Back" to "answer"),
            frontSide = "question",
            isQuestion = false
        )
        assertEquals("question<hr>answer", answer)
    }

    @Test
    fun `text filter strips markup`() {
        assertEquals("hello", render("{{text:Front}}", mapOf("Front" to "<b>hello</b>")))
    }

    @Test
    fun `type filter is dropped instead of printed`() {
        assertEquals("", render("{{type:Back}}", mapOf("Back" to "x")))
    }

    @Test
    fun `cloze masks only the active deletion on the question side`() {
        val fields = mapOf("Text" to "The capital of {{c1::France}} is {{c2::Paris}}")
        assertEquals(
            "The capital of <span class=\"cloze\">[...]</span> is Paris",
            render("{{cloze:Text}}", fields, ordinal = 0)
        )
        assertEquals(
            "The capital of France is <span class=\"cloze\">[...]</span>",
            render("{{cloze:Text}}", fields, ordinal = 1)
        )
    }

    @Test
    fun `cloze reveals the active deletion on the answer side`() {
        val fields = mapOf("Text" to "2 + 2 = {{c1::4}}")
        assertEquals(
            "2 + 2 = <span class=\"cloze\">4</span>",
            render("{{cloze:Text}}", fields, ordinal = 0, isQuestion = false)
        )
    }

    @Test
    fun `cloze hint replaces the ellipsis`() {
        val fields = mapOf("Text" to "Capital: {{c1::Paris::a city}}")
        assertTrue(render("{{cloze:Text}}", fields, ordinal = 0).contains("[a city]"))
    }

    @Test
    fun `relative media paths are pointed at the deck folder`() {
        val html = TemplateRenderer.rewriteMedia("""<img src="cat.jpg">""", "file:///m")
        assertEquals("""<img src="file:///m/cat.jpg">""", html)
    }

    @Test
    fun `css background media is pointed at the deck folder`() {
        val html = TemplateRenderer.rewriteMedia(
            """<div style="background-image: url('../images/cover.png')"></div>""",
            "file:///m"
        )
        assertTrue(html.contains("url(\"file:///m/cover.png\")"))
    }

    @Test
    fun `percent encoded filenames are not encoded twice`() {
        val html = TemplateRenderer.rewriteMedia("""<img src="skin%20lesion.jpg">""", "file:///m")
        assertEquals("""<img src="file:///m/skin%20lesion.jpg">""", html)
    }

    @Test
    fun `unquoted and lazy image sources are rewritten`() {
        val html = TemplateRenderer.rewriteMedia(
            """<img src=lesion.jpg data-src="large lesion.jpg">""",
            "file:///m"
        )
        assertTrue(html.contains("src=\"file:///m/lesion.jpg\""))
        assertTrue(html.contains("data-src=\"file:///m/large%20lesion.jpg\""))
    }

    @Test
    fun `absolute urls are left alone`() {
        val original = """<img src="https://example.com/a.png">"""
        assertEquals(original, TemplateRenderer.rewriteMedia(original, "file:///m"))
    }

    @Test
    fun `sound tags become audio elements`() {
        val html = TemplateRenderer.rewriteMedia("[sound:word.mp3]", "file:///m")
        assertTrue(html.contains("<audio"))
        assertTrue(html.contains("file:///m/word.mp3"))
    }
}

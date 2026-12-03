package com.anki.stepbystep.util

import android.content.Context
import android.speech.tts.TextToSpeech
import com.anki.stepbystep.apkg.TemplateRenderer
import java.util.Locale

/**
 * Reads a card aloud. Useful for language decks and for reviewing while walking, and it picks
 * Arabic or English per card by looking at the script the text is actually written in.
 */
class CardSpeaker(context: Context) {

    private var ready = false
    private val engine = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
    }

    fun speak(html: String) {
        if (!ready) return
        val text = TemplateRenderer.stripHtml(html).take(400)
        if (text.isBlank()) return
        val locale = if (text.any { it in ARABIC_RANGE }) Locale("ar") else Locale.ENGLISH
        runCatching { engine.language = locale }
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "card")
    }

    fun stop() {
        runCatching { engine.stop() }
    }

    fun release() {
        runCatching {
            engine.stop()
            engine.shutdown()
        }
    }

    private companion object {
        val ARABIC_RANGE = '؀'..'ۿ'
    }
}

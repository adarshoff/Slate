package com.slate.app.speech

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * On-device text-to-speech via the platform engine. Speaks a whole script in
 * chunks (sentence-ish) so the caller can highlight progress and stop mid-way.
 * Used by the voice Tutor and Narrated explainer.
 */
class Tts(context: Context) {

    private var ready = false
    private var pending: (() -> Unit)? = null
    private val engine = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        pending?.invoke(); pending = null
    }

    var onLine: (Int) -> Unit = {}
    var onDone: () -> Unit = {}

    fun setLanguage(language: String) {
        val loc = when (language.lowercase()) {
            "hindi" -> Locale("hi", "IN")
            "bengali" -> Locale("bn", "IN")
            "tamil" -> Locale("ta", "IN")
            "telugu" -> Locale("te", "IN")
            "marathi" -> Locale("mr", "IN")
            "gujarati" -> Locale("gu", "IN")
            "kannada" -> Locale("kn", "IN")
            "urdu" -> Locale("ur", "IN")
            else -> Locale.US
        }
        val run = {
            val res = engine.setLanguage(loc)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.language = Locale.US
            }
        }
        if (ready) run() else pending = run
    }

    /** Speak [lines] one after another; reports the index of each as it starts. */
    fun speak(lines: List<String>) {
        val clean = lines.map { it.trim() }.filter { it.isNotBlank() }
        val run = {
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String) { utteranceId.toIntOrNull()?.let(onLine) }
                override fun onDone(utteranceId: String) {
                    if (utteranceId.toIntOrNull() == clean.lastIndex) onDone()
                }
                @Deprecated("") override fun onError(utteranceId: String) {}
            })
            engine.stop()
            clean.forEachIndexed { i, line ->
                val mode = if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
                engine.speak(line, mode, null, i.toString())
            }
        }
        if (ready) run() else pending = run
    }

    fun stop() = engine.stop()

    fun shutdown() {
        runCatching { engine.stop(); engine.shutdown() }
    }
}

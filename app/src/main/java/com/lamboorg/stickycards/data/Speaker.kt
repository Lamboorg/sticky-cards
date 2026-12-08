package com.lamboorg.stickycards.data

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/** Japanese text-to-speech through whatever TTS engine the phone has (GrapheneOS ships none by default). */
class Speaker(private val ctx: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var pending: Pair<String, Int>? = null

    private fun ensure() {
        if (tts == null) tts = TextToSpeech(ctx.applicationContext, this)
    }

    override fun onInit(status: Int) {
        val t = tts
        if (status == TextToSpeech.SUCCESS && t != null) {
            val r = t.setLanguage(Locale.JAPANESE)
            ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            failed = !ready
        } else {
            failed = true
        }
        val p = pending
        pending = null
        if (ready && p != null) speak(p.first, p.second)
    }

    /** Returns false when no Japanese voice is available. */
    fun speak(text: String, times: Int = 1): Boolean {
        if (text.isBlank()) return true
        if (failed) return false
        ensure()
        val t = tts ?: return false
        if (!ready) {
            pending = text to times
            return true
        }
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "sc")
        for (i in 1 until times) {
            t.playSilentUtterance(400, TextToSpeech.QUEUE_ADD, "gap$i")
            t.speak(text, TextToSpeech.QUEUE_ADD, null, "sc$i")
        }
        return true
    }

    val unavailable: Boolean get() = failed
}

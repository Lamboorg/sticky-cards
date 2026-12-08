package com.lamboorg.stickycards

import android.app.Application
import com.lamboorg.stickycards.data.DeckStore
import com.lamboorg.stickycards.data.DictDb
import com.lamboorg.stickycards.data.Settings
import com.lamboorg.stickycards.data.Speaker
import com.lamboorg.stickycards.data.Voice

class StickyApp : Application() {
    lateinit var settings: Settings
        private set
    lateinit var store: DeckStore
        private set
    lateinit var speaker: Speaker
        private set
    lateinit var voice: Voice
        private set

    @Volatile
    var dict: DictDb? = null
        private set

    /** Saves the open deck right away (called when the app goes to the background). */
    var flush: (() -> Unit)? = null

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        store = DeckStore(this) { dict }
        speaker = Speaker(this)
        voice = Voice(this)
    }

    /** Unpacks the dictionary on first launch. Blocking: call from a background thread. */
    @Synchronized
    fun openDict(onProgress: (Float) -> Unit = {}): DictDb {
        dict?.let { return it }
        val d = DictDb.open(this, onProgress)
        dict = d
        return d
    }
}

package com.lamboorg.stickycards.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.lamboorg.stickycards.StickyApp
import com.lamboorg.stickycards.data.Card
import com.lamboorg.stickycards.data.CardKind
import com.lamboorg.stickycards.data.Deck
import com.lamboorg.stickycards.data.DeckStore
import com.lamboorg.stickycards.data.DictDb
import com.lamboorg.stickycards.data.Entry
import com.lamboorg.stickycards.data.NewsItem
import com.lamboorg.stickycards.data.Session
import com.lamboorg.stickycards.study.StudySession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

sealed class Detail {
    /** Stickies from the current deck; swipe between them. */
    class Cards(val cards: List<Card>, val start: Int) : Detail()
    class KanjiChar(val c: String) : Detail()
    class Word(val entry: Entry) : Detail()
}

class AppState(val app: StickyApp, private val scope: CoroutineScope) {
    val settings get() = app.settings
    val store get() = app.store
    val dict: DictDb? get() = app.dict

    var ready by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var error by mutableStateOf<String?>(null)

    var tab by mutableIntStateOf(app.settings.tab)
    var deck by mutableStateOf<Deck?>(null)
        private set

    /** Bumped on every change to the open deck so screens recompute. */
    var rev by mutableIntStateOf(0)
        private set

    var library by mutableStateOf(false)
    var listSettings by mutableStateOf(false)
    var srsSettings by mutableStateOf(false)
    var session by mutableStateOf<StudySession?>(null)
    var article by mutableStateOf<NewsItem?>(null)
    val details = mutableStateListOf<Detail>()
    var message by mutableStateOf<String?>(null)

    var dictMode by mutableIntStateOf(0)
    var dictQuery by mutableStateOf("")
    var translateText by mutableStateOf("")
    var addDialog by mutableStateOf(false)

    private var saveJob: Job? = null

    fun start() {
        app.flush = { flushSync() }
        scope.launch {
            try {
                withContext(Dispatchers.IO) { app.openDict { p -> progress = p } }
                val d = withContext(Dispatchers.IO) { app.store.load(app.settings.currentDeck) }
                deck = d
                rev++
                ready = true
            } catch (e: Exception) {
                error = e.toString()
            }
        }
    }

    fun selectTab(t: Int) {
        tab = t
        settings.tab = t
    }

    fun openDeck(id: String) {
        flushSync()
        scope.launch {
            val d = withContext(Dispatchers.IO) { store.load(id) }
            if (store.builtin(id) == null && d.browse == com.lamboorg.stickycards.data.BrowseOpts() && d.cards.isEmpty()) {
                d.browse = settings.browseDefault()
            }
            deck = d
            settings.currentDeck = id
            rev++
        }
    }

    /** Call after mutating the open deck. */
    fun changed() {
        rev++
        saveJob?.cancel()
        saveJob = scope.launch {
            delay(700)
            saveAsync()
        }
    }

    private suspend fun saveAsync() {
        val d = deck ?: return
        val json = store.toJson(d)
        val counts = d.counts()
        val name = d.name
        val size = d.cards.size
        val last = d.lastStudied
        val user = store.builtin(d.id) == null
        withContext(Dispatchers.IO) { store.write(d.id, json, name, size, counts, last, user) }
    }

    fun flushSync() {
        saveJob?.cancel()
        saveJob = null
        val d = deck ?: return
        try {
            store.save(d)
        } catch (e: Exception) {
            // nothing sensible to do on the way to the background
        }
    }

    fun toast(s: String) {
        message = s
        scope.launch {
            delay(2200)
            if (message == s) message = null
        }
    }

    fun speak(text: String, times: Int = 1) {
        if (!app.speaker.speak(text, times)) toast("日本語の音声エンジンがありません（設定 → 音声合成）")
    }

    fun reloadDeck() {
        val id = deck?.id ?: settings.currentDeck
        deck = null
        openDeck(id)
    }

    // ------------------------------------------------------------------ study

    fun startSession() {
        val d = deck ?: return
        val s = StudySession(d, d.mode, settings.srs(), Random(System.nanoTime()), System.currentTimeMillis())
        session = s
    }

    fun endSession() {
        val s = session ?: return
        val d = deck
        session = null
        if (d != null && s.answered > 0) {
            val now = System.currentTimeMillis()
            val ms = now - s.startedAt
            d.history += Session(s.startedAt, ms, d.counts(), s.answered, s.correct)
            d.totalMs += ms
            d.lastStudied = now
            changed()
        }
    }

    // ------------------------------------------------------------------ cards

    fun addCardToCurrent(card: Card): Boolean {
        val d = deck ?: return false
        if (d.cards.any { it.key == card.key }) return false
        d.cards += card
        d.cardsEdited = true
        changed()
        return true
    }

    /** 保存: to the Saved deck, or to a deck picked by the user. */
    fun saveCardTo(id: String, card: Card) {
        val d = deck
        if (d != null && d.id == id) {
            toast(if (addCardToCurrent(card)) "「${d.name}」に保存しました" else "もう入っています")
            return
        }
        scope.launch {
            val added = withContext(Dispatchers.IO) { store.addTo(id, card) }
            val name = store.builtin(id)?.name ?: "デック"
            toast(if (added) "「$name」に保存しました" else "もう入っています")
        }
    }

    fun addHistory(e: Entry) {
        val card = Card(CardKind.WORD, e.word, e.reading, e.shortGloss())
        val d = deck
        if (d != null && d.id == DeckStore.HISTORY) {
            d.cards.removeAll { it.key == card.key }
            d.cards.add(0, card)
            d.cardsEdited = true
            changed()
            return
        }
        scope.launch(Dispatchers.IO) { store.addTo(DeckStore.HISTORY, card, max = 300, front = true) }
    }

    fun showFiltered(level: Int) {
        val d = deck ?: return
        d.browse = d.browse.copy(filter = level)
        changed()
        selectTab(0)
    }

    fun share(text: String) {
        translateText = text.take(4000)
        dictMode = 1
        selectTab(3)
    }

    fun launch(block: suspend CoroutineScope.() -> Unit) = scope.launch(block = block)
}

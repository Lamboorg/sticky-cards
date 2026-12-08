package com.lamboorg.stickycards.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class Builtin(val id: String, val name: String, val kind: CardKind?)

class DeckInfo(
    val id: String,
    val name: String,
    val builtin: Boolean,
    val count: Int,
    val counts: IntArray,
    val lastStudied: Long,
    val lastOpened: Long,
    val createdAt: Long,
) {
    val percent: Int get() = percentOf(counts)
}

/** Decks live in files/decks/<id>.json; index.json keeps the summaries for the deck list. */
class DeckStore(private val ctx: Context, private val dict: () -> DictDb?) {
    private val dir = File(ctx.filesDir, "decks").apply { mkdirs() }
    private val indexFile = File(dir, "index.json")
    private val lock = Any()

    companion object {
        const val SAVED = "saved"
        const val HISTORY = "history"
    }

    val catalog: List<Builtin> = listOf(
        Builtin(SAVED, "Saved", null),
        Builtin(HISTORY, "Dictionary History", null),
        Builtin("jlpt_kanji_n5", "JLPT Kanji N5", CardKind.KANJI),
        Builtin("jlpt_kanji_n4", "JLPT Kanji N4", CardKind.KANJI),
        Builtin("jlpt_kanji_n3", "JLPT Kanji N3", CardKind.KANJI),
        Builtin("jlpt_kanji_n2", "JLPT Kanji N2", CardKind.KANJI),
        Builtin("jlpt_kanji_n1", "JLPT Kanji N1", CardKind.KANJI),
        Builtin("jlpt_vocab_n5", "JLPT Vocab N5", CardKind.WORD),
        Builtin("jlpt_vocab_n4", "JLPT Vocab N4", CardKind.WORD),
        Builtin("jlpt_vocab_n3", "JLPT Vocab N3", CardKind.WORD),
        Builtin("jlpt_vocab_n2", "JLPT Vocab N2", CardKind.WORD),
        Builtin("jlpt_vocab_n1", "JLPT Vocab N1", CardKind.WORD),
        Builtin("joyo", "Joyo Kanji", CardKind.KANJI),
        Builtin("grade_1", "School Grade 1", CardKind.KANJI),
        Builtin("grade_2", "School Grade 2", CardKind.KANJI),
        Builtin("grade_3", "School Grade 3", CardKind.KANJI),
        Builtin("grade_4", "School Grade 4", CardKind.KANJI),
        Builtin("grade_5", "School Grade 5", CardKind.KANJI),
        Builtin("grade_6", "School Grade 6", CardKind.KANJI),
        Builtin("grade_secondary", "School Grade 7-9 (中学)", CardKind.KANJI),
        Builtin("top500", "Top 500 Kanji", CardKind.KANJI),
        Builtin("hiragana", "Kana (Hiragana)", CardKind.KANA),
        Builtin("katakana", "Kana (Katakana)", CardKind.KANA),
    )

    fun builtin(id: String): Builtin? = catalog.firstOrNull { it.id == id }
    fun isAsset(id: String) = builtin(id)?.kind != null

    // ------------------------------------------------------------------ index

    private fun readIndex(): JSONObject = try {
        if (indexFile.exists()) JSONObject(indexFile.readText()) else JSONObject()
    } catch (e: Exception) {
        JSONObject()
    }

    private fun writeIndex(o: JSONObject) {
        val tmp = File(dir, "index.json.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(indexFile)
    }

    private fun updateIndex(id: String, f: (JSONObject) -> Unit) = synchronized(lock) {
        val idx = readIndex()
        val e = idx.optJSONObject(id) ?: JSONObject()
        f(e)
        idx.put(id, e)
        writeIndex(idx)
    }

    private fun assetCount(id: String): Int = try {
        ctx.assets.open("decks/$id.txt").bufferedReader().useLines { lines -> lines.count { it.isNotBlank() } }
    } catch (e: Exception) {
        0
    }

    fun list(): List<DeckInfo> {
        val idx = synchronized(lock) { readIndex() }
        val out = ArrayList<DeckInfo>()
        fun info(id: String, defName: String, builtin: Boolean): DeckInfo {
            val e = idx.optJSONObject(id)
            val counts = IntArray(5)
            val ca = e?.optJSONArray("counts")
            if (ca != null) for (i in 0 until minOf(5, ca.length())) counts[i] = ca.optInt(i)
            var count = e?.optInt("count", -1) ?: -1
            if (count < 0) {
                count = if (isAsset(id)) assetCount(id) else 0
                counts[0] = count
            }
            return DeckInfo(
                id = id, name = e?.optString("name")?.takeIf { it.isNotEmpty() } ?: defName, builtin = builtin,
                count = count, counts = counts, lastStudied = e?.optLong("lastStudied") ?: 0L,
                lastOpened = e?.optLong("lastOpened") ?: 0L, createdAt = e?.optLong("createdAt") ?: 0L,
            )
        }
        for (b in catalog) out += info(b.id, b.name, b.kind != null)
        val keys = idx.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (builtin(k) == null && idx.optJSONObject(k)?.optBoolean("user") == true) out += info(k, k, false)
        }
        return out
    }

    // ------------------------------------------------------------------ load / save

    fun load(id: String): Deck {
        val b = builtin(id)
        val f = File(dir, "$id.json")
        val idx = synchronized(lock) { readIndex() }
        val name = idx.optJSONObject(id)?.optString("name")?.takeIf { it.isNotEmpty() } ?: b?.name ?: id
        val deck = Deck(id, name, b?.id)
        var parsedCards = false
        if (f.exists()) {
            try {
                parsedCards = fromJson(deck, JSONObject(f.readText()))
            } catch (e: Exception) {
                // a broken file shouldn't lock the user out of the deck
            }
        }
        if (!parsedCards && b?.kind != null) loadAsset(deck, b)
        fillKanji(deck)
        val now = System.currentTimeMillis()
        if (deck.createdAt == 0L) deck.createdAt = now
        updateIndex(id) { e ->
            e.put("lastOpened", now)
            if (b == null) e.put("user", true)
            e.put("name", deck.name)
            if (!e.has("createdAt")) e.put("createdAt", deck.createdAt)
            e.put("count", deck.cards.size)
            e.put("counts", JSONArray(deck.counts().toList()))
        }
        return deck
    }

    private fun loadAsset(deck: Deck, b: Builtin) {
        ctx.assets.open("decks/${b.id}.txt").bufferedReader().useLines { lines ->
            for (line in lines) {
                if (line.isBlank()) continue
                val p = line.split('\t')
                deck.cards += when (b.kind) {
                    CardKind.KANJI -> Card(CardKind.KANJI, p[0].trim())
                    CardKind.KANA -> Card(CardKind.KANA, p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" })
                    else -> Card(CardKind.WORD, p[0], p.getOrElse(1) { "" }, p.getOrElse(2) { "" })
                }
            }
        }
    }

    /** Kanji stickies take readings and meanings from KANJIDIC. */
    fun fillKanji(deck: Deck) {
        val db = dict() ?: return
        val need = deck.cards.withIndex().filter { it.value.kind == CardKind.KANJI && it.value.meaning.isEmpty() && it.value.on.isEmpty() }
        if (need.isEmpty()) return
        val info = db.kanjiBatch(need.map { it.value.q })
        for ((i, c) in need) {
            val k = info[c.q] ?: continue
            deck.cards[i] = Card(CardKind.KANJI, c.q, c.reading, k.meaning, k.on, k.kun)
        }
    }

    fun makeKanjiCard(ch: String): Card {
        val k = dict()?.kanji(ch)
        return Card(CardKind.KANJI, ch, "", k?.meaning.orEmpty(), k?.on.orEmpty(), k?.kun.orEmpty())
    }

    /** Must run on the main thread (the deck is mutated there). Cheap enough for a few thousand cards. */
    fun toJson(deck: Deck): String {
        val o = JSONObject()
        o.put("name", deck.name)
        o.put("createdAt", deck.createdAt)
        o.put("lastStudied", deck.lastStudied)
        o.put("totalMs", deck.totalMs)
        o.put("mode", deck.mode.ordinal)
        o.put("style2", deck.style)
        o.put("goal", deck.goalDate)
        o.put("todayDay", deck.todayDay)
        o.put("todayCorrect", deck.todayCorrect)
        val b = deck.browse
        o.put("browse", JSONArray(listOf(b.sort, b.filter, if (b.numbers) 1 else 0, b.content, if (b.tile) 1 else 0, b.zoom, if (b.autoWidth) 1 else 0)))
        if (deck.cardsEdited || !isAsset(deck.id)) {
            val ca = JSONArray()
            for (c in deck.cards) {
                ca.put(JSONArray().put(c.kind.ordinal).put(c.q).put(c.reading).put(c.meaning).put(c.on).put(c.kun))
            }
            o.put("cards", ca)
        }
        val st = JSONObject()
        for ((k, s) in deck.states) {
            if (s.isDefault()) continue
            st.put(k, JSONArray().put(s.level).put(s.streak).put(s.right).put(s.wrong).put(s.lastAsked).put(s.due)
                .put(if (s.flagged) 1 else 0).put(if (s.seen) 1 else 0).put(s.greenAt))
        }
        o.put("states", st)
        val h = JSONArray()
        for (s in deck.history.takeLast(400)) {
            h.put(JSONArray().put(s.start).put(s.ms).put(s.counts[0]).put(s.counts[1]).put(s.counts[2]).put(s.counts[3])
                .put(s.counts[4]).put(s.answered).put(s.correct))
        }
        o.put("history", h)
        return o.toString()
    }

    /** Returns true when the file had its own card list. */
    private fun fromJson(deck: Deck, o: JSONObject): Boolean {
        deck.name = o.optString("name", deck.name)
        deck.createdAt = o.optLong("createdAt")
        deck.lastStudied = o.optLong("lastStudied")
        deck.totalMs = o.optLong("totalMs")
        deck.mode = StudyMode.entries.getOrElse(o.optInt("mode")) { StudyMode.STICKY }
        deck.style = if (o.has("style2")) o.optInt("style2") else -1
        deck.goalDate = o.optLong("goal")
        deck.todayDay = o.optLong("todayDay")
        deck.todayCorrect = o.optInt("todayCorrect")
        o.optJSONArray("browse")?.let { a ->
            deck.browse = BrowseOpts(
                sort = a.optInt(0), filter = a.optInt(1, -1), numbers = a.optInt(2, 1) == 1, content = a.optInt(3),
                tile = a.optInt(4) == 1, zoom = a.optInt(5, 5), autoWidth = a.optInt(6) == 1,
            )
        }
        var hadCards = false
        o.optJSONArray("cards")?.let { ca ->
            hadCards = true
            deck.cardsEdited = true
            for (i in 0 until ca.length()) {
                val a = ca.optJSONArray(i) ?: continue
                deck.cards += Card(
                    CardKind.entries.getOrElse(a.optInt(0)) { CardKind.WORD }, a.optString(1), a.optString(2),
                    a.optString(3), a.optString(4), a.optString(5),
                )
            }
        }
        o.optJSONObject("states")?.let { st ->
            val keys = st.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val a = st.optJSONArray(k) ?: continue
                deck.states[k] = CardState(
                    level = a.optInt(0).coerceIn(0, 4), streak = a.optInt(1), right = a.optInt(2), wrong = a.optInt(3),
                    lastAsked = a.optLong(4), due = a.optLong(5), flagged = a.optInt(6) == 1, seen = a.optInt(7) == 1,
                    greenAt = a.optLong(8),
                )
            }
        }
        o.optJSONArray("history")?.let { h ->
            for (i in 0 until h.length()) {
                val a = h.optJSONArray(i) ?: continue
                deck.history += Session(
                    a.optLong(0), a.optLong(1), intArrayOf(a.optInt(2), a.optInt(3), a.optInt(4), a.optInt(5), a.optInt(6)),
                    a.optInt(7), a.optInt(8),
                )
            }
        }
        return hadCards
    }

    /** Writes a deck file (call off the main thread with JSON made by [toJson]). */
    fun write(id: String, json: String, name: String, count: Int, counts: IntArray, lastStudied: Long, user: Boolean) {
        synchronized(lock) {
            val tmp = File(dir, "$id.json.tmp")
            tmp.writeText(json)
            tmp.renameTo(File(dir, "$id.json"))
        }
        updateIndex(id) { e ->
            e.put("name", name)
            e.put("count", count)
            e.put("counts", JSONArray(counts.toList()))
            e.put("lastStudied", lastStudied)
            if (user) e.put("user", true)
        }
    }

    fun save(deck: Deck) {
        write(deck.id, toJson(deck), deck.name, deck.cards.size, deck.counts(), deck.lastStudied, builtin(deck.id) == null)
    }

    fun createUserDeck(name: String): String {
        val id = "u" + System.currentTimeMillis()
        val d = Deck(id, name, null)
        d.createdAt = System.currentTimeMillis()
        save(d)
        return id
    }

    fun delete(id: String) {
        synchronized(lock) {
            File(dir, "$id.json").delete()
            val idx = readIndex()
            idx.remove(id)
            writeIndex(idx)
        }
    }

    /** 初期状態に戻す: forget all changes and progress of a built-in deck. */
    fun restore(id: String) = delete(id)

    /** Adds a card to a deck that isn't open. Returns false when it was already there. */
    fun addTo(id: String, card: Card, max: Int = 0, front: Boolean = false): Boolean {
        val d = load(id)
        if (d.cards.any { it.key == card.key }) {
            if (front) { d.cards.removeAll { it.key == card.key }; d.cards.add(0, card); d.cardsEdited = true; save(d) }
            return false
        }
        if (front) d.cards.add(0, card) else d.cards += card
        if (max > 0) while (d.cards.size > max) d.cards.removeAt(d.cards.size - 1)
        d.cardsEdited = true
        save(d)
        return true
    }

    /** Adds several cards at once; returns how many were new. */
    fun addAll(id: String, cards: List<Card>): Int {
        val d = load(id)
        val have = d.cards.mapTo(HashSet()) { it.key }
        var n = 0
        for (c in cards) if (have.add(c.key)) { d.cards += c; n++ }
        if (n > 0) { d.cardsEdited = true; save(d) }
        return n
    }

    // ------------------------------------------------------------------ backup

    fun exportAll(): String {
        val o = JSONObject()
        synchronized(lock) {
            o.put("app", "sticky-cards")
            o.put("version", 1)
            o.put("index", readIndex())
            val files = JSONObject()
            dir.listFiles()?.filter { it.name.endsWith(".json") && it.name != "index.json" }?.forEach { f ->
                files.put(f.name.removeSuffix(".json"), JSONObject(f.readText()))
            }
            o.put("decks", files)
        }
        return o.toString()
    }

    fun importAll(text: String): Int {
        val o = JSONObject(text)
        require(o.optString("app") == "sticky-cards") { "not a Sticky Cards backup" }
        val files = o.getJSONObject("decks")
        var n = 0
        synchronized(lock) {
            val keys = files.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                File(dir, "$k.json").writeText(files.getJSONObject(k).toString())
                n++
            }
            val idx = o.optJSONObject("index")
            if (idx != null) writeIndex(idx)
        }
        return n
    }
}

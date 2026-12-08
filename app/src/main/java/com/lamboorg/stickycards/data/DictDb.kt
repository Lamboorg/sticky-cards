package com.lamboorg.stickycards.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.zip.GZIPInputStream

class Entry(
    val id: Long,
    val kanji: List<String>,
    val kana: List<String>,
    val pos: String,
    val senses: List<String>,
    val rank: Int,
    val kanaOnly: Boolean,
) {
    val word: String get() = if (kanji.isEmpty() || kanaOnly) kana.firstOrNull().orEmpty() else kanji.first()
    val reading: String get() = kana.firstOrNull().orEmpty()
    val posLabel: String get() = pos.split(',').filter { it.isNotBlank() && it != "vt" && it != "vi" }.joinToString(",")
    val gloss: String get() = senses.joinToString("; ")
    val common: Boolean get() = rank < 99
    fun shortGloss(n: Int = 3): String = senses.firstOrNull().orEmpty().split("; ").take(n).joinToString(", ")
}

class KanjiInfo(
    val c: String,
    val on: String,
    val kun: String,
    val nanori: String,
    val meaning: String,
    val strokes: Int,
    val grade: Int,
    val freq: Int,
    val jlpt: Int,
    val radical: String,
    val parts: String,
    val similar: String,
    val related: String,
)

class Example(val ja: String, val en: String)

/** The offline dictionary: JMdict words, KANJIDIC kanji, KanjiVG strokes, Tanaka example sentences. */
class DictDb private constructor(private val db: SQLiteDatabase) {

    companion object {
        /** Bump when assets/dict.db.gz changes so phones re-install it. */
        const val VERSION = 1
        private const val ASSET = "dict.db.gz"

        fun open(ctx: Context, onProgress: (Float) -> Unit = {}): DictDb {
            val f = File(ctx.filesDir, "dict.db")
            val ver = File(ctx.filesDir, "dict.version")
            // The Android build un-gzips assets/*.gz into a plain (deflated) asset, so accept both.
            val names = ctx.assets.list("")?.toSet().orEmpty()
            val gz = ASSET in names
            val name = if (gz) ASSET else "dict.db"
            val total = try {
                ctx.assets.open(name).use { it.available().toLong() }
            } catch (e: Exception) {
                -1L
            }
            val want = "$VERSION:$name:$total"
            val have = if (ver.exists()) ver.readText() else ""
            if (!f.exists() || have != want) {
                val tmp = File(ctx.filesDir, "dict.db.tmp")
                ctx.assets.open(name).use { raw ->
                    val counting = CountingStream(raw) { n -> if (total > 0) onProgress((n.toFloat() / total).coerceAtMost(0.99f)) }
                    val input = if (gz) GZIPInputStream(counting, 1 shl 16) else counting
                    input.use { inp -> tmp.outputStream().use { out -> inp.copyTo(out, 1 shl 16) } }
                }
                if (f.exists()) f.delete()
                if (!tmp.renameTo(f)) throw java.io.IOException("could not install the dictionary")
                ver.writeText(want)
            }
            val db = SQLiteDatabase.openDatabase(
                f.path, null,
                SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
            )
            return DictDb(db)
        }
    }

    private class CountingStream(private val inner: java.io.InputStream, private val cb: (Long) -> Unit) : java.io.InputStream() {
        private var n = 0L
        private var lastReport = 0L
        override fun read(): Int {
            val r = inner.read()
            if (r >= 0) tick(1)
            return r
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val r = inner.read(b, off, len)
            if (r > 0) tick(r.toLong())
            return r
        }

        private fun tick(k: Long) {
            n += k
            if (n - lastReport > 512 * 1024) { lastReport = n; cb(n) }
        }

        override fun close() = inner.close()
    }

    private val cols = "e.id, e.kanji, e.kana, e.pos, e.gloss, e.rank, e.kanaonly"

    private fun entry(c: Cursor, o: Int = 0): Entry = Entry(
        id = c.getLong(o),
        kanji = c.getString(o + 1).orEmpty().split('|').filter { it.isNotEmpty() },
        kana = c.getString(o + 2).orEmpty().split('|').filter { it.isNotEmpty() },
        pos = c.getString(o + 3).orEmpty(),
        senses = c.getString(o + 4).orEmpty().split('\n'),
        rank = c.getInt(o + 5),
        kanaOnly = c.getInt(o + 6) != 0,
    )

    private fun entries(sql: String, args: Array<String>): List<Entry> {
        val out = ArrayList<Entry>()
        db.rawQuery(sql, args).use { c -> while (c.moveToNext()) out += entry(c) }
        return out
    }

    /** Dictionary search: Japanese (exact, prefix, contains), romaji, or English. */
    fun search(query: String, limit: Int = 80): List<Entry> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val out = LinkedHashMap<Long, Entry>()
        fun addAll(l: List<Entry>) { for (e in l) if (!out.containsKey(e.id)) out[e.id] = e }
        val romaji = Kana.looksLikeRomaji(q)
        val jp = if (romaji) Kana.romajiToHiragana(q.replace(" ", "")) else q
        if (jp.any { Kana.isJapanese(it) } && (!romaji || jp.all { Kana.isJapanese(it) })) {
            for (t in listOf(jp, Kana.toKatakana(jp)).distinct()) {
                addAll(entries("select $cols from form f join entry e on e.id = f.id where f.text = ? order by e.rank limit 30", arrayOf(t)))
            }
            for (t in listOf(jp, Kana.toKatakana(jp)).distinct()) {
                addAll(entries(
                    "select $cols from form f join entry e on e.id = f.id where f.text > ? and f.text < ? order by e.rank, length(f.text) limit 60",
                    arrayOf(t, t + "￿"),
                ))
            }
            if (!romaji && out.size < limit) {
                val like = "%" + jp.replace("%", "").replace("_", "") + "%"
                addAll(entries(
                    "select $cols from (select distinct id from form where text like ? limit 400) x join entry e on e.id = x.id",
                    arrayOf(like),
                ).sortedWith(compareBy({ it.rank }, { it.word.length })))
            }
        }
        if (romaji && out.size < limit) {
            val w = q.lowercase()
            val found = entries(
                "select $cols from entry e where e.gloss like ? order by e.rank limit 400",
                arrayOf("%$w%"),
            )
            val wordRe = Regex("(^|[;,(\\s])(to )?" + Regex.escape(w) + "($|[;,)\\s])", RegexOption.IGNORE_CASE)
            addAll(found.sortedWith(compareBy(
                { if (wordRe.containsMatchIn(it.senses.firstOrNull().orEmpty())) 0 else 1 },
                { it.rank },
                { it.senses.firstOrNull()?.length ?: 99 },
            )))
        }
        return out.values.take(limit)
    }

    fun entriesById(ids: List<Long>): List<Entry> {
        if (ids.isEmpty()) return emptyList()
        val map = HashMap<Long, Entry>()
        for (chunk in ids.chunked(400)) {
            val ph = chunk.joinToString(",") { "?" }
            for (e in entries("select $cols from entry e where e.id in ($ph)", chunk.map { it.toString() }.toTypedArray())) map[e.id] = e
        }
        return ids.mapNotNull { map[it] }
    }

    /** Exact form lookups for many strings at once (used by the sentence parser). */
    fun lookupForms(terms: Collection<String>): Map<String, List<Entry>> {
        val out = HashMap<String, MutableList<Entry>>()
        if (terms.isEmpty()) return out
        for (chunk in terms.toList().chunked(400)) {
            val ph = chunk.joinToString(",") { "?" }
            db.rawQuery(
                "select f.text, $cols from form f join entry e on e.id = f.id where f.text in ($ph)",
                chunk.toTypedArray(),
            ).use { c ->
                while (c.moveToNext()) {
                    val list = out.getOrPut(c.getString(0)) { ArrayList() }
                    val e = entry(c, 1)
                    if (list.none { it.id == e.id }) list += e
                }
            }
        }
        return out
    }

    fun findEntry(word: String, reading: String?): Entry? {
        val list = lookupForms(listOf(word))[word].orEmpty().sortedBy { it.rank }
        if (reading.isNullOrBlank()) return list.firstOrNull()
        val r = Kana.toHiragana(reading)
        return list.firstOrNull { e -> e.kana.any { Kana.toHiragana(it) == r } } ?: list.firstOrNull()
    }

    private fun kanjiFrom(c: Cursor) = KanjiInfo(
        c = c.getString(0), on = c.getString(1).orEmpty(), kun = c.getString(2).orEmpty(),
        nanori = c.getString(3).orEmpty(), meaning = c.getString(4).orEmpty(), strokes = c.getInt(5),
        grade = c.getInt(6), freq = c.getInt(7), jlpt = c.getInt(8), radical = c.getString(9).orEmpty(),
        parts = c.getString(10).orEmpty(), similar = c.getString(11).orEmpty(), related = c.getString(12).orEmpty(),
    )

    private val kcols = "literal, onyomi, kunyomi, nanori, meaning, strokes, grade, freq, jlpt, radical, parts, similar, related"

    fun kanji(ch: String): KanjiInfo? =
        db.rawQuery("select $kcols from kanji where literal = ?", arrayOf(ch)).use { c -> if (c.moveToFirst()) kanjiFrom(c) else null }

    fun kanjiBatch(chars: Collection<String>): Map<String, KanjiInfo> {
        val out = HashMap<String, KanjiInfo>()
        for (chunk in chars.distinct().chunked(400)) {
            val ph = chunk.joinToString(",") { "?" }
            db.rawQuery("select $kcols from kanji where literal in ($ph)", chunk.toTypedArray()).use { c ->
                while (c.moveToNext()) { val k = kanjiFrom(c); out[k.c] = k }
            }
        }
        return out
    }

    /** KanjiVG stroke paths in drawing order, or null. */
    fun strokes(ch: String): List<String>? =
        db.rawQuery("select paths from stroke where literal = ?", arrayOf(ch)).use { c ->
            if (c.moveToFirst()) c.getString(0).split('|') else null
        }

    fun related(k: KanjiInfo, commonOnly: Boolean): List<Entry> {
        val ids = k.related.split(',').mapNotNull { it.toLongOrNull() }
        val list = entriesById(ids)
        return if (commonOnly) list.filter { it.common }.take(6) else list
    }

    fun examplesForWord(word: String, limit: Int = 5): List<Example> {
        val out = ArrayList<Example>()
        db.rawQuery(
            "select e.ja, e.en from exword x join example e on e.id = x.ex where x.word = ? order by x.good desc, length(e.ja) limit ?",
            arrayOf(word, limit.toString()),
        ).use { c -> while (c.moveToNext()) out += Example(c.getString(0), c.getString(1)) }
        return out
    }

    fun examplesContaining(text: String, limit: Int = 5): List<Example> {
        val out = ArrayList<Example>()
        db.rawQuery(
            "select ja, en from example where ja like ? order by length(ja) limit ?",
            arrayOf("%$text%", limit.toString()),
        ).use { c -> while (c.moveToNext()) out += Example(c.getString(0), c.getString(1)) }
        return out
    }
}

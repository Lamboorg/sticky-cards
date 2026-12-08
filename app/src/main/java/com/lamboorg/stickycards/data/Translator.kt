package com.lamboorg.stickycards.data

class Token(val text: String, val start: Int, val entries: List<Entry>, val base: String?) {
    val known: Boolean get() = entries.isNotEmpty()

    /** Red in the 翻訳 view: content words, not particles and grammar endings. */
    val highlight: Boolean
        get() {
            if (!known) return false
            if (Kana.hasKanji(text) || text.any { Kana.isKatakana(it) && it != 'ー' }) return true
            val pos = entries.first().pos.split(',')
            if (pos.any { it in FUNCTION_POS }) return false
            return text.length >= 2
        }

    companion object {
        val FUNCTION_POS = setOf("prt", "aux", "aux-v", "cop", "conj", "exp", "int")
    }
}

/** Splits Japanese text into dictionary words (longest match, with conjugations undone). */
object Translator {
    private const val MAX = 12
    private const val PARTICLES = "はがをにでともへやのか"

    fun tokenize(db: DictDb, text: String): List<Token> {
        val out = ArrayList<Token>()
        var i = 0
        while (i < text.length) {
            if (!Kana.isJapanese(text[i])) {
                var j = i + 1
                while (j < text.length && !Kana.isJapanese(text[j])) j++
                out += Token(text.substring(i, j), i, emptyList(), null)
                i = j
                continue
            }
            var tok = bestAt(db, text, i, MAX) ?: Token(text.substring(i, i + 1), i, emptyList(), null)

            // a particle glued to the next word ("と言い" + "ます"): split it off when the rest reads as a word
            if (tok.text.length > 1 && tok.text[0] in PARTICLES && tok.entries.all { e -> e.pos.split(',').all { it in Token.FUNCTION_POS } }) {
                val next = bestAt(db, text, i + 1, MAX)
                if (next != null && next.text.length >= tok.text.length - 1) {
                    tok = bestAt(db, text, i, 1) ?: Token(text.substring(i, i + 1), i, emptyList(), null)
                }
            }

            // katakana: unknown names stay whole instead of being chopped into short dictionary words
            if (Kana.isKatakana(text[i])) {
                var j = i
                while (j < text.length && Kana.isKatakana(text[j])) j++
                val run = j - i
                if (run >= 3 && tok.text.length < run && tok.text.length < 3) {
                    tok = Token(text.substring(i, j), i, emptyList(), null)
                }
            }
            out += tok
            i += tok.text.length
        }
        return out
    }

    /** The longest dictionary word starting at [i] (up to [maxLen] chars), or null. */
    private fun bestAt(db: DictDb, text: String, i: Int, maxLen0: Int): Token? {
        if (i >= text.length || !Kana.isJapanese(text[i])) return null
        val maxLen = minOf(maxLen0, text.length - i)
        val cands = HashMap<Int, List<Deinflected>>()
        val terms = HashSet<String>()
        for (len in 1..maxLen) {
            val s = text.substring(i, i + len)
            if (!Kana.isJapanese(s.last())) break
            val d = Deinflector.deinflect(s)
            cands[len] = d
            for (x in d) {
                terms += x.term
                if ((x.rules and WType.VS) != 0 && x.term.endsWith("する") && x.term.length > 2) terms += x.term.dropLast(2)
            }
        }
        val found = db.lookupForms(terms)
        for (len in maxLen downTo 1) {
            val ds = cands[len] ?: continue
            val asWritten = ArrayList<Entry>()
            val other = ArrayList<Entry>()
            var base: String? = null
            for (x in ds) {
                val es = found[x.term].orEmpty().filter { Deinflector.posMatches(x.rules, it.pos) }
                if (es.isNotEmpty()) {
                    if (base == null) base = x.term
                    if (x.rules == 0) asWritten += es else other += es
                }
                if ((x.rules and WType.VS) != 0 && x.term.endsWith("する") && x.term.length > 2) {
                    val noun = x.term.dropLast(2)
                    val ns = found[noun].orEmpty().filter { e -> e.pos.split(',').any { it == "vs" } }
                    if (ns.isNotEmpty()) {
                        if (base == null) base = noun
                        other += ns
                    }
                }
            }
            if (asWritten.isNotEmpty() || other.isNotEmpty()) {
                val all = (asWritten.sortedBy { it.rank } + other.sortedBy { it.rank }).distinctBy { it.id }
                return Token(text.substring(i, i + len), i, all, base)
            }
        }
        return null
    }
}

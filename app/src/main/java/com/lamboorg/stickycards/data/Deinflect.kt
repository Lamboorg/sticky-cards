package com.lamboorg.stickycards.data

/** Word types used while undoing conjugations. TE is the te-form (not a dictionary form). */
object WType {
    const val V1 = 1
    const val V5 = 2
    const val VS = 4
    const val VK = 8
    const val ADJ = 16
    const val TE = 32
}

class Rule(val from: String, val to: String, val rulesIn: Int, val rulesOut: Int, val reason: String)

/** A possible dictionary form of an inflected string. rules == 0 means "as written". */
class Deinflected(val term: String, val rules: Int, val reasons: List<String>)

/**
 * Turns 書いていました into 書く, 食べられなかった into 食べる, etc.
 * A rule applies when the current string ends with [Rule.from] and (for chained steps) the type the
 * previous step produced fits [Rule.rulesIn]. The final candidate must match the dictionary's part of speech.
 */
object Deinflector {
    val rules: List<Rule> = build()

    fun deinflect(s: String): List<Deinflected> {
        val out = ArrayList<Deinflected>()
        out += Deinflected(s, 0, emptyList())
        val seen = HashSet<String>()
        seen += "$s#0"
        var i = 0
        while (i < out.size && out.size < 300) {
            val cur = out[i]
            for (r in rules) {
                if (cur.rules != 0 && (cur.rules and r.rulesIn) == 0) continue
                if (!cur.term.endsWith(r.from)) continue
                val t = cur.term.substring(0, cur.term.length - r.from.length) + r.to
                if (t.length < 1 || t == r.to && r.to.length <= 1 && cur.term.length <= r.from.length) continue
                if (!seen.add(t + "#" + r.rulesOut)) continue
                out += Deinflected(t, r.rulesOut, cur.reasons + r.reason)
            }
            i++
        }
        return out
    }

    /** Does a JMdict part-of-speech list ("v5k,vt") fit the word type a deinflection ended on? */
    fun posMatches(rules: Int, pos: String): Boolean {
        if (rules == 0) return true
        for (c in pos.split(',')) {
            if ((rules and WType.V1) != 0 && (c == "v1" || c == "v1-s" || c == "vz")) return true
            if ((rules and WType.V5) != 0 && c.startsWith("v5")) return true
            if ((rules and WType.VS) != 0 && (c == "vs-i" || c == "vs-s")) return true
            if ((rules and WType.VK) != 0 && c == "vk") return true
            if ((rules and WType.ADJ) != 0 && (c == "adj-i" || c == "adj-ix")) return true
        }
        return false
    }

    private fun build(): List<Rule> {
        val r = ArrayList<Rule>()
        fun add(from: String, to: String, inM: Int, outM: Int, why: String) {
            r += Rule(from, to, inM, outM, why)
        }
        val V1 = WType.V1
        val V5 = WType.V5
        val VS = WType.VS
        val VK = WType.VK
        val ADJ = WType.ADJ
        val TE = WType.TE

        // after the masu-stem (godan い-row / ichidan stem)
        val stemForms = listOf(
            "ます" to 0, "ました" to 0, "ません" to 0, "ませんでした" to 0, "ましょう" to 0, "ませ" to 0,
            "たい" to ADJ, "ながら" to 0, "なさい" to 0, "そう" to 0, "すぎる" to V1, "たがる" to V5,
        )
        // godan: dictionary ending, い-row, あ-row, え-row, お-row, te, ta
        val godan = listOf(
            arrayOf("う", "い", "わ", "え", "お", "って", "った"),
            arrayOf("く", "き", "か", "け", "こ", "いて", "いた"),
            arrayOf("ぐ", "ぎ", "が", "げ", "ご", "いで", "いだ"),
            arrayOf("す", "し", "さ", "せ", "そ", "して", "した"),
            arrayOf("つ", "ち", "た", "て", "と", "って", "った"),
            arrayOf("ぬ", "に", "な", "ね", "の", "んで", "んだ"),
            arrayOf("ぶ", "び", "ば", "べ", "ぼ", "んで", "んだ"),
            arrayOf("む", "み", "ま", "め", "も", "んで", "んだ"),
            arrayOf("る", "り", "ら", "れ", "ろ", "って", "った"),
        )
        for (g in godan) {
            val u = g[0]; val i = g[1]; val a = g[2]; val e = g[3]; val o = g[4]; val te = g[5]; val ta = g[6]
            for ((s, inM) in stemForms) add(i + s, u, inM, V5, "polite/stem")
            add(a + "ない", u, ADJ, V5, "negative")
            add(a + "ず", u, 0, V5, "negative")
            add(a + "ずに", u, 0, V5, "negative")
            add(a + "ぬ", u, 0, V5, "negative")
            add(a + "れる", u, V1, V5, "passive")
            add(a + "せる", u, V1, V5, "causative")
            add(a + "す", u, V5, V5, "causative")
            add(e + "る", u, V1, V5, "potential")
            add(e + "ば", u, 0, V5, "conditional")
            add(e, u, 0, V5, "imperative")
            add(o + "う", u, 0, V5, "volitional")
            add(te, u, TE, V5, "te")
            add(ta, u, 0, V5, "past")
            add(ta + "ら", u, 0, V5, "conditional")
            add(ta + "り", u, 0, V5, "tari")
        }
        // 行く is irregular in the te/ta form; ある/なさる/いらっしゃる use い for the masu stem
        add("って", "く", TE, V5, "te")
        add("った", "く", 0, V5, "past")
        add("ったら", "く", 0, V5, "conditional")
        for ((s, inM) in stemForms) add("い$s", "る", inM, V5, "polite")

        // ichidan
        for ((s, inM) in stemForms) add(s, "る", inM, V1, "polite/stem")
        add("ない", "る", ADJ, V1, "negative")
        add("ず", "る", 0, V1, "negative")
        add("ずに", "る", 0, V1, "negative")
        add("ぬ", "る", 0, V1, "negative")
        add("られる", "る", V1, V1, "passive/potential")
        add("れる", "る", V1, V1, "potential")
        add("させる", "る", V1, V1, "causative")
        add("れば", "る", 0, V1, "conditional")
        add("ろ", "る", 0, V1, "imperative")
        add("よ", "る", 0, V1, "imperative")
        add("よう", "る", 0, V1, "volitional")
        add("て", "る", TE, V1, "te")
        add("た", "る", 0, V1, "past")
        add("たら", "る", 0, V1, "conditional")
        add("たり", "る", 0, V1, "tari")

        // する
        val suru = listOf(
            "します" to 0, "しました" to 0, "しません" to 0, "しませんでした" to 0, "しましょう" to 0,
            "したい" to ADJ, "しない" to ADJ, "せず" to 0, "せずに" to 0, "される" to V1, "させる" to V1,
            "させられる" to V1, "できる" to V1, "すれば" to 0, "しろ" to 0, "せよ" to 0, "しよう" to 0,
            "して" to TE, "した" to 0, "したら" to 0, "したり" to 0, "しながら" to 0, "しそう" to 0, "しすぎる" to V1,
        )
        for ((s, inM) in suru) add(s, "する", inM, VS, "suru")

        // 来る / くる
        val kuru = listOf(
            "ます" to 0, "ました" to 0, "ません" to 0, "ませんでした" to 0, "ましょう" to 0, "たい" to ADJ,
            "て" to TE, "た" to 0, "たら" to 0, "たり" to 0, "そう" to 0,
        )
        for ((s, inM) in kuru) {
            add("き$s", "くる", inM, VK, "kuru")
            add("来$s", "来る", inM, VK, "kuru")
        }
        for ((s, inM) in listOf("ない" to ADJ, "ず" to 0, "られる" to V1, "れる" to V1, "させる" to V1, "い" to 0, "よう" to 0)) {
            add("こ$s", "くる", inM, VK, "kuru")
            add("来$s", "来る", inM, VK, "kuru")
        }
        add("くれば", "くる", 0, VK, "conditional")
        add("来れば", "来る", 0, VK, "conditional")

        // i-adjectives (and anything ending in ない/たい)
        add("く", "い", ADJ, ADJ, "adverb")
        add("かった", "い", ADJ, ADJ, "past")
        add("かったら", "い", ADJ, ADJ, "conditional")
        add("くない", "い", ADJ, ADJ, "negative")
        add("くて", "い", ADJ, ADJ, "te")
        add("ければ", "い", ADJ, ADJ, "conditional")
        add("かろう", "い", ADJ, ADJ, "volitional")
        add("さ", "い", 0, ADJ, "noun")
        add("そう", "い", 0, ADJ, "seems")
        add("すぎる", "い", V1, ADJ, "too")
        add("くなる", "い", V5, ADJ, "become")
        add("くする", "い", VS, ADJ, "make")
        add("くありません", "い", 0, ADJ, "polite negative")
        add("なきゃ", "ない", 0, ADJ, "must")
        add("なくちゃ", "ない", 0, ADJ, "must")

        // te-form auxiliaries
        val teAux = listOf(
            "ている" to V1, "てる" to V1, "ておく" to V5, "とく" to V5, "てしまう" to V5, "ちゃう" to V5,
            "てある" to V5, "ていく" to V5, "てく" to V5, "てくる" to VK, "てくれる" to V1, "てもらう" to V5,
            "てあげる" to V1, "てみる" to V1, "てほしい" to ADJ, "てください" to 0, "ても" to 0, "てから" to 0,
            "ては" to 0, "ちゃ" to 0,
        )
        for ((s, inM) in teAux) {
            add(s, "て", inM, TE, "te+aux")
            val voiced = when {
                s.startsWith("ちゃ") -> "じゃ" + s.substring(2)
                s.startsWith("と") -> "ど" + s.substring(1)
                else -> "で" + s.substring(1)
            }
            add(voiced, "で", inM, TE, "te+aux")
        }
        return r
    }
}

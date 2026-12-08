package com.lamboorg.stickycards.data

object Kana {
    fun isHiragana(c: Char) = c in 'ぁ'..'ゟ'
    fun isKatakana(c: Char) = c in '゠'..'ヿ' || c == 'ー'
    fun isKana(c: Char) = isHiragana(c) || isKatakana(c)
    fun isKanji(c: Char) = c in '一'..'鿿' || c in '㐀'..'䶿' || c == '々' || c in '豈'..'﫿'
    fun hasKanji(s: String) = s.any { isKanji(it) }
    fun isJapanese(c: Char) = isKana(c) || isKanji(c)

    fun toHiragana(s: String): String = buildString {
        for (c in s) append(if (c in 'ァ'..'ヶ') (c - 0x60) else c)
    }

    fun toKatakana(s: String): String = buildString {
        for (c in s) append(if (c in 'ぁ'..'ゖ') (c + 0x60) else c)
    }

    private val table: Map<String, String> = run {
        val m = HashMap<String, String>()
        val rows = listOf(
            "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
            "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
            "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
            "sa" to "さ", "shi" to "し", "si" to "し", "su" to "す", "se" to "せ", "so" to "そ",
            "za" to "ざ", "ji" to "じ", "zi" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
            "ta" to "た", "chi" to "ち", "ti" to "ち", "tsu" to "つ", "tu" to "つ", "te" to "て", "to" to "と",
            "da" to "だ", "di" to "ぢ", "du" to "づ", "de" to "で", "do" to "ど",
            "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
            "ha" to "は", "hi" to "ひ", "fu" to "ふ", "hu" to "ふ", "he" to "へ", "ho" to "ほ",
            "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
            "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
            "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
            "ya" to "や", "yu" to "ゆ", "yo" to "よ",
            "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
            "la" to "ら", "li" to "り", "lu" to "る", "le" to "れ", "lo" to "ろ",
            "wa" to "わ", "wi" to "うぃ", "we" to "うぇ", "wo" to "を",
            "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ", "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
            "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ", "she" to "しぇ", "sya" to "しゃ", "syu" to "しゅ", "syo" to "しょ",
            "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ", "je" to "じぇ", "jya" to "じゃ", "jyu" to "じゅ", "jyo" to "じょ",
            "zya" to "じゃ", "zyu" to "じゅ", "zyo" to "じょ",
            "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ", "che" to "ちぇ", "tya" to "ちゃ", "tyu" to "ちゅ", "tyo" to "ちょ",
            "cya" to "ちゃ", "cyu" to "ちゅ", "cyo" to "ちょ",
            "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ", "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
            "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ", "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
            "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ", "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
            "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ", "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ",
            "ve" to "ゔぇ", "vo" to "ゔぉ", "thi" to "てぃ", "dhi" to "でぃ",
            "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ", "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ",
            "xtsu" to "っ", "xtu" to "っ", "ltu" to "っ", "ltsu" to "っ", "nn" to "ん", "n'" to "ん", "-" to "ー",
        )
        for ((k, v) in rows) m[k] = v
        m
    }

    /** "kakuho" -> "かくほ". Returns the input unchanged where it can't convert. */
    fun romajiToHiragana(input: String): String {
        val s = input.lowercase()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            // double consonant -> っ
            if (i + 1 < s.length && c == s[i + 1] && c.isLetter() && c !in "aiueon") {
                sb.append('っ'); i++; continue
            }
            if (c == 'n') {
                val n1 = s.getOrNull(i + 1)
                if (n1 == null || n1 !in "aiueoy'n") { sb.append('ん'); i++; continue }
                if (n1 == '\'') { sb.append('ん'); i += 2; continue }
                if (n1 == 'n') {
                    // "konnichi": the first n is ん, the second starts に. "nn" at the end/before a consonant is one ん.
                    val n2 = s.getOrNull(i + 2)
                    sb.append('ん')
                    i += if (n2 != null && n2 in "aiueoy") 1 else 2
                    continue
                }
            }
            var matched = false
            for (len in 4 downTo 1) {
                if (i + len <= s.length) {
                    val k = s.substring(i, i + len)
                    val v = table[k]
                    if (v != null) {
                        sb.append(v); i += len; matched = true; break
                    }
                }
            }
            if (!matched) { sb.append(c); i++ }
        }
        return sb.toString()
    }

    fun looksLikeRomaji(s: String) = s.isNotBlank() && s.all { it.isLetter() && it.code < 128 || it == '\'' || it == '-' || it == ' ' }
}

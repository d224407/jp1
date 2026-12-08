package io.github.meiiie.hoctiengnhat.core

import java.text.Normalizer

/** Kana conversion, mora units and answer normalisation (port of ja-kana.js). */
object Kana {
    fun hira(s: String): String {
        val n = Normalizer.normalize(s, Normalizer.Form.NFKC)
        val sb = StringBuilder(n.length)
        for (c in n) sb.append(if (c in 'ァ'..'ヶ') (c.code - 96).toChar() else c)
        return sb.toString()
    }

    // romaji -> kana (R) and kana -> romaji (K); insertion order matters for K
    private val R = LinkedHashMap<String, String>()
    private val K = LinkedHashMap<String, String>()

    init {
        val rows = listOf(
            "" to "あいうえお", "k" to "かきくけこ", "s" to "さしすせそ", "t" to "たちつてと",
            "n" to "なにぬねの", "h" to "はひふへほ", "m" to "まみむめも", "r" to "らりるれろ",
            "g" to "がぎぐげご", "z" to "ざじずぜぞ", "d" to "だぢづでど", "b" to "ばびぶべぼ", "p" to "ぱぴぷぺぽ"
        )
        for ((c, ks) in rows) ks.forEachIndexed { i, k ->
            val r = c + "aiueo"[i]
            R[r] = k.toString()
            K[k.toString()] = r
        }
        val extraR = listOf(
            "shi" to "し", "chi" to "ち", "tsu" to "つ", "fu" to "ふ", "ji" to "じ", "ya" to "や", "yu" to "ゆ",
            "yo" to "よ", "wa" to "わ", "wo" to "を", "wi" to "うぃ", "we" to "うぇ", "ye" to "いぇ", "vu" to "ゔ",
            "va" to "ゔぁ", "vi" to "ゔぃ", "ve" to "ゔぇ", "vo" to "ゔぉ", "she" to "しぇ", "je" to "じぇ",
            "che" to "ちぇ", "tsa" to "つぁ", "tsi" to "つぃ", "tse" to "つぇ", "tso" to "つぉ", "ti" to "ち",
            "di" to "ぢ", "tu" to "つ", "du" to "づ", "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ",
            "thi" to "てぃ", "dhi" to "でぃ", "twu" to "とぅ", "dwu" to "どぅ", "whu" to "う", "wha" to "うぁ",
            "whi" to "うぃ", "whe" to "うぇ", "who" to "うぉ", "kwa" to "くぁ", "gwa" to "ぐぁ"
        )
        for ((k, v) in extraR) R[k] = v
        val extraK = listOf(
            "し" to "shi", "ち" to "chi", "つ" to "tsu", "ふ" to "fu", "じ" to "ji", "ぢ" to "ji", "づ" to "zu",
            "や" to "ya", "ゆ" to "yu", "よ" to "yo", "わ" to "wa", "を" to "wo", "ゐ" to "wi", "ゑ" to "we",
            "ん" to "n", "ゔ" to "vu"
        )
        for ((k, v) in extraK) K[k] = v
        val yoon = listOf(
            "ky" to "き", "gy" to "ぎ", "sh" to "し", "sy" to "し", "ch" to "ち", "ty" to "ち", "cy" to "ち",
            "ny" to "に", "hy" to "ひ", "my" to "み", "ry" to "り", "by" to "び", "py" to "ぴ", "j" to "じ",
            "jy" to "じ", "zy" to "じ", "dy" to "ぢ", "fy" to "ふ", "vy" to "ゔ"
        )
        val smallY = listOf("a" to "ゃ", "u" to "ゅ", "o" to "ょ")
        for ((c, k) in yoon) for ((v, s) in smallY) R[c + v] = k + s
        val small = listOf(
            "a" to "ぁ", "i" to "ぃ", "u" to "ぅ", "e" to "ぇ", "o" to "ぉ", "ya" to "ゃ", "yu" to "ゅ",
            "yo" to "ょ", "wa" to "ゎ", "tsu" to "っ", "tu" to "っ"
        )
        for ((c, k) in small) {
            R["x$c"] = k
            R["l$c"] = k
        }
        for ((r, k) in R.entries.toList()) if (k.length > 1 && !K.containsKey(k)) K[k] = r
    }

    private val romajiOnly = Regex("^[a-zāīūēōâîûêô'’-]+$")
    private val kanaOnly = Regex("^[ぁ-ゖー]+$")
    private val smallKana = "ゃゅょぁぃぅぇぉゎ"
    private val consonants = "bcdfghjkpqrstvwxyz"

    fun toKana(value: String): String {
        val greeting = value.trim().lowercase()
        if (greeting == "konnichiwa") return "こんにちは"
        if (greeting == "konbanwa") return "こんばんは"
        val src = hira(value).lowercase()
            .replace('’', '\'')
            .replace(Regex("[āâ]"), "aa")
            .replace(Regex("[īî]"), "ii")
            .replace(Regex("[ūû]"), "uu")
            .replace(Regex("[ēê]"), "ee")
            .replace(Regex("[ōô]"), "ou")
            .replace(Regex("\\s"), "")
        val out = StringBuilder()
        var i = 0
        while (i < src.length) {
            val c = src[i]
            val next = if (i + 1 < src.length) src[i + 1] else null
            if (c == 'n') {
                if (next == '\'') { out.append('ん'); i += 2; continue }
                if (next == 'n') {
                    out.append('ん')
                    val after = if (i + 2 < src.length) src[i + 2] else '!'
                    i += if (after in "aiueoy") 1 else 2
                    continue
                }
                if (next == null || next !in "aiueoy") { out.append('ん'); i++; continue }
            }
            if ((c in consonants && next == c) || src.startsWith("tch", i)) { out.append('っ'); i++; continue }
            var found = false
            for (n in 4 downTo 1) {
                val k = R[src.substring(i, minOf(src.length, i + n))]
                if (k != null) { out.append(k); i += n; found = true; break }
            }
            if (!found) { out.append(if (c == '-') 'ー' else c); i++ }
        }
        return out.toString()
    }

    fun morae(value: String): List<String> {
        val out = ArrayList<String>()
        for (c in hira(value)) {
            if (c in smallKana && out.isNotEmpty() && out.last() !in listOf("っ", "ん", "ー")) {
                out[out.size - 1] = out.last() + c
            } else if (c in 'ぁ'..'ゖ' || c == 'ー') out.add(c.toString())
        }
        return out
    }

    fun toRomaji(value: String): String {
        val h = hira(value)
        if (h == "こんにちは") return "konnichiwa"
        if (h == "こんばんは") return "konbanwa"
        val a = morae(value)
        val out = StringBuilder()
        for (i in a.indices) {
            val m = a[i]
            if (m == "っ") {
                val next = K[a.getOrNull(i + 1) ?: ""] ?: ""
                out.append(if (next.startsWith("ch")) "t" else if (next.isNotEmpty()) next.substring(0, 1) else "xtsu")
                continue
            }
            if (m == "ー") {
                val s = out.toString()
                val idx = s.indexOfLast { it in "aeiou" }
                if (idx >= 0) out.append(s[idx])
                continue
            }
            if (m == "ん") {
                val next = K[a.getOrNull(i + 1) ?: ""] ?: ""
                out.append(if (next.isNotEmpty() && next[0] in "aiueoy") "n'" else "n")
                continue
            }
            out.append(K[m] ?: K[m.substring(0, 1)] ?: m)
        }
        return out.toString()
    }

    // Keep mora boundaries: ん + あ must not collapse to な
    fun soundKey(s: String): String {
        val kana = toKana(s)
        if (!kanaOnly.matches(kana)) return hira(s).trim().lowercase()
        var prev = ""
        val parts = ArrayList<String>()
        for (m in morae(kana)) {
            val vowel = if (prev.isNotEmpty() && prev.last() in "aiueo") prev.last().toString() else ""
            if (m == "ー") { parts.add(vowel.ifEmpty { "ー" }); continue }
            val r = K[m] ?: m
            val normalized = if (r == "u" && vowel == "o") "o" else if (r == "i" && vowel == "e") "e" else r
            prev = r
            parts.add(normalized)
        }
        return parts.joinToString("|")
    }

    fun norm(s: String): String {
        val t = Normalizer.normalize(s, Normalizer.Form.NFKC).trim().lowercase()
            .replace(Regex("[\\s。、！？.,!?]"), "")
        return if (romajiOnly.matches(t)) toKana(t) else hira(t)
    }

    /** All accepted normalised spellings of a word. */
    fun accepts(kanji: String, kana: String, romaji: String): List<String> {
        val forms = listOf(kanji, kana, romaji).filter { it.isNotEmpty() }
        val set = LinkedHashSet<String>()
        for (f in forms) { set.add(norm(f)); set.add(soundKey(f)) }
        return set.toList()
    }

    fun matches(input: String, kanji: String, kana: String, romaji: String): Boolean {
        val n = norm(input)
        if (n.isEmpty()) return false
        val key = soundKey(input)
        return listOf(kanji, kana, romaji).filter { it.isNotEmpty() }.any { norm(it) == n || soundKey(it) == key }
    }
}

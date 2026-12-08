package io.github.meiiie.hoctiengnhat.core

import kotlin.math.*

/** Mora-level pronunciation scoring: CTC Viterbi forced alignment plus free greedy decode. */
object Phone {
    class Mora(val kana: String, val ph: List<String>, var alt: List<List<String>>? = null, val kind: String, var devoice: Boolean = false)

    class MoraScore(
        val kana: String, val kind: String, val score: Double, val st: String, val devoiced: Boolean = false,
        val rival: String? = null, val expected: String? = null, val t0: Int? = null, val t1: Int? = null, val hint: String = "",
    )

    class Result(val score: Int, val empty: Boolean, val morae: List<MoraScore>, val heard: String, val expected: String = "", val extra: Int = 0)

    class Heard(val s: String, val t: Int, val p: Double)

    private class Tok(val p: String, val k: Int, val id: Int)
    private class Ph(val tok: Tok, val g: Double, val rival: String?, val frames: Int, val t0: Int?, val t1: Int?) { var edit: String? = null }
    private class Aligned(val score: Double, val span: List<List<Int>>, val toks: List<Tok>, val choice: IntArray)

    val MORA_HINT = mapOf(
        "sokuon" to "Âm ngắt っ: dừng một nhịp trước phụ âm sau.",
        "n" to "Âm ん: giữ trọn một nhịp, đừng nuốt.",
        "long" to "Trường âm: kéo dài nguyên âm đủ hai nhịp.",
        "mora" to "",
    )

    private val BASE = HashMap<String, List<String>>()
    private fun row(c: String, ks: String, vs: String = "aiueo") {
        ks.forEachIndexed { i, k -> if (k != '_') BASE[k.toString()] = (if (c.isEmpty()) listOf() else listOf(c)) + vs[i].toString() }
    }
    private val YO = mapOf('ゃ' to "a", 'ゅ' to "u", 'ょ' to "o")
    private val PAL = mapOf('き' to "ky", 'ぎ' to "gy", 'し' to "sh", 'じ' to "j", 'ち' to "ch", 'ぢ' to "j", 'に' to "ny", 'ひ' to "hy", 'び' to "by", 'ぴ' to "py", 'み' to "my", 'り' to "ry")
    private val SMALLV = mapOf('ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o")
    private val SPECIAL = mapOf(
        "てぃ" to listOf("t", "i"), "でぃ" to listOf("d", "i"), "とぅ" to listOf("t", "u"), "どぅ" to listOf("d", "u"),
        "ふぁ" to listOf("f", "a"), "ふぃ" to listOf("f", "i"), "ふぇ" to listOf("f", "e"), "ふぉ" to listOf("f", "o"),
        "しぇ" to listOf("sh", "e"), "じぇ" to listOf("j", "e"), "ちぇ" to listOf("ch", "e"),
        "つぁ" to listOf("ts", "a"), "つぃ" to listOf("ts", "i"), "つぇ" to listOf("ts", "e"), "つぉ" to listOf("ts", "o"),
        "うぃ" to listOf("w", "i"), "うぇ" to listOf("w", "e"), "うぉ" to listOf("w", "o"), "いぇ" to listOf("y", "e"),
        "ゔぁ" to listOf("v", "a"), "ゔぃ" to listOf("v", "i"), "ゔぇ" to listOf("v", "e"), "ゔぉ" to listOf("v", "o"),
        "くぁ" to listOf("kw", "a"), "ぐぁ" to listOf("gw", "a"),
    )
    private val VOICELESS = setOf("k", "s", "sh", "t", "ch", "ts", "h", "f", "p", "hy", "ky", "py", "cl")
    private val SKIP = setOf("pau", "sil", "SOS", "EOS", "UNK")

    init {
        row("", "あいうえお"); row("k", "かきくけこ"); row("s", "さ_すせそ"); row("t", "た__てと"); row("n", "なにぬねの")
        row("h", "はひふへほ"); row("m", "まみむめも"); row("r", "らりるれろ"); row("g", "がぎぐげご"); row("z", "ざ_ずぜぞ")
        row("d", "だ__でど"); row("b", "ばびぶべぼ"); row("p", "ぱぴぷぺぽ")
        BASE.putAll(mapOf(
            "し" to listOf("sh", "i"), "ち" to listOf("ch", "i"), "つ" to listOf("ts", "u"), "ひ" to listOf("h", "i"),
            "ふ" to listOf("f", "u"), "は" to listOf("h", "a"), "じ" to listOf("j", "i"), "ぢ" to listOf("j", "i"),
            "づ" to listOf("z", "u"), "や" to listOf("y", "a"), "ゆ" to listOf("y", "u"), "よ" to listOf("y", "o"),
            "わ" to listOf("w", "a"), "を" to listOf("o"), "ゔ" to listOf("v", "u"), "ゐ" to listOf("i"), "ゑ" to listOf("e"),
        ))
    }

    private fun vowelOf(ph: List<String>) = ph.last()

    fun morae(kana: String): List<Mora> {
        val s = Kana.hira(kana).replace(Regex("[\\s・、。！？!?]"), "")
        val out = ArrayList<Mora>()
        var i = 0
        while (i < s.length) {
            val c = s[i]; val n = s.getOrNull(i + 1)
            if (n != null) {
                val sp = SPECIAL["" + c + n]
                if (sp != null) { out.add(Mora("" + c + n, sp, kind = "mora")); i += 2; continue }
                if (YO[n] != null && PAL[c] != null) { out.add(Mora("" + c + n, listOf(PAL[c]!!, YO[n]!!), kind = "mora")); i += 2; continue }
            }
            if (c == 'っ') { out.add(Mora("$c", listOf("cl"), kind = "sokuon")); i++; continue }
            if (c == 'ん') { out.add(Mora("$c", listOf("N"), kind = "n")); i++; continue }
            if (c == 'ー') { val p = out.lastOrNull(); out.add(Mora("$c", listOf(if (p != null) vowelOf(p.ph) else "a"), kind = "long")); i++; continue }
            if (SMALLV[c] != null) { out.add(Mora("$c", listOf(SMALLV[c]!!), kind = "mora")); i++; continue }
            val b = BASE["$c"]
            if (b == null) { i++; continue }
            val p = out.lastOrNull()
            val pv = if (p != null && p.kind != "sokuon" && p.kind != "n") vowelOf(p.ph) else null
            when {
                c == 'う' && (pv == "o" || pv == "u") -> out.add(Mora("$c", listOf(pv), listOf(listOf("u")), "long"))
                c == 'い' && pv == "e" -> out.add(Mora("$c", listOf("e"), listOf(listOf("i")), "long"))
                b.size == 1 && pv == b[0] -> out.add(Mora("$c", b.toList(), kind = "long"))
                else -> {
                    val last = i == s.length - 1 && i > 0
                    val alt = if (c == 'は' && last) listOf(listOf("w", "a")) else if (c == 'へ' && last) listOf(listOf("e")) else null
                    out.add(Mora("$c", b.toList(), alt, "mora"))
                }
            }
            i++
        }
        out.forEachIndexed { k, m ->
            val v = vowelOf(m.ph); val c = m.ph[0]
            if (m.ph.size < 2 || (v != "i" && v != "u") || c !in VOICELESS) return@forEachIndexed
            val nx = out.getOrNull(k + 1)
            val nc = if (nx != null && nx.ph.size > 1) nx.ph[0] else if (nx != null && nx.kind == "sokuon") "cl" else null
            if ((nc != null && nc in VOICELESS) || (nx == null && (c == "s" || c == "sh"))) {
                m.alt = (m.alt ?: listOf()) + listOf(m.ph.dropLast(1) + v.uppercase())
                m.devoice = true
            }
        }
        return out
    }

    fun logSoftmax(lg: FloatArray, T: Int, V: Int): FloatArray {
        val o = FloatArray(T * V)
        for (t in 0 until T) {
            var m = -1e30f
            for (v in 0 until V) m = max(m, lg[t * V + v])
            var s = 0.0
            for (v in 0 until V) s += exp((lg[t * V + v] - m).toDouble())
            val l = m + ln(s).toFloat()
            for (v in 0 until V) o[t * V + v] = lg[t * V + v] - l
        }
        return o
    }

    fun greedy(lp: FloatArray, T: Int, V: Int, inv: Array<String?>): List<Heard> {
        val out = ArrayList<Heard>(); var prev = -1
        for (t in 0 until T) {
            var b = 0; var bv = -1e30f
            for (v in 0 until V) if (lp[t * V + v] > bv) { bv = lp[t * V + v]; b = v }
            val name = inv.getOrNull(b)
            if (b != prev && b != 0 && name != null && name !in SKIP) out.add(Heard(name, t, exp(bv.toDouble())))
            prev = b
        }
        return out
    }

    private fun align(lp: FloatArray, T: Int, V: Int, ids: Map<String, Int>, ms: List<Mora>): Aligned {
        val choice = IntArray(ms.size)
        fun tokensFor(ch: IntArray): List<Tok> {
            val toks = ArrayList<Tok>()
            ms.forEachIndexed { k, m -> (listOf(m.ph) + (m.alt ?: listOf()))[ch[k]].forEach { p -> toks.add(Tok(p, k, ids[p] ?: 0)) } }
            return toks
        }
        fun viterbi(toks: List<Tok>): Triple<Double, List<List<Int>>, List<Tok>> {
            val L = toks.size; val S = 2 * L + 1; val NEG = -1e30
            var prev = DoubleArray(S) { NEG }; var cur = DoubleArray(S)
            val bp = IntArray(T * S)
            fun lab(s: Int) = if (s % 2 == 1) toks[(s - 1) / 2].id else 0
            prev[0] = lp[0].toDouble(); if (S > 1) prev[1] = lp[lab(1)].toDouble()
            for (t in 1 until T) {
                for (s in 0 until S) {
                    var b = prev[s]; var a = s
                    if (s > 0 && prev[s - 1] > b) { b = prev[s - 1]; a = s - 1 }
                    if (s > 1 && s % 2 == 1 && lab(s) != lab(s - 2) && prev[s - 2] > b) { b = prev[s - 2]; a = s - 2 }
                    cur[s] = b + lp[t * V + lab(s)]; bp[t * S + s] = a
                }
                val tmp = prev; prev = cur; cur = tmp
            }
            var s = S - 1
            if (S > 1 && prev[S - 2] > prev[S - 1]) s = S - 2
            val score = prev[s]
            val span = List(L) { ArrayList<Int>() }
            val path = IntArray(T)
            for (t in T - 1 downTo 0) { path[t] = s; if (t > 0) s = bp[t * S + s] }
            for (t in 0 until T) if (path[t] % 2 == 1) span[(path[t] - 1) / 2].add(t)
            return Triple(score, span, toks)
        }
        fun run(ch: IntArray) = viterbi(tokensFor(ch))
        var best = run(choice)
        ms.forEachIndexed { k, m ->
            val n = 1 + (m.alt?.size ?: 0)
            for (o in 1 until n) {
                val ch = choice.copyOf(); ch[k] = o
                val r = run(ch)
                if (r.first > best.first) { best = r; choice[k] = o }
            }
        }
        return Aligned(best.first, best.second, best.third, choice)
    }

    fun score(logits: FloatArray, T: Int, V: Int, vocab: Map<String, Int>, kana: String): Result? {
        val inv = arrayOfNulls<String>(V)
        vocab.forEach { (k, v) -> if (v in 0 until V) inv[v] = k }
        val lp = logSoftmax(logits, T, V)
        val ms = morae(kana)
        if (ms.isEmpty()) return null
        val heard = greedy(lp, T, V, inv)
        if (heard.isEmpty()) return Result(0, true, ms.map { MoraScore(it.kana, it.kind, 0.0, "del") }, "")
        val al = align(lp, T, V, vocab, ms)
        val toks = al.toks
        val phs = toks.mapIndexed { i, tk ->
            val fr = al.span[i]
            if (fr.isEmpty()) return@mapIndexed Ph(tk, 0.0, null, 0, null, null)
            var sum = 0.0; var comp = 0.0
            val counts = LinkedHashMap<String, Int>()
            for (t in fr) {
                sum += exp(lp[t * V + tk.id].toDouble())
                var bo = 0.0; var bi = 0
                for (v in 1 until V) if (v != tk.id) { val q = exp(lp[t * V + v].toDouble()); if (q > bo) { bo = q; bi = v } }
                comp += bo
                val key = inv[bi] ?: ""
                counts[key] = (counts[key] ?: 0) + 1
            }
            val pe = sum / fr.size; val po = comp / fr.size
            val rival = counts.entries.maxByOrNull { it.value }!!.key
            Ph(tk, pe / (pe + po + 1e-6), rival, fr.size, fr.first(), fr.last())
        }
        val H = heard.map { it.s.lowercase() }; val R = toks.map { it.p.lowercase() }
        val D = Array(R.size + 1) { i -> IntArray(H.size + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..R.size) for (j in 1..H.size)
            D[i][j] = minOf(D[i - 1][j] + 1, D[i][j - 1] + 1, D[i - 1][j - 1] + if (R[i - 1] == H[j - 1]) 0 else 1)
        val miss = arrayOfNulls<String>(R.size)
        run {
            var i = R.size; var j = H.size
            while (i > 0) {
                if (j > 0 && D[i][j] == D[i - 1][j - 1] + if (R[i - 1] == H[j - 1]) 0 else 1) {
                    miss[i - 1] = if (R[i - 1] == H[j - 1]) null else "sub:" + H[j - 1]; i--; j--
                } else if (D[i][j] == D[i - 1][j] + 1) { miss[i - 1] = "del"; i-- } else j--
            }
        }
        phs.forEachIndexed { i, p -> p.edit = miss[i] }
        val out = ms.mapIndexed { k, m ->
            val mine = phs.filter { it.tok.k == k }
            val g = mine.minOf { it.g }
            val worst = mine.reduce { a, b -> if (a.g < b.g) a else b }
            var sc = max(0.0, min(1.0, (g - .15) / .6))
            var st = if (sc >= .75) "ok" else if (sc >= .4) "close" else "sub"
            val ed = mine.firstOrNull { it.edit != null }
            val finalDevoice = k == ms.size - 1 && ed != null && ed.edit == "del" && ed.tok.p.length == 1 && ed.tok.p[0] in "iuIU" && m.ph[0] in VOICELESS
            if (ed != null && !finalDevoice) {
                if (ed.edit == "del") { sc = min(sc, if (m.kind == "long") .35 else .25); st = if (m.kind == "long") "short" else "del" }
                else if (sc > .6) { sc = .6; st = "close" }
            }
            val opt = al.choice[k]
            val altv = m.alt?.getOrNull(opt - 1)
            MoraScore(
                m.kana, m.kind, sc, st,
                devoiced = m.devoice && opt > 0 && altv != null && (altv.joinToString("").lastOrNull() in listOf('I', 'U')),
                rival = if (worst.g < .5) worst.rival else null, expected = worst.tok.p,
                t0 = mine.first().t0, t1 = mine.last().t1, hint = if (st == "ok") "" else MORA_HINT[m.kind] ?: "",
            )
        }
        val extra = max(0, heard.size - toks.size)
        val bad = out.count { it.st != "ok" }
        var total = out.sumOf { it.score } / out.size
        total *= .85.pow(bad) * max(.5, 1 - .08 * extra)
        return Result(Pitch.jsRound(100 * total).toInt(), false, out, heard.joinToString(" ") { it.s }, toks.joinToString(" ") { it.p }, extra)
    }

    class PitchFit(
        val ok: Boolean, val means: List<Double?>, val ref: IntArray? = null, val heard: Int? = null,
        val match: Boolean? = null, val margin: Double = 0.0, val confident: Boolean = false, val accent: Int? = null,
    )

    /** Median F0 per mora, then best-fitting accent pattern by correlation. */
    fun pitch(pcm: FloatArray, res: Result, frameSec: Double, accent: Int?, pad: Int): PitchFit {
        val tr = Pitch.track(pcm, 16000)
        val st = tr.f0.map { if (it.isNaN()) null else 12 * log2(it / 100) }
        val starts = res.morae.map { it.t0 }
        fun toF(t: Int) = Pitch.jsRound((t * frameSec - pad / 16000.0) / tr.hop).toInt()
        val means = res.morae.mapIndexed { k, m ->
            val t0 = m.t0 ?: return@mapIndexed null
            val nx = starts.drop(k + 1).firstOrNull { it != null }
            val a = max(0, toF(t0)); val b = min(st.size, if (nx != null) toF(nx) else toF(m.t1 ?: t0) + 12)
            if (a >= b) return@mapIndexed null
            Pitch.median(st.subList(a, b).filterNotNull())
        }
        val ok = means.filterNotNull()
        if (ok.size < 2) return PitchFit(false, means)
        val mid = ok.sorted()[ok.size shr 1]
        val centred = means.map { it?.minus(mid) }
        val n = res.morae.size
        val ref = Pitch.pattern(n, accent) ?: return PitchFit(true, centred)
        val idx = centred.indices.filter { centred[it] != null }
        val fit = ArrayList<Double>()
        for (a in 0..n) {
            val p = Pitch.pattern(n, a)!!
            val e = idx.map { p[it].toDouble() }; val mv = idx.map { centred[it]!! }
            val me = e.average(); val mm = mv.average()
            var c = 0.0; var se = 0.0; var sm = 0.0
            e.indices.forEach { k -> c += (e[k] - me) * (mv[k] - mm); se += (e[k] - me).pow(2); sm += (mv[k] - mm).pow(2) }
            fit.add(if (se != 0.0 && sm != 0.0) c / sqrt(se * sm) else -1.0)
        }
        val heardAcc = fit.indexOf(fit.max())
        fun same(x: Int, y: Int) = x == y || (x == 0 && y == n) || (x == n && y == 0)
        val acc = accent!!
        val match = if (n < 2) null else same(heardAcc, acc)
        val margin = fit[heardAcc] - max(fit.filterIndexed { a, _ -> !same(a, heardAcc) }.maxOrNull() ?: -1.0, -1.0)
        return PitchFit(true, centred, ref, heardAcc, match, margin, margin > .25, acc)
    }
}

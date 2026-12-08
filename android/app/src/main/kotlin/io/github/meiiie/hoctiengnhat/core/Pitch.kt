package io.github.meiiie.hoctiengnhat.core

import kotlin.math.*

/** F0 contour estimates (autocorrelation) and comparison with dictionary accent. */
object Pitch {
    class Track(val f0: DoubleArray, val hop: Double = 0.01) // NaN = unvoiced

    class Transition(val mora: Int, val expected: Int, val delta: Double?, val match: Boolean?)

    class Compare(
        val ok: Boolean, val reason: String? = null, val similar: Boolean = false,
        val means: List<Double?> = emptyList(), val transitions: List<Transition> = emptyList(),
        val voicedFraction: Double = 0.0,
    )

    class Analysis(val compare: Compare, val expected: IntArray?, val duration: Double)

    fun jsRound(x: Double) = floor(x + 0.5)

    fun median(a: List<Double>): Double? = if (a.isEmpty()) null else a.sorted()[a.size shr 1]

    /** Per-mora high(1)/low(0) pattern for an accent nucleus; null when invalid. */
    fun pattern(count: Int, accent: Int?, particle: Boolean = false): IntArray? {
        if (accent == null || accent < 0 || accent > count || count < 1) return null
        return IntArray(count + if (particle) 1 else 0) { i ->
            if (accent == 1) (if (i == 0) 1 else 0)
            else if (i == 0) 0
            else if (accent == 0 || i < accent) 1 else 0
        }
    }

    fun track(x: FloatArray, sr: Int = 16000): Track {
        val win = jsRound(sr * .04).toInt(); val hop = jsRound(sr * .01).toInt()
        val lo = floor(sr / 500.0).toInt(); val hi = ceil(sr / 70.0).toInt()
        val f0 = ArrayList<Double>()
        var s = 0
        val r = DoubleArray(hi + 2)
        while (s + win + hi < x.size) {
            var e = 0.0
            for (i in 0 until win) e += x[s + i].toDouble() * x[s + i]
            if (e / win < 1e-5) { f0.add(Double.NaN); s += hop; continue }
            r.fill(0.0)
            var best = 0.0
            for (lag in lo..hi + 1) {
                var c = 0.0; var e2 = 0.0
                for (i in 0 until win) { val y = x[s + i + lag].toDouble(); c += x[s + i] * y; e2 += y * y }
                r[lag] = c / sqrt(e * e2 + 1e-12)
                if (lag <= hi) best = max(best, r[lag])
            }
            var peak = 0
            for (l in lo + 1..hi) if (r[l] >= best * .85 && r[l] >= r[l - 1] && r[l] >= r[l + 1]) { peak = l; break }
            if (best < .65 || peak == 0) { f0.add(Double.NaN); s += hop; continue }
            val d = r[peak - 1] - 2 * r[peak] + r[peak + 1]
            val off = if (d < 0) .5 * (r[peak - 1] - r[peak + 1]) / d else 0.0
            f0.add(sr / (peak + max(-.5, min(.5, off))))
            s += hop
        }
        return Track(f0.toDoubleArray())
    }

    fun compare(f0: DoubleArray, expected: IntArray?): Compare {
        if (expected == null || expected.size < 2) return Compare(false, "Không đủ chuyển động cao độ để so sánh từ một mora.")
        val first = f0.indexOfFirst { it > 0 }
        if (first < 0) return Compare(false, "Chưa nhận được cao độ rõ. Bạn có thể nghe lại bản ghi.")
        val last = f0.indexOfLast { it > 0 }
        val part = f0.slice(first..last)
        val voiced = part.filter { it.isFinite() && it in 70.0..500.0 }
        if (voiced.size < max(12, expected.size * 4) || voiced.size.toDouble() / part.size < .35)
            return Compare(false, "Có quá ít đoạn hữu thanh để ước lượng. Hãy nghe và đối chiếu.")
        val base = median(voiced)!!
        val contour = part.map { if (it in 70.0..500.0) 12 * log2(it / base) else null }
        val n = expected.size
        val means = (0 until n).map { i ->
            val a = floor(part.size.toDouble() * i / n).toInt(); val b = floor(part.size.toDouble() * (i + 1) / n).toInt()
            val v = contour.subList(a, b).filterNotNull()
            if (v.size >= max(3.0, (b - a) * .25)) median(v) else null
        }
        val tr = (1 until means.size).map { i ->
            val a = means[i - 1]; val b = means[i]; val want = expected[i] - expected[i - 1]
            Transition(
                i + 1, want,
                if (a == null || b == null) null else round((b - a) * 100) / 100.0,
                if (a == null || b == null) null else if (want == 0) abs(b - a) < 2.5 else want * (b - a) > .8,
            )
        }
        val measured = tr.filter { it.match != null }
        if (measured.size < max(1.0, tr.size * .5)) return Compare(false, "Các khoảng mora chưa có đủ cao độ rõ để đối chiếu.")
        return Compare(true, null, measured.all { it.match == true }, means, tr, voiced.size.toDouble() / part.size)
    }

    fun analyse(pcm: FloatArray, sr: Int, kana: String, accent: Int?): Analysis {
        val expected = pattern(Kana.morae(kana).size, accent)
            ?: return Analysis(Compare(false, "Từ này chưa có mẫu cao độ từ nguồn đã đối chiếu."), null, 0.0)
        val t = track(pcm, sr)
        return Analysis(compare(t.f0, expected), expected, pcm.size.toDouble() / sr)
    }
}

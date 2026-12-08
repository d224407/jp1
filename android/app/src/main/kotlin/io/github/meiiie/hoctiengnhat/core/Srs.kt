package io.github.meiiie.hoctiengnhat.core

import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** Card record; field names match the backup JSON. */
class Card(
    var state: String = "new",
    var step: Int = 0,
    var ef: Double = 2.5,
    var ivl: Int = 0,
    var due: Long = 0,
    var reps: Int = 0,
    var lapses: Int = 0,
    var last: Long = 0,
    var s: Double = 0.0,
    var d: Double = 0.0,
    var lapseInt: Int = 0,
    var leech: Boolean = false,
    var susp: Boolean = false,
    var leechNew: Boolean = false,
    var hasState: Boolean = true,
    var fwd: Long = 0,
) {
    fun copy() = Card(state, step, ef, ivl, due, reps, lapses, last, s, d, lapseInt, leech, susp, leechNew, hasState, fwd)
}

class Opt(
    val algo: String = "fsrs",
    val retention: Double = 0.9,
    val fuzz: Boolean = true,
    val rnd: () -> Double = { Math.random() },
    val load: ((Int) -> Int)? = null,
    val sib: ((Int) -> Boolean)? = null,
)

class Preview(val days: Int?, val ms: Long)

/** FSRS-6 (port of ts-fsrs, short-term enabled, no fuzz, steps 1m 10m / 10m). */
object Fsrs {
    val W = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
        1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542
    )
    private const val S_MIN = 0.001
    private const val S_MAX = 36500.0
    private const val MAX_IVL = 36500
    private val LEARN = doubleArrayOf(1.0, 10.0)
    private val RELEARN = doubleArrayOf(10.0)

    fun r8(v: Double) = Math.floor(v * 1e8 + 0.5) / 1e8
    fun jsRound(v: Double) = Math.floor(v + 0.5)
    private fun clamp(v: Double, lo: Double, hi: Double) = min(max(v, lo), hi)

    private val decay get() = -W[20]
    private val factor get() = r8(exp(1.0 / decay * ln(0.9)) - 1)

    fun forgettingCurve(t: Double, s: Double): Double = r8((1 + factor * t / s).pow(decay))

    private fun intervalModifier(ret: Double) = r8((ret.pow(1 / decay) - 1) / factor)
    private fun nextInterval(s: Double, ret: Double): Int {
        val v = min(max(1.0, jsRound(s * intervalModifier(ret))), MAX_IVL.toDouble())
        return v.toInt()
    }

    private fun initD(g: Int) = r8(W[4] - exp((g - 1) * W[5]) + 1)
    private fun initS(g: Int) = max(W[g - 1], 0.1)
    private fun nextD(d: Double, g: Int): Double {
        val s = -W[6] * (g - 3)
        val r = d + r8(s * (10 - d) / 9)
        val mr = r8(W[7] * initD(4) + (1 - W[7]) * r)
        return clamp(mr, 1.0, 10.0)
    }

    private fun recallS(d: Double, s: Double, r: Double, g: Int): Double {
        val hard = if (g == 2) W[15] else 1.0
        val easy = if (g == 4) W[16] else 1.0
        return r8(clamp(s * (1 + exp(W[8]) * (11 - d) * s.pow(-W[9]) * (exp((1 - r) * W[10]) - 1) * hard * easy), S_MIN, S_MAX))
    }

    private fun forgetS(d: Double, s: Double, r: Double) =
        r8(clamp(W[11] * d.pow(-W[12]) * ((s + 1).pow(W[13]) - 1) * exp((1 - r) * W[14]), S_MIN, S_MAX))

    private fun shortS(s: Double, g: Int): Double {
        val r = s.pow(-W[19]) * exp(W[17] * (g - 3 + W[18]))
        val n = if (g >= 2) max(r, 1.0) else r
        return r8(clamp(s * n, S_MIN, S_MAX))
    }

    private class Mem(val d: Double, val s: Double)

    private fun nextMem(d0: Double, s0: Double, delta: Int, g: Int, rIn: Double?): Mem {
        if (d0 == 0.0 && s0 == 0.0) return Mem(clamp(initD(g), 1.0, 10.0), initS(g))
        val r = rIn ?: forgettingCurve(delta.toDouble(), s0)
        val u = if (delta == 0) shortS(s0, g)
        else if (g == 1) {
            val m = forgetS(d0, s0, r)
            val gg = s0 / exp(W[17] * W[18])
            clamp(r8(gg), S_MIN, m)
        } else recallS(d0, s0, r, g)
        return Mem(nextD(d0, g), u)
    }

    /** Result of ts-fsrs next(): scheduling fields only. */
    class Out(var state: Int, var stability: Double, var difficulty: Double, var step: Int,
              var scheduledDays: Int, var lapses: Int, var due: Long)

    // state ints: 0 new, 1 learning, 2 review, 3 relearning
    class T(val state: Int, val s: Double, val d: Double, val step: Int, val reps: Int, val lapses: Int,
            val last: Long, val ivl: Int)

    private class StepInfo(val minutes: Double, val next: Int)

    private fun stepInfo(state: Int, cur: Int, grade: Int): StepInfo? {
        val steps = if (state == 3 || state == 2) RELEARN else LEARN
        val n = steps.size
        if (n == 0 || cur >= n) return null
        val first = steps[0]
        if (state == 2) return if (grade == 1) StepInfo(steps[max(0, cur)], 0) else null
        return when (grade) {
            1 -> StepInfo(first, 0)
            2 -> StepInfo(if (n == 1) jsRound(first * 1.5) else jsRound((first + steps[1]) / 2), cur)
            3 -> if (cur + 1 < n) StepInfo(jsRound(steps[cur + 1]), cur + 1) else null
            else -> null
        }
    }

    private fun utcDay(ms: Long) = Math.floorDiv(ms, 86_400_000L)

    fun next(t: T, now: Long, grade: Int, retention: Double): Out {
        val elapsed = if (t.state != 0 && t.last > 0) (utcDay(now) - utcDay(t.last)).toInt() else 0
        val o = Out(t.state, t.s, t.d, t.step, t.ivl, t.lapses, now)

        fun applySteps(out: Out, g: Int, st: Int) {
            val info = stepInfo(t.state, t.step, g)
            val r = max(0.0, info?.minutes ?: 0.0)
            val nx = max(0, info?.next ?: 0)
            if (r > 0 && r < 1440) {
                out.step = nx; out.scheduledDays = 0; out.state = st
                out.due = now + jsRound(r).toLong() * 60_000L
            } else {
                out.state = 2
                if (r >= 1440) {
                    out.step = nx
                    out.due = now + jsRound(r).toLong() * 60_000L
                    out.scheduledDays = Math.floor(r / 1440).toInt()
                } else {
                    out.step = 0
                    val a = nextInterval(out.stability, retention)
                    out.scheduledDays = a
                    out.due = now + a.toLong() * 86_400_000L
                }
            }
        }

        if (t.state == 0 || t.state == 1 || t.state == 3) {
            val m = nextMem(if (t.state == 0) 0.0 else t.d, if (t.state == 0) 0.0 else t.s, elapsed, grade, null)
            o.difficulty = m.d; o.stability = m.s
            applySteps(o, grade, t.state.let { if (it == 0) 1 else it })
            return o
        }
        // review state
        val r = forgettingCurve(elapsed.toDouble(), t.s)
        val again = nextMem(t.d, t.s, elapsed, 1, r)
        val hard = nextMem(t.d, t.s, elapsed, 2, r)
        val good = nextMem(t.d, t.s, elapsed, 3, r)
        val easy = nextMem(t.d, t.s, elapsed, 4, r)
        var h = nextInterval(hard.s, retention)
        var g = nextInterval(good.s, retention)
        h = min(h, g)
        g = max(g, h + 1)
        val e = max(nextInterval(easy.s, retention), g + 1)
        when (grade) {
            1 -> {
                o.difficulty = again.d; o.stability = again.s
                applySteps(o, 1, 3)
                o.lapses = t.lapses + 1
            }
            2 -> { o.difficulty = hard.d; o.stability = hard.s; o.scheduledDays = h; o.state = 2; o.step = 0
                o.due = now + h * 86_400_000L }
            3 -> { o.difficulty = good.d; o.stability = good.s; o.scheduledDays = g; o.state = 2; o.step = 0
                o.due = now + g * 86_400_000L }
            else -> { o.difficulty = easy.d; o.stability = easy.s; o.scheduledDays = e; o.state = 2; o.step = 0
                o.due = now + e * 86_400_000L }
        }
        return o
    }
}

object Srs {
    const val MIN = 60_000L
    const val DAY = 86_400_000L
    const val MAX_INT = 36500
    const val MIN_INT = 1
    const val START_EASE = 2.5
    const val MIN_EASE = 1.3
    const val DAY_START_HOUR = 4
    const val MAX_LOAD_BALANCE = 90
    const val LEECH = 8
    private val learnSteps = doubleArrayOf(1.0, 10.0)
    private val relearnSteps = doubleArrayOf(10.0)
    private val STN = listOf("new", "learn", "review", "relearn")

    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun dayStart(now: Long): Long {
        var z = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone).withHour(DAY_START_HOUR).withMinute(0).withSecond(0).withNano(0)
        if (z.toInstant().toEpochMilli() > now) z = z.minusDays(1)
        return z.toInstant().toEpochMilli()
    }

    fun dayAt(now: Long, days: Int): Long =
        ZonedDateTime.ofInstant(Instant.ofEpochMilli(dayStart(now)), zone).plusDays(days.toLong()).toInstant().toEpochMilli()

    fun dayIndex(t: Long, now: Long): Int = Fsrs.jsRound((dayStart(t) - dayStart(now)).toDouble() / DAY).toInt()

    fun fuzzRange(ivl: Double): IntArray {
        if (ivl < 2.5) { val r = Fsrs.jsRound(ivl).toInt(); return intArrayOf(r, r) }
        var delta = 1.0
        for ((a, b, f) in listOf(Triple(2.5, 7.0, .15), Triple(7.0, 20.0, .1), Triple(20.0, Double.POSITIVE_INFINITY, .05)))
            delta += f * max(0.0, min(ivl, b) - a)
        val lo = max(2, Fsrs.jsRound(ivl - delta).toInt())
        val hi = min(MAX_INT, Fsrs.jsRound(ivl + delta).toInt())
        return intArrayOf(min(lo, hi), hi)
    }

    private val SIB = doubleArrayOf(1.0, .8, .6, .4, .2, 1e-6, .2, .4, .6, .8, 1.0)

    fun pickInterval(ivl: Double, opt: Opt): Int {
        if (!opt.fuzz) return Fsrs.jsRound(ivl).toInt()
        val (lo, hi) = fuzzRange(ivl).let { it[0] to it[1] }
        if (lo == hi) return lo
        val load = opt.load
        if (load == null || ivl > MAX_LOAD_BALANCE) return Math.floor(lo + opt.rnd() * (hi - lo + 1)).toInt()
        val ts = ArrayList<Int>(); val ws = ArrayList<Double>()
        for (t in lo..hi) {
            val n = load(t)
            var w = if (n == 0) 1.0 else (1.0 / n).pow(2.15) * (1.0 / t).pow(3.0)
            val sib = opt.sib
            if (sib != null) for (k in -5..5) if (sib(t + k)) w *= SIB[k + 5]
            ts.add(t); ws.add(w)
        }
        var x = opt.rnd() * ws.sum()
        for (i in ts.indices) { x -= ws[i]; if (x <= 0) return ts[i] }
        return hi
    }

    fun fresh() = Card()

    /** Upgrade legacy SM-2 record (no state). */
    fun migrate(c: Card?): Card {
        if (c == null) return fresh()
        if (c.hasState) return c
        val o = c.copy(); o.hasState = true
        if (c.ivl >= 1) o.state = "review"
        else if (c.lapses > 0) { o.state = "relearn"; o.step = 0; o.lapseInt = 1 }
        else { o.state = "learn"; o.step = 0 }
        o.ef = max(MIN_EASE, if (c.ef > 0) c.ef else START_EASE)
        return o
    }

    private class Sm(val s: Double, val d: Double)

    private fun memFromSm2(ef: Double, ivl: Double, ret: Double = .9): Sm {
        val w = Fsrs.W
        val decay = -w[20]
        val factor = 0.9.pow(1 / decay) - 1
        val s = max(.001, ivl) * factor / (ret.pow(1 / decay) - 1)
        val d = 11 - (ef - 1) / (exp(w[8]) * s.pow(-w[9]) * expm1((1 - ret) * w[10]))
        return Sm(s, min(10.0, max(1.0, d)))
    }

    private fun stateInt(s: String) = STN.indexOf(s)

    private fun toT(c: Card, now: Long): Fsrs.T? {
        var s = c.s; var d = c.d
        if (c.state == "new") return null
        if (!(s > 0)) {
            if (c.state == "learn" && !(c.reps > 0 && c.ivl > 0)) return null
            val m = memFromSm2(if (c.ef > 0) c.ef else 2.5, max(1, if (c.ivl > 0) c.ivl else if (c.lapseInt > 0) c.lapseInt else 1).toDouble())
            s = m.s; d = m.d
        }
        return Fsrs.T(stateInt(c.state), s, d, c.step, c.reps, c.lapses, if (c.last > 0) c.last else now, c.ivl)
    }

    private fun fsrsAnswer(c: Card, r: Int, now: Long, opt: Opt): Card {
        val t = toT(c, now) ?: Fsrs.T(0, 0.0, 0.0, 0, 0, 0, now, 0)
        val out = Fsrs.next(t, now, r, opt.retention)
        val n = c.copy()
        n.state = STN[out.state]; n.s = out.stability; n.d = out.difficulty; n.step = out.step
        n.reps = c.reps + 1; n.lapses = out.lapses; n.last = now
        if (n.state == "review") {
            val ivl = max(1, out.scheduledDays)
            n.ivl = min(MAX_INT, pickInterval(ivl.toDouble(), opt))
            n.due = dayAt(now, n.ivl)
        } else {
            n.due = out.due
            if (c.state == "review" && r == 1) n.lapseInt = 1
        }
        return n
    }

    private fun clampInt(i: Int) = min(MAX_INT, max(MIN_INT, i))

    private class Ivls(val hard: Int, val good: Int, val easy: Int)

    private fun reviewIvls(c: Card, now: Long): Ivls {
        val elapsed = max(0.0, (dayStart(now) - dayStart(if (c.last > 0) c.last else now)).toDouble() / DAY)
        val late = max(0.0, elapsed - c.ivl)
        val hard = max(c.ivl + 1.0, c.ivl * 1.2)
        val good = max(hard + 1, (c.ivl + late / 2) * c.ef)
        val easy = max(good + 1, (c.ivl + late) * c.ef * 1.3)
        return Ivls(clampInt(Fsrs.jsRound(hard).toInt()), clampInt(Fsrs.jsRound(good).toInt()), clampInt(Fsrs.jsRound(easy).toInt()))
    }

    private fun sm2Answer(c0: Card, r: Int, now: Long, opt: Opt): Card {
        val c = c0.copy()
        c.reps += 1
        val prevLast = c.last
        c.last = now
        fun toReview(ivl: Double, doFuzz: Boolean = true): Card {
            c.state = "review"; c.step = 0
            c.ivl = clampInt(if (doFuzz) pickInterval(ivl, opt) else Fsrs.jsRound(ivl).toInt())
            c.due = dayAt(now, c.ivl); c.lapseInt = 0
            return c
        }
        fun atStep(steps: DoubleArray, i: Int): Card { c.step = i; c.due = now + (steps[i] * MIN).toLong(); return c }
        if (c.state != "review") {
            val relearn = c.state == "relearn"
            val steps = if (relearn) relearnSteps else learnSteps
            if (c.state == "new") c.state = "learn"
            val i = min(c.step, steps.size - 1)
            if (r == 1) return atStep(steps, 0)
            if (r == 2) {
                val d = if (i == 0) (if (steps.size > 1) (steps[0] + steps[1]) / 2 else min(steps[0] * 1.5, steps[0] + 1440)) else steps[i]
                c.step = i; c.due = now + (d * MIN).toLong(); return c
            }
            if (r == 3) {
                if (i + 1 < steps.size) return atStep(steps, i + 1)
                return if (relearn) toReview(max(MIN_INT, if (c.lapseInt > 0) c.lapseInt else 1).toDouble(), false) else toReview(1.0, false)
            }
            return if (relearn) toReview(max(MIN_INT, (if (c.lapseInt > 0) c.lapseInt else 1) + 1).toDouble(), false) else toReview(4.0, false)
        }
        c.last = if (prevLast > 0) prevLast else now
        val iv = reviewIvls(c, now)
        c.last = now
        if (r == 1) {
            c.lapses += 1
            c.ef = max(MIN_EASE, c.ef - .2)
            c.lapseInt = clampInt(0)
            c.state = "relearn"
            return atStep(relearnSteps, 0)
        }
        if (r == 2) { c.ef = max(MIN_EASE, c.ef - .15); return toReview(iv.hard.toDouble()) }
        if (r == 3) return toReview(iv.good.toDouble())
        c.ef += .15
        return toReview(iv.easy.toDouble())
    }

    /** r: 1 Again, 2 Hard, 3 Good, 4 Easy. */
    fun answer(c0: Card?, r: Int, now: Long, opt: Opt): Card {
        val c = migrate(c0)
        val wasReview = c.state == "review"
        val n = if (opt.algo == "sm2") sm2Answer(c, r, now, opt) else fsrsAnswer(c, r, now, opt)
        if (wasReview && r == 1) {
            n.lapses = c.lapses + 1
            if (n.lapses >= LEECH && (n.lapses - LEECH) % (LEECH / 2) == 0) { n.leech = true; n.susp = true; n.leechNew = true }
            else n.leechNew = false
        } else n.leechNew = false
        return n
    }

    fun preview(c: Card?, now: Long, opt: Opt): List<Preview> {
        val o = Opt(opt.algo, opt.retention, opt.fuzz, { .5 }, null, null)
        return (1..4).map { r ->
            val n = answer(c, r, now, o)
            if (n.state == "review") Preview(n.ivl, 0) else Preview(null, n.due - now)
        }
    }

    private fun trimNum(v: Double): String {
        val s = String.format(java.util.Locale.US, "%.1f", v)
        return (if (s.endsWith(".0")) s.dropLast(2) else s).replace('.', ',')
    }

    fun label(p: Preview): String {
        if (p.days != null) {
            val d = p.days
            return if (d < 30) "$d ngày" else if (d < 365) trimNum(d / 30.0) + " th" else trimNum(d / 365.0) + " năm"
        }
        val m = Fsrs.jsRound(p.ms.toDouble() / MIN).toLong()
        return if (m <= 1) "<1p" else if (m < 60) "${m}p" else if (m < 1440) "${Fsrs.jsRound(m / 60.0).toLong()} giờ" else "${Fsrs.jsRound(m / 1440.0).toLong()} ngày"
    }

    fun retrievability(c: Card?, now: Long): Double? {
        if (c == null || c.state == "new") return null
        var s = c.s
        if (!(s > 0)) s = memFromSm2(if (c.ef > 0) c.ef else 2.5, max(1, c.ivl).toDouble()).s
        val t = max(0.0, (now - (if (c.last > 0) c.last else now)).toDouble() / DAY)
        return Fsrs.forgettingCurve(t, s)
    }

    fun isDue(c: Card?, now: Long) = c != null && c.state != "new" && !c.susp && c.due <= now
    fun kind(c: Card?) = if (c == null || c.state == "new") "new" else if (c.state == "review") "review" else "learn"
}

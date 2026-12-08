package io.github.meiiie.hoctiengnhat.data

import io.github.meiiie.hoctiengnhat.core.*
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Study logic over [State]; port of the web app's core (scheduling, queues, logs, streak). */
class Study(val st: State, var words: List<Word>, val onChange: () -> Unit) {
    private val byId get() = words.associateBy { it.id }

    fun today(): String = LocalDate.now().toString()
    private fun addDays(t: String, n: Int) = LocalDate.parse(t).plusDays(n.toLong()).toString()
    private fun dayKey(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()

    fun opt() = Opt(algo = st.str("algo", "fsrs"), retention = st.num("retention", 0.9).takeIf { it > 0 } ?: 0.9)
    fun newPerDay() = LearningPlan.limit(st.user.optString("goal").ifEmpty { null })
    fun goalAns() = st.num("goalAns", 10.0).toInt().coerceAtLeast(1)
    fun rev() = st.bool("rev", true)
    fun studyStart(now: Long = System.currentTimeMillis()) = Srs.dayStart(now)
    fun introduced(id: String) = id in st.intro
    fun unlocked(level: Int) = st.jaUnlocked.optBoolean(level.toString())

    // ---------- deck ----------
    fun deck(): List<Word> {
        val f = st.filter.optString("cefr")
        return words.filter { unlocked(it.level) && (f.isEmpty() || "N${it.level}" == f) && (!st.filter.optBoolean("star") || st.star.optBoolean(it.id)) }
    }

    fun deckName(): String = st.filter.optString("cefr").ifEmpty { "Các cấp đã mở" }

    fun allCards(d: List<Word>): List<StudyCard> {
        val out = ArrayList<StudyCard>(d.size * 2)
        for (w in d) { out.add(StudyCard(w.id, "en")); if (rev()) out.add(StudyCard(w.id, "vi")) }
        return out
    }

    private fun lastMet(id: String): Long = st.ev.optJSONArray(id)?.let { a -> if (a.length() > 0) a.optJSONArray(a.length() - 1)?.optLong(0) else 0L } ?: 0L

    fun orderedDeck(): List<Word> {
        val ids = deck().map { it.id }.toSet()
        val stars = words.filter { st.star.optBoolean(it.id) }.map { it.id }.toSet()
        val order = LearningPlan.orderIds(words.map { it.id }, stars, this::lastMet)
        val m = byId
        return order.filter { it in ids }.mapNotNull { m[it] }
    }

    fun bury(): MutableMap<String, String> {
        val day = dayKey(studyStart())
        if (st.buryDay != day) { st.buryDay = day; st.bury.clear() }
        return st.bury
    }

    fun usage(now: Long = System.currentTimeMillis()) = LearningPlan.usage(st.studyDay, studyStart(now))

    fun queue(cards: List<StudyCard>, now: Long = System.currentTimeMillis()): Queue =
        LearningPlan.queue(cards, st.srs, st.intro, usage(now), orderedDeck().map { it.id }, newPerDay(), bury(), now, Srs.dayAt(now, 1))

    data class Counts(val n: Int, val b: Int, val l: Int, val r: Int)

    fun counts(cards: List<StudyCard>, now: Long = System.currentTimeMillis()): Counts =
        queue(cards, now).let { Counts(it.fresh.size, it.directions.size, it.learningToday, it.review.size) }

    fun nextCard(cards: List<StudyCard>, now: Long, cur: String?): StudyCard? = LearningPlan.next(queue(cards, now), now, cur)

    fun nextDueAt(cards: List<StudyCard>, now: Long): Long? =
        cards.mapNotNull { st.srs[it.cid] }.filter { !it.susp && it.state != "new" && it.due > now }.minOfOrNull { it.due }

    // ---------- logging ----------
    fun active(t: String) = st.log.optJSONObject(t)?.optInt("rev") ?: 0 > 0

    fun streakNow(): Int {
        val fz = frozen().toSet(); var n = 0; var t = today()
        if (!active(t)) t = addDays(t, -1)
        for (k in 0 until 5000) { if (active(t)) n++ else if (t !in fz) break; t = addDays(t, -1) }
        return n
    }

    private fun frozen(): List<String> = st.streak.getJSONArray("frozen").let { a -> List(a.length()) { a.getString(it) } }

    /** Missed days right before today are covered by earned freezes. Returns days used. */
    fun applyFreezes(): Int {
        val s = st.streak; val fz = frozen().toMutableList(); val miss = ArrayList<String>()
        var t = addDays(today(), -1)
        var k = 0
        while (k < 30 && !active(t) && t !in fz) { miss.add(t); t = addDays(t, -1); k++ }
        if (miss.isEmpty() || miss.size >= 30 || miss.size > s.optInt("freeze") || !(active(t) || t in fz)) return 0
        s.put("freeze", s.optInt("freeze") - miss.size)
        s.put("frozen", JSONArray((fz + miss).takeLast(60)))
        onChange(); return miss.size
    }

    private fun logIt(isNew: Boolean) {
        val t = today(); val first = !active(t)
        val l = st.log.optJSONObject(t) ?: JSONObject().put("rev", 0).put("new", 0).also { st.log.put(t, it) }
        l.put("rev", l.optInt("rev") + 1); if (isNew) l.put("new", l.optInt("new") + 1)
        if (first) {
            applyFreezes()
            val n = streakNow(); val s = st.streak
            if (n > 0 && n % 7 == 0 && s.optInt("freeze") < 2 && s.optString("earned") != t) { s.put("freeze", s.optInt("freeze") + 1); s.put("earned", t) }
        }
    }

    // ---------- grading ----------
    class Undo(
        val cid: String, val prev: Card?, val log: String?, val t: String, val buryDay: String, val bury: Map<String, String>,
        val studyDay: String?, val introduced: Long?, val rl: Int, val known: Any?, val done: Int,
    )

    private fun snapshotStudyDay() = st.studyDay?.let { d -> JSONObject().put("start", d.start).put("words", JSONArray(d.words)).put("directions", JSONArray(d.directions)).toString() }

    fun snapshot(x: StudyCard, done: Int): Undo {
        val t = today()
        return Undo(
            x.cid, st.srs[x.cid]?.copy(), st.log.optJSONObject(t)?.toString(), t, st.buryDay, HashMap(st.bury), snapshotStudyDay(),
            st.intro[x.wid], st.revlog.length(), if (st.known.has(x.wid)) st.known.opt(x.wid) else null, done,
        )
    }

    fun undo(u: Undo) {
        if (u.prev != null) st.srs[u.cid] = u.prev else st.srs.remove(u.cid)
        if (u.log != null) st.log.put(u.t, JSONObject(u.log)) else st.log.remove(u.t)
        st.buryDay = u.buryDay; st.bury.clear(); st.bury.putAll(u.bury)
        st.studyDay = u.studyDay?.let { s -> JSONObject(s).let { o ->
            StudyDay(o.optLong("start")).also { d -> o.getJSONArray("words").let { a -> for (i in 0 until a.length()) d.words.add(a.getString(i)) }; o.getJSONArray("directions").let { a -> for (i in 0 until a.length()) d.directions.add(a.getString(i)) } } } }
        val id = u.cid.removeSuffix("~r")
        if (u.introduced == null) st.intro.remove(id) else st.intro[id] = u.introduced
        val rl = st.revlog; while (rl.length() > u.rl) rl.remove(rl.length() - 1)
        if (u.known == null) st.known.remove(id) else st.known.put(id, u.known)
        onChange()
    }

    private fun loadFns(x: StudyCard, now: Long): Opt {
        val per = HashMap<Int, Int>(); var sibDay: Int? = null
        val sib = if (x.dir == "en") x.wid + "~r" else x.wid
        for ((k, c) in st.srs) {
            if (c.state != "review" || c.susp) continue
            val t = Srs.dayIndex(c.due, now); per[t] = (per[t] ?: 0) + 1
            if (k == sib) sibDay = t
        }
        val sd = sibDay
        return Opt(algo = st.str("algo", "fsrs"), retention = opt().retention, load = { per[it] ?: 0 }, sib = if (rev() && sd != null) ({ t: Int -> t == sd }) else null)
    }

    /** Scheduled answer: r = 1 again, 2 hard, 3 good, 4 easy. Returns true when the card became a leech. */
    fun grade(x: StudyCard, r: Int, now: Long = System.currentTimeMillis()): Boolean {
        val prev = st.srs[x.cid]?.let { Srs.migrate(it) }; val kb = Srs.kind(prev)
        val firstWord = !introduced(x.wid)
        val c = Srs.answer(prev, r, now, loadFns(x, now))
        st.srs[x.cid] = c
        if (x.dir == "en") st.known.put(x.wid, r >= 3)
        if (kb == "new") st.studyDay = LearningPlan.record(st.studyDay, st.intro, x, now, studyStart(now))
        logIt(kb == "new" && firstWord)
        val l = st.log.getJSONObject(today()); val key = arrayOf("", "again", "hard", "good", "easy")[r]
        l.put(key, l.optInt(key) + 1)
        if (kb == "review") { l.put("rv", l.optInt("rv") + 1); if (r > 1) l.put("pass", l.optInt("pass") + 1) }
        bury()[x.wid] = x.cid
        st.revlog.put(JSONArray().put(now).put(x.cid).put(r).put(kb).put(c.ivl))
        while (st.revlog.length() > 20000) st.revlog.remove(0)
        var leech = false
        if (c.leechNew) { c.leechNew = false; st.star.put(x.wid, true); leech = true }
        onChange(); return leech
    }

    // ---------- practice (never changes the schedule except bring-forward) ----------
    fun bringForward(id: String, now: Long = System.currentTimeMillis()): Boolean {
        val c = st.srs[id] ?: return false
        if (c.state != "review" || c.susp) return false
        val tm = Srs.dayAt(now, 1)
        if (c.due <= tm || (c.fwd != 0L && Srs.dayIndex(c.fwd, now) == 0)) return false
        c.due = tm; c.fwd = now; return true
    }

    fun practice(w: Word, ok: Boolean, mode: String) {
        st.known.put(w.id, ok)
        val e = st.ev.optJSONArray(w.id) ?: JSONArray().also { st.ev.put(w.id, it) }
        val code = mapOf("cards" to "f", "learn" to "l", "hard" to "l", "listen" to "d", "test" to "t", "match" to "m", "speak" to "s")[mode] ?: "p"
        val row = JSONArray().put(System.currentTimeMillis()).put(code).put(if (ok) 1 else 0)
        if (!ok && mode != "match" && bringForward(w.id)) row.put("fwd")
        e.put(row); while (e.length() > 40) e.remove(0)
        logIt(false); onChange()
    }

    fun miss(id: String) { st.miss.put(id, st.miss.optInt(id) + 1); onChange() }

    // ---------- lifecycle ----------
    fun suspended(w: Word) = st.srs[w.id]?.susp == true || st.srs[w.id + "~r"]?.susp == true

    fun life(w: Word): String {
        val c = st.srs[w.id]
        if (suspended(w)) return "susp"
        if (st.srs[w.id]?.leech == true || st.srs[w.id + "~r"]?.leech == true) return "leech"
        if (bury()[w.id] == "*") return "buried"
        if (c == null || c.state == "new") return "new"
        if (c.state == "learn") return "learn"
        if (c.state == "relearn") return "relearn"
        return if ((if (c.s > 0) c.s else c.ivl.toDouble()) >= 21) "mastered" else "review"
    }

    fun setSuspended(w: Word, on: Boolean) {
        for (id in listOf(w.id, w.id + "~r")) {
            val c = st.srs[id] ?: if (on) Card().also { st.srs[id] = it } else null
            if (c != null) { c.susp = on; if (!on) c.leech = false }
        }
        onChange()
    }

    fun toggleStar(w: Word) { if (st.star.optBoolean(w.id)) st.star.remove(w.id) else st.star.put(w.id, true); onChange() }

    fun hardWords(): List<Word> {
        fun sc(w: Word): Int {
            var s = st.miss.optInt(w.id) * 2 + if (st.star.optBoolean(w.id)) 1 else 0
            for (id in listOf(w.id, w.id + "~r")) st.srs[id]?.let { s += it.lapses * 2 + if (it.leech) 4 else 0 }
            return s
        }
        return deck().map { it to sc(it) }.filter { it.second > 0 }.sortedByDescending { it.second }.map { it.first }
    }

    /** Opens the next level once 80% of the current one is in review. */
    fun unlock() {
        var changed = false
        val lv = listOf(5, 4, 3, 2, 1)
        for (i in 0 until lv.size - 1) {
            val n = lv[i]; val xs = words.filter { it.level == n }
            if (unlocked(n) && xs.isNotEmpty() && xs.count { st.srs[it.id]?.state == "review" }.toDouble() / xs.size >= .8 && !unlocked(n - 1)) {
                st.jaUnlocked.put((n - 1).toString(), true); changed = true
            }
        }
        if (changed) onChange()
    }

    fun levelWords(n: Int) = words.filter { it.level == n }
}

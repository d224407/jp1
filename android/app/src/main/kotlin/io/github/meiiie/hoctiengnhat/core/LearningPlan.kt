package io.github.meiiie.hoctiengnhat.core

/** One studyable card: word id + direction ("en" = forward, "vi" = reverse). */
class StudyCard(val wid: String, val dir: String) {
    val cid: String get() = if (dir == "vi") "$wid~r" else wid
}

class StudyDay(var start: Long = 0, val words: MutableList<String> = mutableListOf(), val directions: MutableList<String> = mutableListOf())

class Usage(val words: Int, val directions: Int)

class Queue(
    val learning: List<StudyCard>,
    val review: List<StudyCard>,
    val fresh: List<StudyCard>,
    val directions: List<StudyCard>,
    val learningToday: Int,
    val due: (String) -> Long,
)

object LearningPlan {
    const val GROUP_SIZE = 25
    const val LEARN_AHEAD = 20 * 60_000L

    fun wordId(cid: String) = cid.removeSuffix("~r")

    fun limit(v: String?): Int {
        val n = v?.trim()?.toIntOrNull() ?: return GROUP_SIZE
        return if (n >= 0) minOf(n, GROUP_SIZE) else GROUP_SIZE
    }

    // Numeric-aware ordinal compare (like localeCompare numeric).
    fun cmp(a: String, b: String): Int {
        var i = 0; var j = 0
        while (i < a.length && j < b.length) {
            if (a[i].isDigit() && b[j].isDigit()) {
                var x = i; while (x < a.length && a[x].isDigit()) x++
                var y = j; while (y < b.length && b[y].isDigit()) y++
                val na = a.substring(i, x).trimStart('0'); val nb = b.substring(j, y).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb); if (c != 0) return c
                i = x; j = y
            } else {
                val c = a[i].compareTo(b[j]); if (c != 0) return c
                i++; j++
            }
        }
        return (a.length - i) - (b.length - j)
    }

    fun groups(ids: List<String>): List<List<String>> {
        require(ids.toSet().size == ids.size) { "Duplicate word ID" }
        return ids.sortedWith { a, b -> cmp(a, b) }.chunked(GROUP_SIZE)
    }

    fun dayId(number: Int) = "day" + number.toString().padStart(2, '0')

    /** Starred first, then most recently met, then base rank. */
    fun orderIds(base: List<String>, star: Set<String>, lastMet: (String) -> Long): List<String> =
        base.withIndex()
            .sortedWith(compareBy<IndexedValue<String>>({ if (it.value in star) 0 else 1 }, { -lastMet(it.value) }, { it.index }))
            .map { it.value }

    fun usage(day: StudyDay?, start: Long, scope: Set<String>? = null): Usage {
        if (day == null || day.start != start) return Usage(0, 0)
        return Usage(
            day.words.count { scope == null || it in scope },
            day.directions.count { scope == null || wordId(it) in scope },
        )
    }

    /** Returns the (possibly new) study day. */
    fun record(day: StudyDay?, intro: MutableMap<String, Long>, card: StudyCard, now: Long, start: Long): StudyDay {
        val d = if (day == null || day.start != start) StudyDay(start) else day
        val id = card.wid
        if (id !in intro) {
            intro[id] = now
            d.words.add(id)
        } else if (id !in d.words && card.cid !in d.directions) {
            d.directions.add(card.cid)
        }
        return d
    }

    fun queue(
        cards: List<StudyCard>, srs: Map<String, Card>, intro: Map<String, Long>, usage: Usage,
        newIds: List<String>, cap: Int, buried: Map<String, String>, now: Long, dayEnd: Long,
    ): Queue {
        val learning = ArrayList<StudyCard>(); val review = ArrayList<StudyCard>(); val dirs = ArrayList<StudyCard>()
        val fresh = HashMap<String, StudyCard>()
        val selected = newIds.toSet()
        for (x in cards) {
            val c = srs[x.cid]
            val b = buried[x.wid]
            if (c?.susp == true || (b != null && b != x.cid)) continue
            if (c != null && c.state != "new") {
                if (c.state == "review") { if (c.due <= now) review.add(x) } else learning.add(x)
                continue
            }
            if (srs[x.wid]?.susp == true || srs[x.wid + "~r"]?.susp == true) continue
            if (x.wid in intro) { if (x.wid in selected) dirs.add(x) }
            else if (x.dir == "en") fresh[x.wid] = x
        }
        val due = { cid: String -> srs[cid]!!.due }
        val byDue = Comparator<StudyCard> { a, b -> val c = due(a.cid).compareTo(due(b.cid)); if (c != 0) c else cmp(a.cid, b.cid) }
        learning.sortWith(byDue); review.sortWith(byDue)
        dirs.sortWith { a, b -> val c = intro[a.wid]!!.compareTo(intro[b.wid]!!); if (c != 0) c else cmp(a.cid, b.cid) }
        val seen = HashSet<String>()
        val uniq = dirs.filter { seen.add(it.wid) }
        return Queue(
            learning, review,
            newIds.mapNotNull { fresh[it] }.take(maxOf(0, cap - usage.words)),
            uniq.take(maxOf(0, cap - usage.directions)),
            learning.count { due(it.cid) < dayEnd }, due,
        )
    }

    fun next(q: Queue, now: Long, currentId: String?, ahead: Long = LEARN_AHEAD): StudyCard? {
        q.learning.firstOrNull { q.due(it.cid) <= now }?.let { return it }
        if (q.review.isNotEmpty()) return q.review.firstOrNull { it.cid == currentId } ?: q.review[0]
        val fresh = q.directions + q.fresh
        if (fresh.isNotEmpty()) return fresh.firstOrNull { it.cid == currentId } ?: fresh[0]
        return q.learning.firstOrNull { q.due(it.cid) <= now + ahead }
    }
}

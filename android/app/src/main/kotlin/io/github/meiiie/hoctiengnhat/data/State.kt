package io.github.meiiie.hoctiengnhat.data

import io.github.meiiie.hoctiengnhat.core.Card
import io.github.meiiie.hoctiengnhat.core.StudyDay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

const val SCHEMA = 11

/**
 * Learner progress. The root JSON object is kept as-is (so unknown fields survive and the
 * web-app backup format stays compatible); hot structures are mirrored in typed maps.
 */
class State(val root: JSONObject) {
    val srs = LinkedHashMap<String, Card>()
    val intro = LinkedHashMap<String, Long>()
    var studyDay: StudyDay? = null
    var buryDay = ""
    val bury = LinkedHashMap<String, String>()

    init {
        root.put("v", SCHEMA)
        for (k in listOf("known", "star", "learn", "speak", "pron", "log", "best", "notes", "miss", "ev", "streak", "user", "set", "jaUnlocked"))
            if (root.optJSONObject(k) == null) root.put(k, JSONObject())
        if (root.optJSONArray("revlog") == null) root.put("revlog", JSONArray())
        val st = streak
        if (!st.has("freeze")) st.put("freeze", 0)
        if (st.optJSONArray("frozen") == null) st.put("frozen", JSONArray())
        if (!st.has("earned")) st.put("earned", "")
        val s = set
        fun def(k: String, v: Any) { if (!s.has(k)) s.put(k, v) }
        def("goalAns", 10); def("voice", "ja"); def("furigana", "on"); def("romaji", "off"); def("theme", "system")
        def("autoplay", true); def("haptics", true); def("dir", "en"); def("slow", false); def("algo", "fsrs")
        def("retention", 0.9); def("rev", true)
        if (s.optJSONObject("f") == null) s.put("f", JSONObject().put("cefr", "N5"))
        val un = jaUnlocked; un.put("5", true)

        root.optJSONObject("srs")?.let { o -> for (k in o.keys()) cardOf(o.getJSONObject(k))?.let { srs[k] = it } }
        root.optJSONObject("introductions")?.let { o -> for (k in o.keys()) intro[k] = o.optLong(k) }
        if (intro.isEmpty()) for ((cid, c) in srs) if (c.state != "new") intro.putIfAbsent(cid.removeSuffix("~r"), 0L)
        root.optJSONObject("studyDay")?.let { o ->
            val d = StudyDay(o.optLong("start"))
            o.optJSONArray("words")?.let { a -> for (i in 0 until a.length()) d.words.add(a.getString(i)) }
            o.optJSONArray("directions")?.let { a -> for (i in 0 until a.length()) d.directions.add(a.getString(i)) }
            studyDay = d
        }
        root.optJSONObject("bury")?.let { o ->
            buryDay = o.optString("day")
            o.optJSONObject("w")?.let { w -> for (k in w.keys()) bury[k] = w.getString(k) }
        }
    }

    val known get() = root.getJSONObject("known")
    val star get() = root.getJSONObject("star")
    val learn get() = root.getJSONObject("learn")
    val log get() = root.getJSONObject("log")
    val best get() = root.getJSONObject("best")
    val miss get() = root.getJSONObject("miss")
    val ev get() = root.getJSONObject("ev")
    val streak get() = root.getJSONObject("streak")
    val user get() = root.getJSONObject("user")
    val set get() = root.getJSONObject("set")
    val filter get() = set.getJSONObject("f")
    val jaUnlocked get() = root.getJSONObject("jaUnlocked")
    val revlog get() = root.getJSONArray("revlog")

    fun str(k: String, d: String = "") = set.optString(k, d)
    fun bool(k: String, d: Boolean = true) = set.optBoolean(k, d)
    fun num(k: String, d: Double) = set.optDouble(k, d).let { if (it.isNaN()) d else it }

    fun toJson(): String {
        root.put("v", SCHEMA)
        root.put("saved", System.currentTimeMillis())
        val s = JSONObject()
        for ((k, c) in srs) s.put(k, cardJson(c))
        root.put("srs", s)
        val i = JSONObject(); for ((k, t) in intro) i.put(k, t)
        root.put("introductions", i)
        studyDay?.let { d ->
            root.put("studyDay", JSONObject().put("start", d.start).put("words", JSONArray(d.words)).put("directions", JSONArray(d.directions)))
        }
        root.put("bury", JSONObject().put("day", buryDay).put("w", JSONObject().also { w -> for ((k, v) in bury) w.put(k, v) }))
        return root.toString()
    }

    companion object {
        fun cardOf(o: JSONObject): Card? = try {
            Card(
                state = o.optString("state", "new").ifEmpty { "new" }, step = o.optInt("step"), ef = o.optDouble("ef", 2.5),
                ivl = o.optInt("int"), due = o.optLong("due"), reps = o.optInt("reps"), lapses = o.optInt("lapses"),
                last = o.optLong("last"), s = o.optDouble("s", 0.0), d = o.optDouble("d", 0.0), lapseInt = o.optInt("lapseInt"),
                leech = o.optBoolean("leech"), susp = o.optBoolean("susp"), leechNew = o.optBoolean("leechNew"),
                hasState = o.has("state"), fwd = o.optLong("fwd"),
            )
        } catch (e: Exception) { null }

        fun cardJson(c: Card) = JSONObject().apply {
            put("state", c.state); put("step", c.step); put("ef", c.ef); put("int", c.ivl); put("due", c.due)
            put("reps", c.reps); put("lapses", c.lapses); put("last", c.last)
            if (c.s != 0.0) put("s", c.s); if (c.d != 0.0) put("d", c.d)
            if (c.lapseInt != 0) put("lapseInt", c.lapseInt)
            if (c.leech) put("leech", true); if (c.susp) put("susp", true); if (c.leechNew) put("leechNew", true)
            if (c.fwd != 0L) put("fwd", c.fwd)
        }

        /** Accepts raw progress or the web-app export wrapper {app, schema, data}. Null when unusable or newer. */
        fun parse(text: String): State? = try {
            val j = JSONObject(text)
            val d = if (j.optString("app") == "hoc-tieng-nhat" && j.optJSONObject("data") != null) j.getJSONObject("data") else j
            if (d.optInt("v", 2) > SCHEMA || !(d.has("srs") || d.has("known") || d.has("user"))) null else State(d)
        } catch (e: Exception) { null }
    }
}

/** Atomic file store with one daily backup copy. */
class Store(dir: File) {
    private val file = File(dir, "progress.json")
    private val tmp = File(dir, "progress.json.tmp")
    private val bak = File(dir, "progress.bak")
    private var backedUp = ""

    fun load(): State {
        for (f in listOf(file, bak)) {
            if (!f.exists()) continue
            try { return State(JSONObject(f.readText())) } catch (e: Exception) { f.renameTo(File(f.parentFile, f.name + ".corrupt-" + System.currentTimeMillis())) }
        }
        return State(JSONObject())
    }

    @Synchronized fun save(json: String, day: String) {
        if (backedUp != day && file.exists()) { file.copyTo(bak, overwrite = true); backedUp = day }
        tmp.writeText(json)
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    fun snapshotBeforeImport() { if (file.exists()) file.copyTo(File(file.parentFile, "progress.before-import-" + System.currentTimeMillis()), overwrite = true) }
}

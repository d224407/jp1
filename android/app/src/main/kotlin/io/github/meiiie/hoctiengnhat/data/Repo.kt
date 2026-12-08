package io.github.meiiie.hoctiengnhat.data

import android.content.Context
import io.github.meiiie.hoctiengnhat.core.LearningPlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Read-only content bundled in assets: word levels, kana, kanji. */
class Repo(private val ctx: Context) {
    val levels = listOf(5, 4, 3, 2, 1)
    private val byLevel = HashMap<Int, List<Word>>()
    private val byId = HashMap<String, Word>()
    private val lock = Mutex()
    private var kana: List<KanaChar>? = null
    private var kanji: Map<String, KanjiInfo>? = null

    private fun text(path: String) = ctx.assets.open(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    suspend fun level(n: Int): List<Word> = lock.withLock {
        byLevel[n] ?: withContext(Dispatchers.IO) {
            val a = JSONArray(text("data/n$n.json"))
            List(a.length()) { parseWord(a.getJSONObject(it)) }
        }.also { rows -> byLevel[n] = rows; rows.forEach { byId[it.id] = it } }
    }

    /** Words of the given levels in catalogue order (N5 first). */
    suspend fun words(lv: Collection<Int>): List<Word> = levels.filter { it in lv }.flatMap { level(it) }

    fun word(id: String): Word? = byId[id]

    suspend fun kana(): List<KanaChar> = lock.withLock {
        kana ?: withContext(Dispatchers.IO) {
            val a = JSONArray(text("data/kana.json"))
            List(a.length()) { i ->
                a.getJSONObject(i).let { KanaChar(it.getString("kana"), it.optString("script"), it.optString("group"), it.optString("romaji"), it.optJSONArray("strokes")?.optString(0)) }
            }
        }.also { kana = it }
    }

    suspend fun kanji(): Map<String, KanjiInfo> = lock.withLock {
        kanji ?: withContext(Dispatchers.IO) {
            val o = JSONObject(text("data/kanji.json"))
            val m = LinkedHashMap<String, KanjiInfo>()
            for (k in o.keys()) {
                val e = o.getJSONObject(k)
                fun l(n: String) = e.optJSONArray(n)?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
                m[k] = KanjiInfo(k, l("hv"), l("on"), l("kun"), e.optInt("level"), e.optString("strokes").ifEmpty { null }, e.optInt("strokeCount"))
            }
            m
        }.also { kanji = it }
    }

    fun svg(path: String): String = text(path)

    /** Study days of 25 words, ordered by id like the web app. */
    fun days(ids: List<String>) = LearningPlan.groups(ids)
}

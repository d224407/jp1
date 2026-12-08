package io.github.meiiie.hoctiengnhat.data

import org.json.JSONArray
import org.json.JSONObject

class Ruby(val base: String, val ruby: String?)

class Example(val text: String, val vi: String, val furigana: List<Ruby>)

class Word(
    val id: String, val level: Int, val kanji: String, val kana: String, val romaji: String,
    val pos: String, val vi: String, val en: List<String>, val hv: String, val accent: Int?, val example: Example?,
) {
    val audio: String get() = "audio/n$level/w/$id.mp3"
    val front: String get() = kanji.ifEmpty { kana }
}

class KanaChar(val kana: String, val script: String, val group: String, val romaji: String, val stroke: String?)

class KanjiInfo(val ch: String, val hv: List<String>, val on: List<String>, val kun: List<String>, val level: Int, val stroke: String?, val count: Int)

private fun JSONArray.strings(): List<String> = List(length()) { optString(it) }

fun parseWord(o: JSONObject): Word {
    val ex = o.optJSONObject("example")?.let { e ->
        val fur = e.optJSONArray("furigana")?.let { a ->
            List(a.length()) { i -> a.getJSONObject(i).let { Ruby(it.optString("base"), it.optString("ruby").ifEmpty { null }) } }
        } ?: emptyList()
        Example(e.optString("text"), e.optJSONObject("translation")?.optString("text") ?: "", fur)
    }
    val pitch = o.optJSONArray("pitch")
    return Word(
        o.getString("id"), o.optInt("level"), o.optString("kanji"), o.optString("kana"), o.optString("romaji"),
        o.optString("pos"), o.optString("v"), o.optJSONArray("en")?.strings() ?: emptyList(), o.optString("hv"),
        if (pitch != null && pitch.length() > 0) pitch.optInt(0) else null, ex,
    )
}

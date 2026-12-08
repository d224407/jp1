package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.AppVm
import io.github.meiiie.hoctiengnhat.core.Kana
import io.github.meiiie.hoctiengnhat.data.Study
import io.github.meiiie.hoctiengnhat.data.Word

/** type: choice (pick meaning), choiceJa (pick Japanese), type (type Japanese from meaning), cloze, dict (listen and type). */
class Q(val w: Word, val type: String, val options: List<String> = emptyList(), val answer: String = "", val cloze: String = "")

private fun distractors(s: Study, w: Word, n: Int, f: (Word) -> String): List<String> {
    val ans = f(w)
    val pool = s.words.filter { it.level == w.level && it.id != w.id }.shuffled().map(f).filter { it != ans }.distinct()
    return pool.take(n)
}

fun makeQ(s: Study, w: Word, type: String): Q = when (type) {
    "choice" -> Q(w, type, (distractors(s, w, 3) { it.vi } + w.vi).shuffled(), w.vi)
    "choiceJa" -> Q(w, type, (distractors(s, w, 3) { it.front } + w.front).shuffled(), w.front)
    "cloze" -> {
        val ex = w.example
        val hit = listOf(w.kanji, w.kana).firstOrNull { it.isNotEmpty() && ex != null && ex.text.contains(it) }
        if (ex != null && hit != null) Q(w, type, answer = hit, cloze = ex.text.replaceFirst(hit, "＿＿＿"))
        else Q(w, "type", answer = w.front)
    }
    else -> Q(w, type, answer = w.front)
}

/** One question with feedback. Calls onDone(ok) after the learner taps Continue. */
@Composable
fun Ask(vm: AppVm, q: Q, onDone: (Boolean) -> Unit) {
    val s = vm.study!!
    var input by remember(q) { mutableStateOf("") }
    var picked by remember(q) { mutableStateOf<String?>(null) }
    var result by remember(q) { mutableStateOf<Boolean?>(null) }
    val w = q.w
    LaunchedEffect(q) { if (q.type == "dict") play(vm, w) }

    fun check() {
        if (result != null) return
        result = when (q.type) {
            "choice", "choiceJa" -> picked == q.answer
            else -> Kana.matches(input, w.kanji, w.kana, w.romaji)
        }
        if (result == true && q.type == "dict") play(vm, w)
    }

    Column(Modifier.fillMaxWidth()) {
        when (q.type) {
            "choice" -> { T("Nghĩa của từ này là gì?", 14, 500, pal.text3); T(w.front, 40, 600, modifier = Modifier.padding(vertical = 12.dp)); if (w.kanji.isNotEmpty()) T(w.kana, 18, 400, pal.text2) }
            "choiceJa" -> { T("Chọn từ tiếng Nhật", 14, 500, pal.text3); T(w.vi, 28, 600, modifier = Modifier.padding(vertical = 12.dp)) }
            "type" -> { T("Gõ từ tiếng Nhật (kana, romaji hoặc kanji)", 14, 500, pal.text3); T(w.vi, 28, 600, modifier = Modifier.padding(vertical = 12.dp)) }
            "cloze" -> { T("Điền vào chỗ trống", 14, 500, pal.text3); T(q.cloze, 24, 500, modifier = Modifier.padding(vertical = 12.dp)); w.example?.vi?.let { T(it, 14, 400, pal.text2) } }
            "dict" -> {
                T("Nghe và gõ lại", 14, 500, pal.text3)
                Row(Modifier.padding(vertical = 8.dp)) { IconBtn("volume-2", "Nghe") { play(vm, w) }; IconBtn("turtle", "Nghe chậm") { play(vm, w, true) } }
            }
        }
        Spacer(Modifier.height(12.dp))
        if (q.type == "choice" || q.type == "choiceJa") {
            for (o in q.options) {
                val state = result
                val bg = when {
                    state == null -> "sec"
                    o == q.answer -> "soft"
                    o == picked -> "sec"
                    else -> "sec"
                }
                Btn(o, Modifier.fillMaxWidth().padding(bottom = 8.dp), kind = bg, icon = when { state != null && o == q.answer -> "circle-check"; state != null && o == picked -> "circle-x"; else -> null }) {
                    if (result == null) { picked = o; check() }
                }
            }
        } else {
            Field(input, { if (result == null) input = it }, "Câu trả lời", ime = ImeAction.Done, onDone = { check() },
                border = when (result) { true -> pal.success; false -> pal.danger; null -> pal.border })
            Spacer(Modifier.height(12.dp))
            if (result == null) Btn("Kiểm tra", Modifier.fillMaxWidth(), enabled = input.isNotBlank()) { check() }
        }
        result?.let { ok ->
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (ok) "circle-check" else "circle-x", 22.dp, if (ok) pal.success else pal.danger)
                Spacer(Modifier.width(8.dp))
                T(if (ok) "Chính xác!" else "Đáp án: ${if (q.type == "choice") w.vi else w.front}", 16, 700, if (ok) pal.success else pal.danger)
            }
            if (!ok || q.type == "dict") T("${w.kana} · ${w.vi}", 14, 400, pal.text2, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(12.dp))
            Btn("Tiếp tục", Modifier.fillMaxWidth()) { onDone(ok) }
        }
    }
}

package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.AppVm
import io.github.meiiie.hoctiengnhat.data.Word
import kotlinx.coroutines.delay

@Composable
private fun Finish(vm: AppVm, mood: String, text: String, sub: String = "", again: (() -> Unit)? = null) {
    MascotCentered(mood, text)
    if (sub.isNotEmpty()) T(sub, 14, 400, pal.text3, TextAlign.Center, Modifier.fillMaxWidth())
    Spacer(Modifier.height(16.dp))
    if (again != null) { Btn("Làm lại", Modifier.fillMaxWidth(), "sec", onClick = again); Spacer(Modifier.height(8.dp)) }
    Btn("Trang chủ", Modifier.fillMaxWidth()) { vm.home() }
}

// ---------- Flashcards (free browsing, never changes the schedule) ----------
@Composable
fun CardsScreen(vm: AppVm) {
    val s = vm.study ?: return
    vm.rev
    var seed by remember { mutableIntStateOf(0) }
    val queue = remember(seed) { s.deck().shuffled() }
    var i by remember(seed) { mutableIntStateOf(0) }
    var flipped by remember(seed) { mutableStateOf(false) }
    var know by remember(seed) { mutableIntStateOf(0) }
    var learn by remember(seed) { mutableIntStateOf(0) }
    val dir = s.st.str("dir", "en")
    Screen("Thẻ ghi nhớ", { vm.back() }, trailing = {
        IconBtn("repeat", "Đổi chiều thẻ") { s.st.set.put("dir", if (dir == "en") "vi" else "en"); vm.touch() }
    }) {
        if (i >= queue.size) { Finish(vm, "celebrate", "Bạn đã đi hết bộ thẻ!", "$know lần “đã biết” · $learn lần “đang học”") { seed++ }; return@Screen }
        val w = queue[i]
        Bar(i.toFloat() / queue.size); T("${i + 1}/${queue.size}", 13, 400, pal.text3, modifier = Modifier.padding(vertical = 6.dp))
        WordCard(vm, w, dir, flipped) { flipped = !flipped }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Đang học", Modifier.weight(1f), "sec", "x") { s.practice(w, false, "cards"); learn++; i++; flipped = false }
            Btn("Đã biết", Modifier.weight(1f), "main", "check") { s.practice(w, true, "cards"); know++; i++; flipped = false }
        }
    }
}

// ---------- Learn (4 steps: choice, typed recall, cloze, dictation) ----------
private val STEPS = listOf("choice", "type", "cloze", "dict")

@Composable
fun LearnScreen(vm: AppVm, hard: Boolean) {
    val s = vm.study ?: return
    vm.rev
    val title = if (hard) "Từ khó" else "Học"
    val round = if (hard) 12 else 7
    var seed by remember { mutableIntStateOf(0) }
    val ws = remember(seed) { (if (hard) s.hardWords() else s.orderedDeck().filter { (s.st.learn.optInt(it.id)) < 4 }).take(round) }
    var q by remember(seed) { mutableStateOf<Q?>(null) }
    var answered by remember(seed) { mutableIntStateOf(0) }
    var guard by remember(seed) { mutableIntStateOf(0) }
    fun lvl(w: Word) = s.st.learn.optInt(w.id).coerceIn(0, 4)
    fun nextQ() {
        val open = ws.filter { lvl(it) < 4 }
        if (open.isEmpty() || guard > ws.size * 14) { q = null; return }
        val w = open.filter { it.id != q?.w?.id }.ifEmpty { open }.random()
        q = makeQ(s, w, STEPS[lvl(w)])
    }
    LaunchedEffect(seed) { nextQ() }
    Screen(title, { vm.back() }) {
        if (ws.isEmpty()) { Finish(vm, "meditate", if (hard) "Chưa có từ khó nào." else "Bạn đã học xong bộ từ này!"); return@Screen }
        val cur = q
        if (cur == null) {
            Finish(vm, "celebrate", "Xong vòng học!", "${ws.size} từ · $answered câu trả lời") { seed++ }
            return@Screen
        }
        val total = ws.size * 4
        Bar(ws.sumOf { lvl(it) }.toFloat() / total)
        Spacer(Modifier.height(12.dp))
        Ask(vm, cur) { ok ->
            val w = cur.w
            val l = lvl(w)
            s.st.learn.put(w.id, if (ok) l + 1 else maxOf(0, l - 1))
            if (!ok) s.miss(w.id)
            s.practice(w, ok, if (hard) "hard" else "learn")
            answered++; guard++
            nextQ()
        }
    }
}

// ---------- Dictation ----------
@Composable
fun ListenScreen(vm: AppVm) {
    val s = vm.study ?: return
    var seed by remember { mutableIntStateOf(0) }
    val ws = remember(seed) { s.deck().shuffled().take(10) }
    var i by remember(seed) { mutableIntStateOf(0) }
    var ok by remember(seed) { mutableIntStateOf(0) }
    Screen("Nghe – chép", { vm.back() }) {
        if (i >= ws.size) { Finish(vm, "celebrate", "Xong!", "$ok/${ws.size} câu đúng") { seed++ }; return@Screen }
        Bar(i.toFloat() / ws.size); Spacer(Modifier.height(12.dp))
        val q = remember(i, seed) { Q(ws[i], "dict", answer = ws[i].front) }
        Ask(vm, q) { r -> if (r) ok++ else s.miss(ws[i].id); s.practice(ws[i], r, "listen"); i++ }
    }
}

// ---------- Mixed test ----------
@Composable
fun TestScreen(vm: AppVm) {
    val s = vm.study ?: return
    var seed by remember { mutableIntStateOf(0) }
    val qs = remember(seed) { s.deck().shuffled().take(20).mapIndexed { n, w -> makeQ(s, w, listOf("choice", "choiceJa", "type", "dict")[n % 4]) } }
    var i by remember(seed) { mutableIntStateOf(0) }
    var score by remember(seed) { mutableIntStateOf(0) }
    Screen("Kiểm tra", { vm.back() }) {
        if (i >= qs.size) {
            val pct = if (qs.isEmpty()) 0 else score * 100 / qs.size
            Finish(vm, if (pct >= 70) "celebrate" else "encouraging", "Điểm: $pct%", "$score/${qs.size} câu đúng") { seed++ }
            return@Screen
        }
        Bar(i.toFloat() / qs.size); T("${i + 1}/${qs.size}", 13, 400, pal.text3, modifier = Modifier.padding(vertical = 6.dp))
        Ask(vm, qs[i]) { r -> if (r) score++ else s.miss(qs[i].w.id); s.practice(qs[i].w, r, "test"); i++ }
    }
}

// ---------- Match ----------
@Composable
fun MatchScreen(vm: AppVm) {
    val s = vm.study ?: return
    var seed by remember { mutableIntStateOf(0) }
    val pairs = remember(seed) { s.deck().shuffled().take(6) }
    val right = remember(seed) { pairs.shuffled() }
    var left by remember(seed) { mutableStateOf<Word?>(null) }
    val matched = remember(seed) { mutableStateListOf<String>() }
    var wrong by remember(seed) { mutableStateOf<String?>(null) }
    val t0 = remember(seed) { System.currentTimeMillis() }
    var elapsed by remember(seed) { mutableLongStateOf(0L) }
    var misses by remember(seed) { mutableIntStateOf(0) }
    val finished = matched.size == pairs.size && pairs.isNotEmpty()
    LaunchedEffect(seed, finished) { while (!finished) { elapsed = System.currentTimeMillis() - t0; delay(100) } }
    var isRecord by remember(seed) { mutableStateOf(false) }
    LaunchedEffect(finished) {
        if (finished) {
            val best = s.st.best.optLong("match")
            isRecord = best == 0L || elapsed < best
            if (isRecord) { s.st.best.put("match", elapsed); vm.touch() }
        }
    }
    LaunchedEffect(wrong) { if (wrong != null) { delay(450); wrong = null } }
    Screen("Ghép thẻ", { vm.back() }, trailing = { T("%.1fs".format(elapsed / 1000.0), 16, 700, pal.text2, modifier = Modifier.padding(end = 12.dp)) }) {
        if (finished) {
            Finish(vm, "celebrate", if (isRecord) "Kỷ lục mới!" else "Xong!", "%.1f giây · $misses lần nhầm".format(elapsed / 1000.0)) { seed++ }
            return@Screen
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (w in pairs) {
                    val done = w.id in matched
                    Btn(w.front, Modifier.fillMaxWidth(), if (done) "soft" else if (left?.id == w.id) "main" else "sec", enabled = !done) { left = w; play(vm, w) }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (w in right) {
                    val done = w.id in matched
                    Btn(w.vi, Modifier.fillMaxWidth(), if (done) "soft" else if (wrong == w.id) "main" else "sec", enabled = !done) {
                        val l = left ?: return@Btn
                        if (l.id == w.id) { matched.add(w.id); s.practice(w, true, "match"); left = null }
                        else { wrong = w.id; misses++; s.miss(l.id); s.practice(l, false, "match"); left = null }
                    }
                }
            }
        }
    }
}

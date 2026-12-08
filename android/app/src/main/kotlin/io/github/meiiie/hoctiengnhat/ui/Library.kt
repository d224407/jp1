package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.AppVm
import io.github.meiiie.hoctiengnhat.core.Kana
import io.github.meiiie.hoctiengnhat.core.Srs
import io.github.meiiie.hoctiengnhat.data.KanaChar
import io.github.meiiie.hoctiengnhat.data.Word
import kotlinx.coroutines.launch

// ---------- Word list ----------
private val LIFE = mapOf(
    "new" to "Mới", "learn" to "Đang học", "relearn" to "Học lại", "review" to "Đang ôn", "mastered" to "Ôn ổn định",
    "leech" to "Hay quên", "buried" to "Tạm ẩn hôm nay", "susp" to "Tạm ngưng",
)

@Composable
fun ListScreen(vm: AppVm) {
    val s = vm.study ?: return
    vm.rev
    var q by remember { mutableStateOf("") }
    var open by remember { mutableStateOf<String?>(null) }
    val deck = s.deck()
    val shown = remember(q, deck.size, vm.rev) {
        val t = q.trim().lowercase()
        if (t.isEmpty()) deck else deck.filter { w ->
            listOf(w.kanji, w.kana, w.romaji, w.hv, w.vi).any { it.lowercase().contains(t) } || w.kana.contains(Kana.toKana(t))
        }
    }
    Screen("Danh sách từ", { vm.back() }, scroll = false) {
        Field(q, { q = it }, "Tìm từ, nghĩa, romaji", ime = ImeAction.Search)
        Spacer(Modifier.height(8.dp))
        T("${shown.size} từ · ${s.deckName()}", 13, 400, pal.text3)
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(shown, key = { it.id }) { w ->
                Column(Modifier.fillMaxWidth().clickable { open = if (open == w.id) null else w.id }.padding(vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            T(w.front, 20, 600)
                            T(if (w.kanji.isNotEmpty()) "${w.kana} · ${w.vi}" else w.vi, 14, 400, pal.text2)
                        }
                        T(LIFE[s.life(w)] ?: "", 12, 600, pal.text3)
                        IconBtn("star", "Gắn sao", tint = if (s.st.star.optBoolean(w.id)) pal.star else pal.text3) { s.toggleStar(w) }
                        IconBtn("volume-2", "Nghe") { play(vm, w) }
                    }
                    if (open == w.id) {
                        Spacer(Modifier.height(8.dp))
                        PitchLine(w.kana, w.accent)
                        if (w.hv.isNotEmpty()) T("Hán Việt: ${w.hv}", 14, 400, pal.text2, modifier = Modifier.padding(top = 4.dp))
                        w.example?.let { Spacer(Modifier.height(8.dp)); ExampleView(it, s.st.str("furigana", "on") != "off") }
                        val c = s.st.srs[w.id]
                        if (c != null && c.state != "new") {
                            val r = Srs.retrievability(Srs.migrate(c), System.currentTimeMillis())
                            T("Lần ôn: ${c.reps} · Quên: ${c.lapses}" + (r?.let { " · Nhớ ${Math.round(it * 100)}%" } ?: ""), 13, 400, pal.text3, modifier = Modifier.padding(top = 6.dp))
                        }
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val susp = s.suspended(w)
                            Chip(if (susp) "Bỏ tạm ngưng" else "Tạm ngưng", icon = "pause") { s.setSuspended(w, !susp) }
                            Chip("Luyện nói", icon = "mic") { vm.go("speak/${w.id}") }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(pal.border))
            }
        }
    }
}

// ---------- Stats ----------
@Composable
fun StatsScreen(vm: AppVm) {
    val s = vm.study ?: return
    vm.rev
    val now = System.currentTimeMillis()
    val pc = pal.primary
    Screen("Thống kê", { vm.back() }) {
        val deck = s.deck()
        val cnt = LinkedHashMap<String, Int>()
        for (w in deck) cnt.merge(s.life(w), 1, Int::plus)
        Eyebrow("Trạng thái từ (${deck.size} từ, ${s.deckName()})")
        Card(Modifier.fillMaxWidth()) {
            val cols = mapOf("new" to pal.text3, "learn" to pal.warn, "relearn" to pal.danger, "review" to pal.primary, "mastered" to pal.success, "leech" to pal.danger, "buried" to pal.text3, "susp" to pal.text3)
            Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(50))) {
                for ((k, v) in cnt) Box(Modifier.weight(v.toFloat()).fillMaxHeight().background(cols[k] ?: pal.text3))
            }
            Spacer(Modifier.height(10.dp))
            for (k in LIFE.keys) { val v = cnt[k] ?: 0; if (v > 0) Row { Box(Modifier.padding(top = 6.dp).size(10.dp).clip(RoundedCornerShape(3.dp)).background(cols[k] ?: pal.text3)); Spacer(Modifier.width(8.dp)); T("${LIFE[k]}: $v", 14) } }
        }
        Eyebrow("Dự báo 30 ngày tới")
        val fc = IntArray(30)
        for ((_, c) in s.st.srs) if (c.state == "review" && !c.susp) { val t = maxOf(0, Srs.dayIndex(c.due, now)); if (t < 30) fc[t]++ }
        val fm = maxOf(1, fc.max())
        Card(Modifier.fillMaxWidth()) {
            Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                val bw = size.width / 30f
                for (i in 0 until 30) { val h = maxOf(2f, fc[i].toFloat() / fm * size.height); drawRect(pc, Offset(i * bw + 1f, size.height - h), Size(bw - 2f, h)) }
            }
            Row(Modifier.fillMaxWidth()) { T("Hôm nay", 12, 400, pal.text3, modifier = Modifier.weight(1f)); T("+15", 12, 400, pal.text3, modifier = Modifier.weight(1f), align = TextAlign.Center); T("+29", 12, 400, pal.text3, align = TextAlign.End, modifier = Modifier.weight(1f)) }
        }
        Eyebrow("Lượt ôn 12 tuần qua")
        Card(Modifier.fillMaxWidth()) {
            val today = java.time.LocalDate.now()
            val days = (0 until 84).map { today.minusDays((83 - it).toLong()).toString() }
            val vals = days.map { s.st.log.optJSONObject(it)?.optInt("rev") ?: 0 }
            val mx = maxOf(1, vals.max())
            Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                val cw = size.width / 12f; val ch = size.height / 7f
                for (i in 0 until 84) {
                    val v = vals[i]; val a = if (v == 0) 0.08f else 0.25f + 0.75f * v / mx
                    drawRect(pc.copy(alpha = a), Offset((i / 7) * cw + 1.5f, (i % 7) * ch + 1.5f), Size(cw - 3f, ch - 3f))
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}


// ---------- Kana ----------
@Composable
fun KanaScreen(vm: AppVm) {
    var list by remember { mutableStateOf<List<KanaChar>>(emptyList()) }
    var script by remember { mutableStateOf("hiragana") }
    LaunchedEffect(Unit) { list = vm.repo.kana() }
    Screen("Bảng kana", { vm.back() }) {
        Seg(listOf("hiragana" to "Hiragana", "katakana" to "Katakana"), script) { script = it }
        Spacer(Modifier.height(12.dp))
        val chars = list.filter { it.script == script }
        val rows = chars.chunked(5)
        for (r in rows) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (c in r) {
                    Card(Modifier.weight(1f), onClick = { vm.player.speak(c.kana); vm.go("write/${c.kana}") }, pad = 8.dp) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { T(c.kana, 26, 500); T(c.romaji, 12, 400, pal.text3) }
                    }
                }
                repeat(5 - r.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ---------- Stroke order + finger writing ----------
private fun strokePaths(svg: String): List<Path> =
    Regex("<path[^>]* d=\"([^\"]+)\"").findAll(svg).map { PathParser().parsePathString(it.groupValues[1]).toPath() }.toList()

@Composable
fun WriteScreen(vm: AppVm, initial: String?) {
    var text by remember { mutableStateOf(initial ?: "あ") }
    var kana by remember { mutableStateOf<List<KanaChar>>(emptyList()) }
    var kanji by remember { mutableStateOf<Map<String, io.github.meiiie.hoctiengnhat.data.KanjiInfo>>(emptyMap()) }
    LaunchedEffect(Unit) { kana = vm.repo.kana(); kanji = vm.repo.kanji() }
    val ch = text.trim().take(1)
    val file = kana.firstOrNull { it.kana == ch }?.stroke ?: kanji[ch]?.stroke
    val paths = remember(file) { file?.let { f -> try { strokePaths(vm.repo.svg(f)) } catch (e: Exception) { emptyList() } } ?: emptyList() }
    val prog = remember(file) { androidx.compose.animation.core.Animatable(paths.size.toFloat()) }
    val scope = rememberCoroutineScope()
    val lines = remember(file) { mutableStateListOf<List<Offset>>() }
    var cur by remember(file) { mutableStateOf<List<Offset>>(emptyList()) }
    val ink = pal.text; val guide = pal.border; val acc = pal.primary
    Screen("Viết chữ", { vm.back() }) {
        Field(text, { text = it.takeLast(1) }, "Nhập một chữ kana hoặc kanji")
        kanji[ch]?.let { k ->
            T(listOf(k.hv.joinToString(", "), "On: " + k.on.joinToString(" "), "Kun: " + k.kun.joinToString(" ")).joinToString("\n"), 14, 400, pal.text2, modifier = Modifier.padding(top = 8.dp))
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(pal.surface2).border(1.dp, pal.border, RoundedCornerShape(18.dp))) {
            Canvas(
                Modifier.fillMaxSize().pointerInput(file) {
                    detectDragGestures(
                        onDragStart = { cur = listOf(it) },
                        onDrag = { c, _ -> cur = cur + c.position },
                        onDragEnd = { if (cur.size > 1) lines.add(cur); cur = emptyList() },
                    )
                },
            ) {
                val k = size.width / 109f
                withTransform({ scale(k, k, Offset.Zero) }) {
                    val pm = PathMeasure()
                    paths.forEachIndexed { i, p ->
                        val f = (prog.value - i).coerceIn(0f, 1f)
                        if (f <= 0f) return@forEachIndexed
                        val dst = Path()
                        pm.setPath(p, false)
                        pm.getSegment(0f, pm.length * f, dst, true)
                        drawPath(dst, if (prog.value >= paths.size) guide else acc, style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                for (l in lines + listOf(cur)) {
                    if (l.size < 2) continue
                    val p = Path().apply { moveTo(l[0].x, l[0].y); for (o in l.drop(1)) lineTo(o.x, o.y) }
                    drawPath(p, ink, style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Xem nét", Modifier.weight(1f), "soft", "play", enabled = paths.isNotEmpty()) {
                scope.launch { prog.snapTo(0f); prog.animateTo(paths.size.toFloat(), androidx.compose.animation.core.tween(paths.size * 700, easing = androidx.compose.animation.core.LinearEasing)) }
            }
            Btn("Xoá nét vẽ", Modifier.weight(1f), "sec", "rotate-ccw") { lines.clear(); cur = emptyList() }
        }
        if (file == null) T("Chưa có dữ liệu nét cho chữ này.", 14, 400, pal.text3, modifier = Modifier.padding(top = 8.dp))
        T("Nét chữ: KanjiVG (CC BY-SA 3.0).", 12, 400, pal.text3, modifier = Modifier.padding(top = 16.dp))
        Spacer(Modifier.height(24.dp))
    }
}

// ---------- Unlock a level early ----------
@Composable
fun UnlockScreen(vm: AppVm, n: Int) {
    val s = vm.study ?: return
    Screen("Mở N$n", { vm.back() }) {
        val prev = n + 1
        val xs = s.levelWords(prev)
        val pct = if (xs.isEmpty()) 0 else xs.count { s.st.srs[it.id]?.state == "review" } * 100 / xs.size
        MascotCentered("encouraging", "N$n mở khi 80% từ N$prev đã qua bước học ban đầu.")
        T("Tiến độ N$prev: $pct%", 16, 600, align = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp)); Bar(pct / 100f); Spacer(Modifier.height(16.dp))
        Btn("Mở sớm", Modifier.fillMaxWidth()) { s.st.jaUnlocked.put(n.toString(), true); s.st.filter.put("cefr", "N$n"); vm.touch(); vm.back() }
    }
}

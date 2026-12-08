package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.AppVm
import io.github.meiiie.hoctiengnhat.core.*
import io.github.meiiie.hoctiengnhat.data.Study
import io.github.meiiie.hoctiengnhat.data.Word

fun play(vm: AppVm, w: Word, slow: Boolean = false) {
    val s = vm.study ?: return
    vm.player.play(w.audio, w.kana, slow || s.st.bool("slow", false))
}

/** Flash card: tap to flip. dir "en" shows Japanese first, "vi" shows Vietnamese first. */
@Composable
fun WordCard(vm: AppVm, w: Word, dir: String, flipped: Boolean, onFlip: () -> Unit) {
    val s = vm.study!!
    val furi = s.st.str("furigana", "on") != "off"
    val romaji = s.st.str("romaji", "off") == "on"
    Card(Modifier.fillMaxWidth().heightIn(min = 280.dp), onClick = onFlip, pad = 20.dp) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!flipped) {
                Spacer(Modifier.height(24.dp))
                if (dir == "en") {
                    T(w.front, 44, 600, align = TextAlign.Center)
                    if (w.kanji.isNotEmpty() && furi) T(w.kana, 18, 400, pal.text2, TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    IconBtn("volume-2", "Nghe") { play(vm, w) }
                } else {
                    T(w.vi, 30, 600, align = TextAlign.Center)
                    if (w.pos.isNotEmpty()) T(w.pos, 14, 400, pal.text3, TextAlign.Center, Modifier.padding(top = 8.dp))
                }
                Spacer(Modifier.height(20.dp))
                T("Chạm để lật", 13, 400, pal.text3)
            } else {
                T(w.front, 34, 600, align = TextAlign.Center)
                T(if (romaji) "${w.kana} · ${w.romaji}" else w.kana, 20, 400, pal.text2, TextAlign.Center)
                PitchLine(w.kana, w.accent)
                if (w.accent != null) T(accentLabel(w.accent), 12, 400, pal.text3, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                T(w.vi, 24, 700, pal.primary, TextAlign.Center)
                if (w.hv.isNotEmpty()) T("Hán Việt: ${w.hv}", 14, 400, pal.text2, TextAlign.Center)
                if (w.pos.isNotEmpty()) T(w.pos, 13, 400, pal.text3, TextAlign.Center)
                w.example?.let { Spacer(Modifier.height(12.dp)); ExampleView(it, furi) }
                Spacer(Modifier.height(8.dp))
                Row { IconBtn("volume-2", "Nghe") { play(vm, w) }; IconBtn("turtle", "Nghe chậm") { play(vm, w, true) } }
            }
        }
    }
}

@Composable
fun ReviewScreen(vm: AppVm) {
    val s = vm.study ?: return
    vm.rev
    val cards = remember(s.st.filter.optString("cefr"), s.rev()) { s.allCards(s.deck()) }
    var step by remember { mutableIntStateOf(0) }
    var curCid by remember { mutableStateOf<String?>(null) }
    var flipped by remember { mutableStateOf(false) }
    var done by remember { mutableIntStateOf(0) }
    val undo = remember { mutableStateListOf<Study.Undo>() }
    val now = System.currentTimeMillis()
    val x = remember(step) { s.nextCard(cards, System.currentTimeMillis(), curCid) }
    val w = x?.let { s.words.firstOrNull { w -> w.id == it.wid } }
    LaunchedEffect(x?.cid) {
        if (x != null) {
            curCid = x.cid
            if (x.dir == "en" && s.st.bool("autoplay", true) && w != null) play(vm, w)
        }
    }
    Screen("Ôn theo lịch", { vm.back() }, scroll = true, trailing = {
        IconBtn("undo-2", "Hoàn tác", enabled = undo.isNotEmpty()) {
            val u = undo.removeAt(undo.size - 1)
            s.undo(u); done = u.done; curCid = u.cid; flipped = true; step++
        }
    }) {
        if (x == null || w == null) {
            val later = s.queue(cards, now).learning.size
            MascotCentered(if (done > 0) "celebrate" else "meditate", if (done > 0) "Xong lượt ôn này!" else "Chưa có thẻ nào cần ôn lúc này.")
            if (later > 0) T("Còn $later thẻ đang học sẽ xuất hiện vào lịch tiếp theo.", 14, 400, pal.text3, TextAlign.Center, Modifier.fillMaxWidth())
            T("${s.deckName()} · ${s.usage(now).words} từ mới đã học hôm nay.", 14, 400, pal.text3, TextAlign.Center, Modifier.fillMaxWidth().padding(top = 8.dp))
            Spacer(Modifier.height(16.dp))
            Btn("Trang chủ", Modifier.fillMaxWidth()) { vm.home() }
            return@Screen
        }
        val q = s.counts(cards, now)
        val c = s.st.srs[x.cid]?.let { Srs.migrate(it) }
        val kind = Srs.kind(c)
        val r = Srs.retrievability(c, now)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Count(q.n, "Từ mới", kind == "new" && !s.introduced(w.id), pal.primary)
            if (q.b > 0) Count(q.b, "Chiều mới", kind == "new" && s.introduced(w.id), pal.primary)
            Count(q.l, "Học", kind == "learn", pal.danger)
            Count(q.r, "Ôn", kind == "review", pal.success)
            Spacer(Modifier.weight(1f))
            T(if (r == null) "Thẻ mới" else "Nhớ ${Math.round(r * 100)}%" + if (x.dir == "vi") " · Việt → Nhật" else "", 12, 500, pal.text3)
        }
        WordCard(vm, w, x.dir, flipped) { flipped = !flipped }
        Spacer(Modifier.height(16.dp))
        if (!flipped) {
            Btn("Hiện đáp án", Modifier.fillMaxWidth()) { flipped = true }
        } else {
            val labs = Srs.preview(c, now, s.opt()).map { Srs.label(it) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val names = listOf("Lại", "Khó", "Được", "Dễ")
                val cols = listOf(pal.danger, pal.warn, pal.success, pal.primary)
                for (i in 0 until 4) {
                    Card(Modifier.weight(1f), onClick = {
                        undo.add(s.snapshot(x, done))
                        if (undo.size > 30) undo.removeAt(0)
                        s.grade(x, i + 1)
                        done++; flipped = false; curCid = null; step++
                    }, pad = 10.dp) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            T(labs.getOrElse(i) { "" }, 11, 400, pal.text3); T(names[i], 16, 700, cols[i])
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun RowScope.Count(n: Int, label: String, cur: Boolean, color: androidx.compose.ui.graphics.Color) {
    Column(Modifier.padding(end = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        T("$n", 18, 700, color)
        T(label, 11, if (cur) 700 else 400, if (cur) pal.text else pal.text3)
    }
}

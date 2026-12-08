package io.github.meiiie.hoctiengnhat.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.meiiie.hoctiengnhat.AppVm
import io.github.meiiie.hoctiengnhat.audio.Engine
import io.github.meiiie.hoctiengnhat.core.Kana
import io.github.meiiie.hoctiengnhat.core.Phone
import io.github.meiiie.hoctiengnhat.core.Pitch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed class SpeakResult {
    class Model(val out: Engine.Output) : SpeakResult()
    class PitchOnly(val a: Pitch.Analysis) : SpeakResult()
    class Err(val msg: String) : SpeakResult()
}

@Composable
fun SpeakScreen(vm: AppVm, wid: String?) {
    val s = vm.study ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val pool = remember {
        val d = s.deck().filter { Kana.morae(it.kana).size <= 8 }
        val first = wid?.let { id -> s.words.firstOrNull { it.id == id } }
        (listOfNotNull(first) + (d.filter { it.accent != null }.shuffled() + d.filter { it.accent == null }.shuffled()).filter { it.id != first?.id })
    }
    var i by remember { mutableIntStateOf(0) }
    var modelReady by remember { mutableStateOf(vm.engine.downloaded) }
    var pitchOnly by remember { mutableStateOf(false) }
    var dl by remember { mutableStateOf<Float?>(null) }
    var recording by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SpeakResult?>(null) }
    var pcm by remember { mutableStateOf<FloatArray?>(null) }
    var level by remember { mutableFloatStateOf(0f) }

    fun finish(w: io.github.meiiie.hoctiengnhat.data.Word) {
        val data = vm.recorder.stop()
        recording = false
        if (data.size < 4000) { result = SpeakResult.Err("Bản ghi quá ngắn. Hãy thử lại."); return }
        pcm = data
        busy = true
        scope.launch {
            result = try {
                if (modelReady && !pitchOnly) {
                    val out = vm.engine.run(data, w.kana, w.accent)
                    if (out == null) SpeakResult.Err("Không nhận được âm thanh rõ.") else SpeakResult.Model(out)
                } else SpeakResult.PitchOnly(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Pitch.analyse(data, 16000, w.kana, w.accent) })
            } catch (e: Throwable) { SpeakResult.Err("Không phân tích được bản ghi.") }
            busy = false
            val w2 = w
            val ok = (result as? SpeakResult.Model)?.out?.result?.score?.let { it >= 70 }
            if (ok != null) { s.practice(w2, ok, "speak") }
        }
    }

    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && vm.recorder.start()) { recording = true; result = null }
    }

    if (pool.isEmpty()) { Screen("Luyện nói", { vm.back() }) { T("Bộ từ đang trống.", 16) }; return }
    val w = pool[i % pool.size]

    LaunchedEffect(recording) {
        while (recording) { level = vm.recorder.level; if (!vm.recorder.active) { finish(w); break }; delay(80) }
    }
    DisposableEffect(Unit) { onDispose { if (vm.recorder.active) vm.recorder.stop() } }

    Screen("Luyện nói", { vm.back() }) {
        Mascot("wave", "Nghe mẫu, rồi thử đọc theo nhịp của bạn.")
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                T(w.front, 38, 600); if (w.kanji.isNotEmpty()) T(w.kana, 18, 400, pal.text2)
                T(w.vi, 18, 500, pal.primary, TextAlign.Center, Modifier.padding(top = 4.dp))
                Row { IconBtn("volume-2", "Nghe") { play(vm, w) }; IconBtn("turtle", "Nghe chậm") { play(vm, w, true) } }
                PitchLine(w.kana, w.accent)
                if (w.accent != null) T(accentLabel(w.accent), 12, 400, pal.text3, modifier = Modifier.padding(top = 4.dp))
                val ms = Kana.morae(w.kana)
                T("${ms.size} mora · mỗi ô là một nhịp", 13, 400, pal.text3, modifier = Modifier.padding(top = 8.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (!modelReady && !pitchOnly) {
            Card(Modifier.fillMaxWidth()) {
                T("Chấm phát âm từng mora ngay trên máy", 16, 700)
                T("Tải mô hình nhận dạng âm tiếng Nhật (63 MB, một lần, nên dùng Wi‑Fi). Giọng của bạn không gửi đi đâu.", 14, 400, pal.text2, modifier = Modifier.padding(vertical = 6.dp))
                val p = dl
                if (p != null) { Bar(p); T("Đang tải ${(p * 100).toInt()}%", 13, 400, pal.text3, modifier = Modifier.padding(top = 6.dp)) }
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Btn("Tải mô hình", Modifier.weight(1f), icon = "download") {
                        dl = 0f
                        scope.launch {
                            try { vm.engine.download { dl = it }; modelReady = true } catch (e: Exception) { }
                            dl = null
                        }
                    }
                    Btn("Chỉ đo cao độ", Modifier.weight(1f), "sec") { pitchOnly = true }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(84.dp).clip(RoundedCornerShape(50)).background(if (recording) pal.danger else pal.primary)
                        .clickable {
                            if (busy) return@clickable
                            if (recording) finish(w)
                            else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                if (vm.recorder.start()) { recording = true; result = null }
                            } else perm.launch(Manifest.permission.RECORD_AUDIO)
                        },
                    contentAlignment = Alignment.Center,
                ) { Icon(if (recording) "square" else "mic", 34.dp, pal.onPrimary, if (recording) "Dừng ghi âm" else "Ghi âm") }
                if (recording) { Spacer(Modifier.height(8.dp)); Bar(level * 8f, Modifier.width(160.dp)); T("Đang ghi âm…", 13, 400, pal.text3, modifier = Modifier.padding(top = 4.dp)) }
                if (busy) T("Đang phân tích…", 14, 400, pal.text3, modifier = Modifier.padding(top = 8.dp))
            }
        }
        when (val r = result) {
            is SpeakResult.Err -> T(r.msg, 14, 500, pal.danger, TextAlign.Center, Modifier.fillMaxWidth().padding(top = 12.dp))
            is SpeakResult.Model -> ModelResult(vm, r.out, pcm)
            is SpeakResult.PitchOnly -> PitchResultView(r.a, pcm, vm)
            null -> {}
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Từ trước", Modifier.weight(1f), "sec") { i = (i + pool.size - 1) % pool.size; result = null }
            Btn("Từ tiếp theo", Modifier.weight(1f)) { i++; result = null }
        }
        if (modelReady) { Spacer(Modifier.height(8.dp)); Btn("Xoá mô hình đã tải", Modifier.fillMaxWidth(), "sec", "trash-2") { vm.engine.forget(); modelReady = false; pitchOnly = false } }
        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelResult(vm: AppVm, out: Engine.Output, pcm: FloatArray?) {
    val r = out.result
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            T("${r.score}", 48, 800, if (r.score >= 70) pal.success else if (r.score >= 40) pal.warn else pal.danger)
            T("điểm ước lượng", 12, 400, pal.text3)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (m in r.morae) {
                    val (bg, fg) = when (m.st) { "ok" -> pal.successSoft to pal.success; "close" -> pal.warnSoft to pal.warn; else -> pal.dangerSoft to pal.danger }
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 10.dp, vertical = 6.dp)) { T(m.kana, 22, 500, fg) }
                }
            }
            r.morae.firstOrNull { it.hint.isNotEmpty() }?.let { T(it.hint, 13, 400, pal.text2, TextAlign.Center, Modifier.padding(top = 8.dp)) }
            if (r.heard.isNotEmpty()) T("Máy nghe được: ${r.heard}", 12, 400, pal.text3, TextAlign.Center, Modifier.padding(top = 8.dp))
            val p = out.pitch
            if (p.ok && p.ref != null && p.match != null) {
                val txt = if (p.match) "Cao độ khớp mẫu từ điển." else "Cao độ gần mẫu [${p.heard}], từ điển là [${p.accent}]."
                T(txt + if (!p.confident) " (độ tin cậy thấp)" else "", 13, 500, if (p.match) pal.success else pal.warn, TextAlign.Center, Modifier.padding(top = 8.dp))
            }
            if (pcm != null) Chip("Nghe lại bản ghi", icon = "play") { vm.player.playPcm(pcm) }
        }
    }
}

@Composable
private fun PitchResultView(a: Pitch.Analysis, pcm: FloatArray?, vm: AppVm) {
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth()) {
        val c = a.compare
        if (!c.ok) T(c.reason ?: "Không đo được cao độ.", 14, 500, pal.text2)
        else {
            T(if (c.similar) "Đường cao độ của bạn giống mẫu từ điển." else "Đường cao độ của bạn chưa khớp hoàn toàn với mẫu.", 15, 700, if (c.similar) pal.success else pal.warn)
            for (t in c.transitions) {
                val txt = when { t.match == null -> "Mora ${t.mora}: chưa rõ"; t.match -> "Mora ${t.mora}: khớp"; else -> "Mora ${t.mora}: ${if (t.expected > 0) "cần lên" else if (t.expected < 0) "cần xuống" else "cần giữ"}" }
                T(txt, 13, 400, if (t.match == false) pal.warn else pal.text2, modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (pcm != null) Chip("Nghe lại bản ghi", icon = "play") { vm.player.playPcm(pcm) }
    }
}

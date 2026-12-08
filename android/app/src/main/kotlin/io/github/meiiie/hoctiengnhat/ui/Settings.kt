package io.github.meiiie.hoctiengnhat.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.AppVm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(vm: AppVm) {
    val s = vm.study ?: return
    vm.rev
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var name by remember { mutableStateOf(s.st.user.optString("name")) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = try {
                val text = vm.exportJson()
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
                "Đã xuất tệp sao lưu"
            } catch (e: Exception) { "Không xuất được tệp" }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            status = try {
                val text = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: "" }
                if (text.length > 50_000_000 || !vm.importJson(text)) "Tệp không hợp lệ. Tiến độ hiện tại được giữ nguyên." else "Đã nhập tiến độ"
            } catch (e: Exception) { "Không nhập được tệp. Tiến độ hiện tại được giữ nguyên." }
        }
    }
    fun set(k: String, v: Any) { s.st.set.put(k, v); vm.touch() }
    Screen("Cài đặt", { vm.back() }) {
        Eyebrow("Tên")
        Field(name, { name = it; s.st.user.put("name", it); vm.touch() }, "Tên của bạn")
        Eyebrow("Học")
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            T("Từ mới mỗi ngày", 16, 500, modifier = Modifier.weight(1f))
            val n = s.newPerDay()
            Chip("−") { s.st.user.put("goal", maxOf(0, n - 5).toString()); vm.touch() }
            Spacer(Modifier.width(10.dp)); T("$n", 18, 700); Spacer(Modifier.width(10.dp)); Chip("+") { s.st.user.put("goal", minOf(25, n + 5).toString()); vm.touch() }
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            T("Mục tiêu câu mỗi ngày", 16, 500, modifier = Modifier.weight(1f))
            val g = s.goalAns()
            Chip("−") { set("goalAns", maxOf(5, g - 5)) }
            Spacer(Modifier.width(10.dp)); T("$g", 18, 700); Spacer(Modifier.width(10.dp)); Chip("+") { set("goalAns", g + 5) }
        }
        Toggle(s.rev(), "Thẻ hai chiều (Việt → Nhật)") { set("rev", it) }
        Toggle(s.st.bool("autoplay", true), "Tự phát âm") { set("autoplay", it) }
        Toggle(s.st.bool("slow", false), "Phát chậm") { set("slow", it) }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            T("Thuật toán ôn", 16, 500, modifier = Modifier.weight(1f))
            Seg(listOf("fsrs" to "FSRS", "sm2" to "Anki"), s.st.str("algo", "fsrs")) { set("algo", it) }
        }
        val ret = (s.st.num("retention", 0.9) * 100).toInt()
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            T("Mức nhớ mục tiêu", 16, 500, modifier = Modifier.weight(1f))
            Chip("−") { set("retention", (maxOf(70, ret - 1)) / 100.0) }
            Spacer(Modifier.width(10.dp)); T("$ret%", 18, 700); Spacer(Modifier.width(10.dp)); Chip("+") { set("retention", (minOf(97, ret + 1)) / 100.0) }
        }
        Eyebrow("Hiển thị")
        Toggle(s.st.str("furigana", "on") != "off", "Furigana") { set("furigana", if (it) "on" else "off") }
        Toggle(s.st.str("romaji", "off") == "on", "Romaji") { set("romaji", if (it) "on" else "off") }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            T("Giao diện", 16, 500, modifier = Modifier.weight(1f))
            Seg(listOf("system" to "Hệ thống", "light" to "Sáng", "dark" to "Tối"), s.st.str("theme", "system")) { set("theme", it) }
        }
        Eyebrow("Sao lưu")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("Xuất", Modifier.weight(1f), "sec", "download") { export.launch("hoc-tieng-nhat-tien-do-${s.today()}.json") }
            Btn("Nhập", Modifier.weight(1f), "sec", "upload") { import.launch(arrayOf("application/json", "text/plain", "*/*")) }
        }
        if (status.isNotEmpty()) T(status, 14, 500, pal.text2, modifier = Modifier.padding(top = 8.dp))
        Eyebrow("Giấy phép")
        T("Neko · Biểu tượng Lucide (ISC). JMdict và KANJIDIC2: EDRDG, CC BY-SA 4.0. Câu ví dụ: Tatoeba (CC BY 2.0 FR) và các nguồn ghi trong dữ liệu. Nét chữ: KanjiVG (CC BY-SA 3.0). Cao độ: Kanjium. Nhận dạng âm vị: prj-beatrice/japanese-hubert-base-phoneme-ctc-v4 (Apache-2.0). Nghĩa Việt dịch từ JMdict, cần người bản ngữ kiểm tra.", 12, 400, pal.text3)
        Spacer(Modifier.height(24.dp))
    }
}

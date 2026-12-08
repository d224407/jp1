package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.AppVm
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Screen(title: String, onBack: (() -> Unit)?, scroll: Boolean = true, trailing: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onBack, trailing)
        val m = Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp)
        Column(if (scroll) m.verticalScroll(rememberScrollState()) else m, content = content)
    }
}

private class Mode(val key: String, val icon: String, val title: String, val sub: String)

private fun whenText(t: Long, now: Long): String {
    val ms = t - now
    if (ms < 3_600_000) return "sau ${maxOf(1, (ms / 60_000).toInt())} phút"
    val tm = SimpleDateFormat("HH:mm", Locale("vi")).format(Date(t))
    val d = java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val today = java.time.LocalDate.now()
    return when {
        d == today -> "hôm nay lúc $tm"
        d == today.plusDays(1) -> "ngày mai lúc $tm"
        else -> SimpleDateFormat("EEEE d/M", Locale("vi")).format(Date(t))
    }
}

@Composable
fun HomeScreen(vm: AppVm) {
    val s = vm.study ?: return
    vm.rev
    LaunchedEffect(Unit) { s.applyFreezes() }
    val now = System.currentTimeMillis()
    val deck = s.deck()
    val cards = s.allCards(deck)
    val q = s.counts(cards, now)
    val due = q.r + q.l
    val streak = s.streakNow()
    val log = s.st.log.optJSONObject(s.today())
    val rev = log?.optInt("rev") ?: 0
    val ga = s.goalAns()
    val used = s.usage(now)
    val learned = deck.count { s.introduced(it.id) }
    val hr = java.time.LocalTime.now().hour
    val hi = if (hr < 11) "Chào buổi sáng" else if (hr < 18) "Chào buổi chiều" else "Chào buổi tối"
    val name = s.st.user.optString("name").ifEmpty { "bạn" }
    val (mood, msg) = when {
        rev >= ga -> "happy" to "Xong mục tiêu hôm nay. Giỏi lắm, $name!"
        rev == 0 && streak > 0 -> "encouraging" to "$hi, $name.\nBạn có thể học tiếp hoặc nghỉ theo thời gian của mình."
        else -> "wave" to "$hi, $name.\n" + if (due > 0) "Mình ôn những từ đến hạn trước nhé." else "Học từng chút, nhớ lâu hơn."
    }
    val additions = listOfNotNull(if (q.n > 0) "${q.n} từ mới" else null, if (q.b > 0) "${q.b} chiều mới của từ đã gặp" else null).joinToString(" · ")
    val reviewSub = when {
        due > 0 -> "$due thẻ ôn trong ngày" + if (additions.isNotEmpty()) " · $additions" else ""
        additions.isNotEmpty() -> "Không có thẻ đến hạn · $additions"
        else -> s.nextDueAt(cards, now)?.let { "Lần ôn tiếp theo ${whenText(it, now)}" } ?: "Đã hết từ mới trong bộ đang chọn."
    }
    val hard = s.hardWords().size
    val best = s.st.best.optLong("match")
    val modes = listOf(
        Mode("learn", "brain", "Học", "Chọn nghĩa, nhớ lại, điền vào câu và nghe – chép"),
        Mode("cards", "layers", "Thẻ ghi nhớ", "Lướt bộ từ và tự kiểm tra"),
        Mode("hard", "target", "Từ khó", if (hard > 0) "$hard từ hay sai, gắn sao hoặc hay quên" else "Chưa có từ khó nào"),
        Mode("speak", "mic", "Luyện nói", "Cao độ và nhịp mora, phản hồi ước lượng"),
        Mode("listen", "headphones", "Nghe – chép", "Nghe từ rồi gõ lại"),
        Mode("kana", "languages", "Bảng kana", "Nghe, nhớ và viết từng chữ"),
        Mode("write", "pen-line", "Viết chữ", "Xem nét và tự viết bằng ngón tay"),
        Mode("match", "zap", "Ghép thẻ", if (best > 0) "Kỷ lục %.1f giây".format(best / 1000.0) else "Ghép nhanh nhất có thể"),
        Mode("test", "clipboard-check", "Kiểm tra", "20 câu hỗn hợp, chấm điểm"),
        Mode("list", "list-checks", "Danh sách từ", "Tìm, nghe, gắn sao (${s.st.star.length()})"),
        Mode("stats", "chart-column", "Thống kê", "Tiến độ theo cấp độ"),
    )
    Screen("Tiếng Nhật cùng Neko", null, trailing = { IconBtn("settings-2", "Cài đặt") { vm.go("settings") } }) {
        Mascot(mood, msg)
        Card(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T("Hôm nay", 16, 700, modifier = Modifier.weight(1f))
                Icon("flame", 18.dp, pal.warn); Spacer(Modifier.width(4.dp)); T("$streak ngày", 14, 700, pal.warn)
                val fz = s.st.streak.optInt("freeze")
                if (fz > 0) { Spacer(Modifier.width(8.dp)); Icon("shield", 16.dp, pal.warn); T("$fz", 14, 700, pal.warn) }
            }
            Row(Modifier.padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom) {
                T("$rev", 30, 800); T(" / $ga câu", 15, 500, pal.text3, modifier = Modifier.weight(1f).padding(bottom = 4.dp))
                T("${used.words} từ mới", 14, 400, pal.text3)
            }
            Bar(rev.toFloat() / ga)
            Row(Modifier.fillMaxWidth().padding(top = 14.dp)) {
                for ((n, l) in listOf("$learned" to "từ đã ôn", "$due" to "thẻ ôn trong ngày", "${deck.size}" to s.deckName())) {
                    Column(Modifier.weight(1f)) { T(n, 20, 700); T(l, 12, 400, pal.text3) }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(listOf(5, 4, 3, 2, 1).size) { i ->
                val n = listOf(5, 4, 3, 2, 1)[i]
                val open = s.unlocked(n)
                Chip("N$n", on = s.st.filter.optString("cefr") == "N$n", icon = if (open) null else "lock") {
                    if (open) { s.st.filter.put("cefr", "N$n"); vm.touch() } else vm.go("unlock/$n")
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth(), onClick = { vm.go("review") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon("calendar-clock", 26.dp, pal.primary); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) { T("Ôn theo lịch", 18, 700, pal.primary); T(reviewSub, 14, 400, pal.text2) }
                Icon("chevron-right", 22.dp, pal.primary)
            }
        }
        for (m in modes) {
            Spacer(Modifier.height(8.dp))
            Card(Modifier.fillMaxWidth(), onClick = {
                if (m.key == "hard" && hard == 0) return@Card
                if (deck.isEmpty() && m.key !in listOf("stats", "kana", "write")) return@Card
                vm.go(m.key)
            }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(m.icon, 24.dp, pal.text2); Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) { T(m.title, 16, 700); T(m.sub, 13, 400, pal.text3) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

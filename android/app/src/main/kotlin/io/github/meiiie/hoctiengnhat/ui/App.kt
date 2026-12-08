package io.github.meiiie.hoctiengnhat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.AppVm

@Composable
fun App(vm: AppVm) {
    val s = vm.study
    vm.rev
    AppTheme(s?.st?.str("theme", "system") ?: "system") {
        Box(Modifier.fillMaxSize().background(pal.bg).systemBarsPadding().imePadding()) {
            when {
                vm.failed -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    MascotCentered("meditate", "Chưa tải được bộ từ.")
                    Btn("Thử lại", Modifier.fillMaxWidth()) { vm.load() }
                }
                s == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Neko("meditate", 120) }
                else -> Router(vm)
            }
        }
    }
}

@Composable
private fun Router(vm: AppVm) {
    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
    val r = vm.route
    val base = r.substringBefore('/')
    val arg = r.substringAfter('/', "")
    when (base) {
        "home" -> HomeScreen(vm)
        "review" -> ReviewScreen(vm)
        "cards" -> CardsScreen(vm)
        "learn" -> LearnScreen(vm, false)
        "hard" -> LearnScreen(vm, true)
        "listen" -> ListenScreen(vm)
        "test" -> TestScreen(vm)
        "match" -> MatchScreen(vm)
        "list" -> ListScreen(vm)
        "stats" -> StatsScreen(vm)
        "kana" -> KanaScreen(vm)
        "write" -> WriteScreen(vm, arg.ifEmpty { null })
        "speak" -> SpeakScreen(vm, arg.ifEmpty { null })
        "settings" -> SettingsScreen(vm)
        "unlock" -> UnlockScreen(vm, arg.toIntOrNull() ?: 4)
        else -> HomeScreen(vm)
    }
}

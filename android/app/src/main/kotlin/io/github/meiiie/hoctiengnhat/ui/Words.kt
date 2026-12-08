package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.meiiie.hoctiengnhat.data.Example
import io.github.meiiie.hoctiengnhat.data.Word

/** Japanese text with optional furigana above kanji. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RubyText(parts: List<io.github.meiiie.hoctiengnhat.data.Ruby>, size: Int = 20, furigana: Boolean = true, color: Color = pal.text) {
    FlowRow(verticalArrangement = Arrangement.Bottom) {
        for (p in parts) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (furigana) T(p.ruby ?: " ", (size * .5).toInt().coerceAtLeast(9), 400, pal.text2, TextAlign.Center)
                T(p.base, size, 500, color)
            }
        }
    }
}

@Composable
fun ExampleView(e: Example, furigana: Boolean) {
    Column {
        if (e.furigana.isNotEmpty()) RubyText(e.furigana, 20, furigana) else T(e.text, 20)
        if (e.vi.isNotEmpty()) T(e.vi, 15, 400, pal.text2, modifier = Modifier.padding(top = 4.dp))
    }
}

fun accentLabel(a: Int?): String = when (a) { null -> ""; 0 -> "Heiban [0]"; 1 -> "Atamadaka [1]"; else -> "[$a]" }

/** High/low pitch line for the dictionary accent, one box per mora. */
@Composable
fun PitchLine(kana: String, accent: Int?) {
    val ms = io.github.meiiie.hoctiengnhat.core.Kana.morae(kana)
    val pat = io.github.meiiie.hoctiengnhat.core.Pitch.pattern(ms.size, accent, true) ?: return
    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
        ms.forEachIndexed { i, m ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(end = 4.dp)) {
                Box(Modifier.width(30.dp).height(if (pat[i] == 1) 22.dp else 6.dp))
                Box(Modifier.width(30.dp).height(3.dp).background(if (pat[i] == 1) pal.primary else pal.border))
                T(m, 16, 500, align = TextAlign.Center)
            }
        }
    }
}

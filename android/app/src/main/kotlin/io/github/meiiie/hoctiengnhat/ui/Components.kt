package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun T(
    text: String, size: Int = 16, weight: Int = 400, color: Color = pal.text, align: TextAlign = TextAlign.Start,
    modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE,
) {
    BasicText(
        text, modifier,
        style = TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight(weight), textAlign = align, lineHeight = (size * 1.4f).sp),
        maxLines = maxLines,
    )
}

@Composable
fun Icon(name: String, size: Dp = 22.dp, tint: Color = pal.text, desc: String? = null) {
    val d = IconData.paths[name] ?: ""
    val path = remember(d) { PathParser().parsePathString(d).toPath() }
    val m = if (desc != null) Modifier.size(size).semantics { contentDescription = desc } else Modifier.size(size)
    Canvas(m) {
        val k = this.size.minDimension / 24f
        withTransform({ scale(k, k, pivot = Offset.Zero) }) {
            drawPath(path, tint, style = Stroke(width = 2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun IconBtn(name: String, desc: String, on: Boolean = false, enabled: Boolean = true, tint: Color = pal.text, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(if (on) pal.text else Color.Transparent)
            .alpha(if (enabled) 1f else .35f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(name, 22.dp, if (on) pal.bg else tint, desc) }
}

/** kind: "main" filled, "sec" outlined, "soft" tinted */
@Composable
fun Btn(
    label: String, modifier: Modifier = Modifier, kind: String = "main", icon: String? = null,
    enabled: Boolean = true, onClick: () -> Unit,
) {
    val bg = when (kind) { "main" -> pal.text; "soft" -> pal.primarySoft; else -> pal.surface }
    val fg = when (kind) { "main" -> pal.bg; "soft" -> pal.primary; else -> pal.text }
    Row(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(50)).background(bg)
            .then(if (kind == "sec") Modifier.border(1.dp, pal.border, RoundedCornerShape(50)) else Modifier)
            .alpha(if (enabled) 1f else .4f)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, 20.dp, fg); Spacer(Modifier.width(8.dp)) }
        T(label, 16, 600, fg)
    }
}

@Composable
fun Chip(label: String, on: Boolean = false, icon: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(50))
            .background(if (on) pal.text else pal.surface)
            .border(1.dp, if (on) pal.text else pal.border, RoundedCornerShape(50))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, 16.dp, if (on) pal.bg else pal.text2); Spacer(Modifier.width(6.dp)) }
        T(label, 14, 600, if (on) pal.bg else pal.text)
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(pal.surface).border(BorderStroke(1.dp, pal.border), shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(pad),
        content = content,
    )
}

@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier, color: Color = pal.primary) {
    Box(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(pal.surface2)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().background(color))
    }
}

@Composable
fun Eyebrow(text: String) { T(text.uppercase(), 12, 700, pal.text3, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)) }

@Composable
fun Toggle(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Switch) { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        T(label, 16, 500, modifier = Modifier.weight(1f))
        Box(Modifier.width(48.dp).height(28.dp).clip(RoundedCornerShape(50)).background(if (on) pal.primary else pal.surface2).padding(3.dp)) {
            Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(22.dp).clip(CircleShape).background(if (on) pal.onPrimary else pal.text3))
        }
    }
}

@Composable
fun Seg(options: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).background(pal.surface2).padding(3.dp)) {
        for ((k, l) in options) {
            val on = k == value
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) pal.surface else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onChange(k) }.padding(horizontal = 14.dp, vertical = 8.dp),
            ) { T(l, 14, if (on) 700 else 500, if (on) pal.text else pal.text2) }
        }
    }
}

@Composable
fun Field(
    value: String, onChange: (String) -> Unit, hint: String = "", modifier: Modifier = Modifier,
    ime: ImeAction = ImeAction.Done, onDone: () -> Unit = {}, border: Color = pal.border,
) {
    BasicTextField(
        value, onChange, modifier.fillMaxWidth(),
        textStyle = TextStyle(color = pal.text, fontSize = 20.sp),
        cursorBrush = SolidColor(pal.primary), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ime), keyboardActions = KeyboardActions(onDone = { onDone() }, onSearch = { onDone() }, onGo = { onDone() }),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(pal.surface)
                    .border(1.5.dp, border, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) T(hint, 18, 400, pal.text3)
                inner()
            }
        },
    )
}

/** Top bar with optional back button and trailing slot. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconBtn("arrow-left", "Quay lại", onClick = onBack) else Spacer(Modifier.width(12.dp))
        T(title, 20, 700, modifier = Modifier.weight(1f).padding(start = 4.dp), maxLines = 1)
        trailing()
    }
}

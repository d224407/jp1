package io.github.meiiie.hoctiengnhat.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip

/** Simple Neko cat. mood: wave | happy | encouraging | celebrate | meditate */
@Composable
fun Neko(mood: String, size: Int = 96) {
    val body = Color(0xFF2A2928); val deco = Color(0xFF226452); val light = Color(0xFFF6F5F2)
    Canvas(Modifier.size(size.dp)) {
        val w = this.size.width; val h = this.size.height
        val c = Offset(w / 2, h * 0.56f)
        val r = w * 0.38f
        val ear = Path().apply {
            moveTo(c.x - r * .95f, c.y - r * .2f); lineTo(c.x - r * .75f, c.y - r * 1.25f); lineTo(c.x - r * .15f, c.y - r * .85f); close()
            moveTo(c.x + r * .95f, c.y - r * .2f); lineTo(c.x + r * .75f, c.y - r * 1.25f); lineTo(c.x + r * .15f, c.y - r * .85f); close()
        }
        drawPath(ear, body)
        drawCircle(body, r, c)
        drawCircle(deco, r * .16f, Offset(c.x, c.y - r * .78f))
        val ey = c.y - r * .1f; val dx = r * .42f
        val stroke = Stroke(width = w * .035f, cap = StrokeCap.Round)
        fun arc(x: Float, up: Boolean) {
            val p = Path()
            val s = r * .17f
            if (up) { p.moveTo(x - s, ey + s * .5f); p.quadraticBezierTo(x, ey - s * 1.1f, x + s, ey + s * .5f) }
            else { p.moveTo(x - s, ey - s * .3f); p.quadraticBezierTo(x, ey + s * 1.1f, x + s, ey - s * .3f) }
            drawPath(p, light, style = stroke)
        }
        when (mood) {
            "happy", "celebrate" -> { arc(c.x - dx, true); arc(c.x + dx, true) }
            "meditate" -> { arc(c.x - dx, false); arc(c.x + dx, false) }
            else -> { drawCircle(light, r * .13f, Offset(c.x - dx, ey)); drawCircle(light, r * .13f, Offset(c.x + dx, ey)) }
        }
        val mouth = Path().apply {
            val my = c.y + r * .3f
            if (mood == "encouraging") { moveTo(c.x - r * .18f, my + r * .05f); quadraticBezierTo(c.x, my, c.x + r * .18f, my + r * .05f) }
            else { moveTo(c.x - r * .22f, my); quadraticBezierTo(c.x, my + r * .28f, c.x + r * .22f, my) }
        }
        drawPath(mouth, light, style = stroke)
        if (mood == "wave" || mood == "celebrate") {
            drawCircle(body, r * .22f, Offset(c.x + r * 1.05f, c.y - r * .1f))
        }
    }
}

@Composable
fun Mascot(mood: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Neko(mood, 88)
        Spacer(Modifier.width(12.dp))
        Box(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(pal.text).padding(horizontal = 16.dp, vertical = 10.dp)) {
            T(text, 16, 600, pal.bg)
        }
    }
}

@Composable
fun MascotCentered(mood: String, text: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Neko(mood, 120)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(pal.text).padding(horizontal = 16.dp, vertical = 10.dp)) {
            T(text, 16, 600, pal.bg, TextAlign.Center)
        }
    }
}

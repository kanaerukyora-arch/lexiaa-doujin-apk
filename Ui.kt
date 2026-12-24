package id.doujinku

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

class Pal(val name: String, val bg: Color, val s1: Color, val s2: Color, val line: Color, val tx: Color, val tx2: Color, val ac: Color, val on: Color)
private fun p(n: String, vararg c: Long) = c.map { Color(0xFF000000 or it) }.let { Pal(n, it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7]) }
val THEMES = listOf(
    p("Malam", 0x0e0f13, 0x16181f, 0x1f222c, 0x2a2e3a, 0xf1efe9, 0x9a9ca8, 0xff5a3c, 0xffffff),
    p("Terang", 0xf6f3ec, 0xfffdf8, 0xefeadf, 0xe0d9ca, 0x1b1a17, 0x6d6a61, 0xe2401f, 0xffffff),
    p("AMOLED", 0x000000, 0x0b0b0b, 0x151515, 0x222222, 0xf5f5f5, 0x8a8a8a, 0xffd23f, 0x111111),
    p("Sakura", 0xfff3f5, 0xffffff, 0xffe3e9, 0xf8cdd7, 0x3a1a26, 0x96647a, 0xe84a7f, 0xffffff),
    p("Samudra", 0x071a24, 0x0c2632, 0x123342, 0x1c4558, 0xe6f6fa, 0x86aebb, 0x2fd6c3, 0x04201d),
    p("Hutan", 0x0f1710, 0x172218, 0x203022, 0x2c402e, 0xedf3e6, 0x96a88f, 0x9be35a, 0x12200a),
    p("Senja", 0x1c1026, 0x271733, 0x342044, 0x472d5b, 0xfbeef2, 0xb598c2, 0xff8a4c, 0x2a1004),
    p("Sepia", 0xf1e7d0, 0xf8f0dc, 0xe7dabd, 0xd6c6a3, 0x3b2f1c, 0x806f52, 0x9c5a1c, 0xffffff))
val LocalPal = staticCompositionLocalOf { THEMES[0] }
val Ease = CubicBezierEasing(.2f, .7f, .2f, 1f)
fun hsl(h: Int, s: Float, l: Float) = Color.hsl(((h % 360 + 360) % 360).toFloat(), s, l)

@Composable fun T(t: String, size: Int = 14, color: Color = LocalPal.current.tx, bold: Boolean = false, lines: Int = 99, m: Modifier = Modifier) =
    Text(t, m, color, size.sp, fontFamily = if (size >= 18) S.head else if (bold) S.strong else S.body, fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal, maxLines = lines, overflow = TextOverflow.Ellipsis, lineHeight = (size * 1.25).sp)

/** :active { transform: scale() } */
@Composable fun Modifier.tap(down: Float = .94f, f: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s = animateFloatAsState(if (pressed) down else 1f, tween(200), label = "tap")
    return graphicsLayer { scaleX = s.value; scaleY = s.value }.clickable(src, LocalIndication.current, onClick = f)
}

/** .rv reveal */
@Composable fun Modifier.reveal(wait: Int = 0): Modifier {
    // cukup muncul sekali: item yang digulir balik nggak dianimasikan ulang
    var shown by rememberSaveable { mutableStateOf(false) }
    val a = remember { Animatable(if (shown || !S.on("anim")) 1f else 0f) }
    LaunchedEffect(Unit) { if (a.value < 1f) { delay(wait.coerceAtMost(120).toLong()); shown = true; a.animateTo(1f, tween(320, easing = Ease)) } }
    return graphicsLayer { alpha = a.value; translationY = (1 - a.value) * 28.dp.toPx(); scaleX = .97f + .03f * a.value; scaleY = scaleX }
}

@Composable fun Icon(n: String, color: Color = LocalPal.current.tx, size: Int = 22, fill: Boolean = false) {
    val path = remember(n) { PathParser().parsePathString(ICON[n]!!).toPath() }
    Canvas(Modifier.size(size.dp)) {
        scale(this.size.width / 24f, Offset.Zero) {
            drawPath(path, color, style = if (fill) Fill else Stroke(1.9f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** halftone + radial glow + gradient, sama dengan .cv / .slide. Kuas & titik dibuat sekali per ukuran, bukan tiap frame. */
fun Modifier.art(h: Int, dot: Float = 9f) = drawWithCache {
    val base = Brush.linearGradient(listOf(hsl(h + 30, .65f, .28f), hsl(h - 30, .6f, .12f)))
    fun glow(c: Color, at: Offset) = Brush.radialGradient(listOf(c, Color.Transparent), at, size.maxDimension.coerceAtLeast(1f) * .6f)
    val g1 = glow(hsl(h, .85f, .64f), Offset(size.width * .28f, size.height * .18f))
    val g2 = glow(hsl(h + 70, .8f, .5f), Offset(size.width * .85f, size.height * .9f))
    val shade = Brush.verticalGradient(.45f to Color.Transparent, 1f to Color.Black.copy(.72f))
    val step = dot.dp.toPx()
    val rows = ArrayList<Pair<Color, List<Offset>>>()
    var y = step / 2
    while (y < size.height * .65f) {
        val pts = ArrayList<Offset>()
        var x = step / 2
        while (x < size.width) { pts.add(Offset(x, y)); x += step }
        rows.add(Color.White.copy(.2f * (1 - y / size.height)) to pts)
        y += step
    }
    val d = 2.6.dp.toPx()
    onDrawBehind {
        drawRect(base); drawRect(g1); drawRect(g2)
        rows.forEach { (c, pts) -> drawPoints(pts, PointMode.Points, c, d, StrokeCap.Round) }
        drawRect(shade)
    }
}

@Composable fun Btn(label: String, ghost: Boolean = false, icon: String? = null, f: () -> Unit) {
    val c = LocalPal.current
    val fg = if (ghost) c.tx else c.on
    Row(Modifier.tap(f = f).clip(RoundedCornerShape(50)).background(if (ghost) c.s2 else c.ac).padding(20.dp, 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        icon?.let { Icon(it, fg, 18) }
        T(label, 14, fg, true)
    }
}

@Composable fun Chip(label: String, on: Boolean = false, f: () -> Unit) {
    val c = LocalPal.current
    Box(Modifier.tap(.92f, f).clip(RoundedCornerShape(50)).background(if (on) c.ac else c.s1).border(1.dp, if (on) c.ac else c.line, RoundedCornerShape(50)).padding(14.dp, 8.dp)) {
        T(label, 13, if (on) c.on else c.tx2, true)
    }
}

/** Placeholder berdenyut saat data lagi dimuat. */
@Composable fun Pulse(m: Modifier) {
    val c = LocalPal.current
    val a by rememberInfiniteTransition(label = "pulse").animateFloat(.35f, .85f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "a")
    Box(m.background(c.s2.copy(alpha = a), RoundedCornerShape(16.dp)))
}

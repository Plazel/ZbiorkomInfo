package io.github.plazel.zbiorkominfo

import android.content.Context
import android.util.Xml
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.xmlpull.v1.XmlPullParser

/** Ikona strony: proste SVG z assets/ikony (ścieżki, prostokąty, kółka, przesunięcie i skala). */
class Rysunek(val w: Float, val h: Float, val k: List<Ksztalt>) {
    class Ksztalt(val p: Path, val tx: Float, val ty: Float, val s: Float, val fill: Int, val stroke: Int, val sw: Float, val round: Boolean, val dash: FloatArray?)   // 0 – brak, 1 – kolor ikony, 2 – tło

    fun DrawScope.rysuj(color: Color, bg: Color, x: Float, y: Float, side: Float, grubosc: Float = 1f) { val z = side / maxOf(w, h)
        withTransform({ translate(x + (side - w * z) / 2, y + (side - h * z) / 2); scale(z, z, Offset.Zero) }) { k.forEach { q -> withTransform({ translate(q.tx, q.ty); scale(q.s, q.s, Offset.Zero) }) {
            if (q.fill > 0) drawPath(q.p, if (q.fill == 2) bg else color, style = Fill)
            if (q.stroke > 0) drawPath(q.p, color, style = Stroke(q.sw * grubosc, cap = if (q.round) StrokeCap.Round else StrokeCap.Butt, join = if (q.round) StrokeJoin.Round else StrokeJoin.Miter, pathEffect = q.dash?.let { PathEffect.dashPathEffect(it) })) } } } }

    companion object {
        private val mem = java.util.concurrent.ConcurrentHashMap<String, Rysunek>()
        fun of(c: Context, n: String): Rysunek = mem.getOrPut(n) { c.assets.open("ikony/$n.svg").use { czytaj(it) } }
        private class St(val fill: Int, val stroke: Int, val sw: Float, val round: Boolean, val tx: Float, val ty: Float, val s: Float)
        private val TR = Regex("(translate|scale)\\(([-\\d.]+)[ ,]*([-\\d.]+)?\\)")
        private fun czytaj(i: java.io.InputStream): Rysunek {
            val x = Xml.newPullParser(); x.setInput(i, "UTF-8"); val out = ArrayList<Ksztalt>(); var w = 24f; var h = 24f; val st = ArrayDeque<St>(); st.addLast(St(1, 0, 1f, false, 0f, 0f, 1f))
            while (x.next() != XmlPullParser.END_DOCUMENT) { if (x.eventType == XmlPullParser.END_TAG) { st.removeAt(st.size - 1); continue }; if (x.eventType != XmlPullParser.START_TAG) continue
                fun a(n: String) = x.getAttributeValue(null, n)
                fun f(n: String) = a(n)?.toFloatOrNull() ?: 0f
                fun col(v: String?, o: Int) = when (v) { null -> o; "none" -> 0; else -> 1 }
                val p = st.last(); var tx = p.tx; var ty = p.ty; var s = p.s
                a("transform")?.let { t -> TR.findAll(t).forEach { m -> val u = m.groupValues[2].toFloat(); if (m.groupValues[1] == "scale") s *= u else { tx += u * s; ty += (m.groupValues[3].toFloatOrNull() ?: 0f) * s } } }
                val q = St(if (a("style")?.contains("fill:var(--bg)") == true) 2 else col(a("fill"), p.fill), col(a("stroke"), p.stroke), a("stroke-width")?.toFloatOrNull() ?: p.sw, a("stroke-linecap")?.let { it == "round" } ?: p.round, tx, ty, s); st.addLast(q)
                if (x.name == "svg") { a("viewBox")?.split(' ')?.map { it.toFloat() }?.let { v -> w = v[2]; h = v[3]; if (v[0] != 0f || v[1] != 0f) { st.removeAt(st.size - 1); st.addLast(St(q.fill, q.stroke, q.sw, q.round, -v[0], -v[1], 1f)) } } }
                val path = when (x.name) { "path" -> PathParser().parsePathString(a("d")).toPath()
                    "rect" -> Path().apply { val rx = f("rx"); addRoundRect(RoundRect(Rect(Offset(f("x"), f("y")), Size(f("width"), f("height"))), rx, rx)) }
                    "circle" -> Path().apply { val r = f("r"); addOval(Rect(Offset(f("cx") - r, f("cy") - r), Size(2 * r, 2 * r))) }
                    else -> null }
                if (path != null) out.add(Ksztalt(path, q.tx, q.ty, q.s, q.fill, q.stroke, q.sw, q.round, a("stroke-dasharray")?.split(' ')?.map { it.toFloat() }?.toFloatArray())) }
            return Rysunek(w, h, out)
        }
    }
}

/** Kolor półprzezroczysty (nieaktywny przycisk) działa na gotowy rysunek: kreski rysowane osobno prześwitywałyby na sobie w miejscach styku. */
@Composable
fun Ikona(n: String, size: Dp, color: Color = Zi.k.fg, modifier: Modifier = Modifier, opis: String? = null, bg: Color = Zi.k.bg, grubosc: Float = 1f) {
    val c = LocalContext.current; val r = remember(n) { Rysunek.of(c, n) }
    Canvas(modifier.size(if (r.w < r.h) size * (r.w / r.h) else size, size).then(if (color.alpha < 1f) Modifier.graphicsLayer(alpha = color.alpha, compositingStrategy = CompositingStrategy.Offscreen) else Modifier).then(if (opis != null) Modifier.semantics { contentDescription = opis } else Modifier)) { with(r) { val s = this@Canvas.size.maxDimension; rysuj(color.copy(alpha = 1f), bg, (this@Canvas.size.width - s) / 2, 0f, s, grubosc) } }
}

/** Kółko wczytywania strony: pierścień z ciemnym łukiem, obrót 2,4 s. */
@Composable
fun Kolko(size: Dp = 34.dp, modifier: Modifier = Modifier) {
    val a by rememberInfiniteTransition(label = "k").animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "k"); val k = Zi.k
    Canvas(modifier.size(size)) { val s = this.size.width * .1f; val o = Offset(s / 2, s / 2); val z = Size(this.size.width - s, this.size.height - s); drawArc(k.line, 0f, 360f, false, o, z, style = Stroke(s)); drawArc(k.fg, a, 90f, false, o, z, style = Stroke(s)) }
}

/** Wczytywanie treści: kółko dopiero po chwili, przy szybkim wczytaniu nic nie miga. */
@Composable
fun Wczytywanie(modifier: Modifier = Modifier) {
    var on by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { kotlinx.coroutines.delay(350); on = true }
    Box(modifier.fillMaxWidth().padding(vertical = 64.dp), Alignment.Center) { if (on) Kolko(modifier = Modifier.semantics { contentDescription = "Trwa wczytywanie" }) }
}

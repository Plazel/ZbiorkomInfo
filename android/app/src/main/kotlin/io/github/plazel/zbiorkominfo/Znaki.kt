package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.Miejsca
import io.github.plazel.zbiorkominfo.core.Palette
import io.github.plazel.zbiorkominfo.core.Route

private val HEX = java.util.concurrent.ConcurrentHashMap<String, Color>()
fun kolorHex(s: String): Color = HEX.getOrPut(s) { val h = s.removePrefix("#").let { if (it.length == 3) it.map { c -> "$c$c" }.joinToString("") else it }; Color(0xFF000000 or h.toLong(16)) }

/** Kolor znaku linii: jak na stronie – kolorowe tylko linie częste i kolej, nocne czarne, reszta szara. */
fun kolorLinii(r: Route, p: Palette, k: Kolory): Color = if (r.f || r.t == "rail") kolorHex(p.of(r)) else if (r.t == "night") k.night else k.grey
/** Kolor linii na mapie: szara linia nocna i zwykła odróżnialna od podkładu. */
fun kolorNaMapie(r: Route, p: Palette): String = if (r.f || r.t == "rail") p.of(r).let { if (it.length == 4) "#" + it.drop(1).map { c -> "$c$c" }.joinToString("") else it } else if (r.t == "night") "#22262b" else "#7d858e"
fun okragly(r: Route) = r.t == "tram" || r.nt || r.n == "S22" || r.t == "rail" && r.n.length <= 2

/** Znak linii: tramwaj – koło, autobus i trolejbus – kwadrat, kolej – zaokrąglony; dłuższe oznaczenia poszerzają znak. */
@Composable
fun Znak(r: Route, p: Palette, size: Dp = 42.dp, modifier: Modifier = Modifier, przygas: Boolean = false, stale: Boolean = false, onClick: (() -> Unit)? = null) {
    val k = Zi.k; val bg = kolorLinii(r, p, k); val fg = if (r.f || r.t == "rail") kolorHex(p.text(r)) else Color.White; val okr = okragly(r); val sh = if (okr || r.t == "rail") CircleShape else RoundedCornerShape(size * Rog.ZNAK)
    val n = r.n; val f = size.value * .42f * when { !okr && r.t != "rail" && n.length <= 3 -> 1f; n.length <= 2 -> 1f; n.length == 3 && (okr || stale) -> .88f; stale || okr -> if (n.length == 4) .72f else .6f; else -> .95f }; val szeroki = !okr && !stale && n.length > 3 || r.t == "rail" && !stale && n.length > 2
    val opis = "Linia " + n + if (r.ends.isNotEmpty()) ": " + r.ends.joinToString(" – ") else ""
    Box(modifier.then(if (szeroki) Modifier.height(size).defaultMinSize(minWidth = size) else Modifier.size(size)).clip(sh).background(if (przygas) bg.copy(alpha = .35f) else bg).then(if (k.dark && r.t == "night" && !okr) Modifier.ramka(k.line, r = size * Rog.ZNAK) else Modifier).semantics { contentDescription = opis }
        .then(if (onClick != null) Modifier.dotyk(tlo = Color.Black.copy(alpha = .25f), onClick = onClick) else Modifier).padding(horizontal = if (szeroki) size * .16f else 0.dp), Alignment.Center) {
        if (n == "❄") Ikona("sniezynka", size * .6f, fg) else BasicText(n, style = TextStyle(fg, with(LocalDensity.current) { f.dp.toSp() }, FontWeight.SemiBold, fontFamily = RobotoWaski, textAlign = TextAlign.Center, letterSpacing = (-.02).em), maxLines = 1, softWrap = false)
    }
}

/** Numer słupka albo peronu przy nazwie przystanku. */
@Composable
fun Slupek(nr: String, rail: Boolean = false, color: Color = Zi.k.muted, size: Float = 14f, modifier: Modifier = Modifier) { if (nr.isEmpty()) return
    if (rail) T("peron $nr", modifier, size.sp, color = color, max = 1) else androidx.compose.foundation.layout.Row(modifier.semantics { contentDescription = "słupek $nr" }, androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp), Alignment.CenterVertically) { Ikona("slupek", (size + 1).dp, color); T(nr, size = size.sp, color = color, max = 1) } }

/** Tekst komunikatu ze znakami linii w miejscu numerów („na liniach 2, 6 i 12”). */
@Composable
fun zeZnakami(t: String, m: Miasto?, lines: List<String>, bold: Boolean = false): Pair<AnnotatedString, Map<String, InlineTextContent>> {
    val inl = HashMap<String, InlineTextContent>(); val a = buildAnnotatedString { fun put(s: String) { if (bold) withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(s) } else append(s) }
        var i = 0; if (m != null) Miejsca.linii(t, lines) { m.poNumerze(it) != null }.forEach { (x, y) -> put(t.substring(i, x)); val n = t.substring(x, y); val r = m.poNumerze(n)!!; appendInlineContent("l$n", n); i = y
            val w = if (r.n.length > 3 && !okragly(r)) 1.7f + (r.n.length - 3) * .4f else 1.7f
            inl["l$n"] = InlineTextContent(Placeholder(w.em, 1.7.em, PlaceholderVerticalAlign.TextCenter)) { Znak(r, m.pal, with(LocalDensity.current) { 24.sp.toDp() }, stale = r.n.length <= 3) } }
        put(t.substring(i)) }
    return a to inl
}

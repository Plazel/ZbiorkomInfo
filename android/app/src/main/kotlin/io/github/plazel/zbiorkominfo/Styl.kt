package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup

/** Kolory strony ZbiorkomInfo (jasny i ciemny motyw). */
@Immutable
data class Kolory(
    val dark: Boolean, val bg: Color, val fg: Color, val muted: Color, val line: Color, val panel: Color, val stripe: Color, val grey: Color, val night: Color, val head: Color, val headFg: Color,
    val mark: Color, val now: Color, val tw1: Color, val tw2: Color, val alert: Color, val alertBg: Color, val boardHead: Color, val accent: Color = Color(0xFFD71920), val rail: Color = Color(0xFF141414), val railOn: Color = Color(0xFF2A2A2A), val railFg: Color = Color(0xFFB9BEC5),
)
private fun c(x: Long) = Color(0xFF000000 or x)
val JASNE = Kolory(false, c(0xffffff), c(0x1f2a37), c(0x5d6977), c(0xe3e7ec), c(0xf4f6f9), c(0xf2f4f7), c(0x8a929b), c(0x22262b), c(0x444b56), c(0xffffff), c(0xffe27a), c(0xfbd9c4), c(0xcfe3f7), c(0xd9efd3), c(0xc4161c), c(0xf2f2f3), c(0xd3d8de))
val CIEMNE = Kolory(true, c(0x14181d), c(0xe7ebf0), c(0x9aa5b2), c(0x2a3139), c(0x1c2229), c(0x1a1f25), c(0x5d656e), c(0x000000), c(0x2b323b), c(0xffffff), c(0x6e5a10), c(0x5a3420), c(0x23415e), c(0x2c4a2a), c(0xff6b61), c(0x1f242a), c(0x2b323b))
val LocalKolory = staticCompositionLocalOf { JASNE }

val Roboto = FontFamily(Font(R.font.roboto_400, FontWeight.Normal), Font(R.font.roboto_500, FontWeight.Medium), Font(R.font.roboto_700, FontWeight.Bold))
val RobotoWaski = FontFamily(Font(R.font.roboto_condensed_400, FontWeight.Normal), Font(R.font.roboto_condensed_600, FontWeight.SemiBold))

object Zi { val k: Kolory @Composable get() = LocalKolory.current }

@Composable
fun Styl(dark: Boolean, akcent: Color? = null, content: @Composable () -> Unit) = CompositionLocalProvider(LocalKolory provides remember(dark, akcent) { (if (dark) CIEMNE else JASNE).let { if (akcent != null) it.copy(accent = akcent) else it } }, content = content)

/** Tekst w kroju strony. */
@Composable
fun T(
    t: String, modifier: Modifier = Modifier, size: TextUnit = 15.sp, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, waski: Boolean = false, max: Int = Int.MAX_VALUE, align: TextAlign = TextAlign.Unspecified, lh: Float = 1.35f, soft: Boolean = true, styl: androidx.compose.ui.text.font.FontStyle? = null, /** przekreślony */ skresl: Boolean = false, /** wiersze dokładnie wysokości [lh], także niższe niż krój */ zwarte: Boolean = false,
) = BasicText(tr(t), modifier, TextStyle(if (color == Color.Unspecified) Zi.k.fg else color, size, w, fontFamily = if (waski) RobotoWaski else Roboto, textAlign = align, lineHeight = size * lh, lineHeightStyle = if (zwarte) LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None) else null, fontStyle = styl, textDecoration = if (skresl) androidx.compose.ui.text.style.TextDecoration.LineThrough else null), overflow = TextOverflow.Ellipsis, maxLines = max, softWrap = soft)

/** Wysokość znaku linii w tekście i najmniejsza wysokość wiersza z takimi znakami (w wielkościach pisma): wiersz zawsze wyższy od znaku i nieprzycinany, inaczej znaki w ostatnim wierszu są ucięte, a kolejne rzędy zachodzą na siebie. */
const val ZNAK_W_TEKSCIE = 1.55f
private const val WIERSZ_ZNAKOW = 1.75f

@Composable
fun T(t: AnnotatedString, modifier: Modifier = Modifier, size: TextUnit = 15.sp, w: FontWeight = FontWeight.Normal, color: Color = Color.Unspecified, max: Int = Int.MAX_VALUE, lh: Float = 1.4f, /** przekreślony */ skresl: Boolean = false, inline: Map<String, androidx.compose.foundation.text.InlineTextContent> = emptyMap()) =
    BasicText(if (inline.isEmpty() && t.spanStyles.isEmpty()) AnnotatedString(tr(t.text)) else t, modifier, TextStyle(if (color == Color.Unspecified) Zi.k.fg else color, size, w, fontFamily = Roboto, lineHeight = size * (if (inline.isEmpty()) lh else maxOf(lh, WIERSZ_ZNAKOW)), lineHeightStyle = if (inline.isEmpty()) null else LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None), textDecoration = if (skresl) androidx.compose.ui.text.style.TextDecoration.LineThrough else null), overflow = TextOverflow.Ellipsis, maxLines = max, inlineContent = inline)

/** Tytuł ekranu (jak .boardH na stronie). */
@Composable fun Tytul(t: String, modifier: Modifier = Modifier) = T(t, modifier.semantics { heading() }, 20.sp, FontWeight.Bold)
/** Nagłówek podsekcji. */
@Composable fun Podtytul(t: String, modifier: Modifier = Modifier) = T(t, modifier.semantics { heading() }, 14.7.sp, FontWeight.Medium, Zi.k.muted)
@Composable fun Kreska(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(Zi.k.line))

/** Naciśnięcie bez fali: szare tło, jak na stronie. */
@Composable
fun Modifier.dotyk(opis: String? = null, enabled: Boolean = true, role: Role? = Role.Button, tlo: Color = Zi.k.fg.copy(alpha = .08f), onLong: (() -> Unit)? = null, onClick: () -> Unit): Modifier {
    val s = remember { MutableInteractionSource() }; val on by s.collectIsPressedAsState()
    val m = (if (on) this.background(tlo) else this)
    return m.combinedClickable(s, null, enabled, opis?.let(::tr), role, onLongClick = onLong, onClick = onClick)
}

/** Przycisk z samą ikoną; podpis po przytrzymaniu i dla czytnika ekranu. */
@Composable
fun Przycisk(ikona: String, opis: String, modifier: Modifier = Modifier, on: Boolean = false, enabled: Boolean = true, size: Dp = 44.dp, ic: Dp = 22.dp, color: Color = Color.Unspecified, onClick: () -> Unit) {
    val k = Zi.k; var tip by remember { mutableStateOf(false) }
    Box(modifier.size(size).semantics { contentDescription = opis }.rog().background(if (on) k.fg else Color.Transparent).dotyk(null, enabled, onLong = { tip = true }, onClick = onClick), Alignment.Center) {
        Ikona(ikona, ic, if (on) k.bg else if (!enabled) k.fg.copy(alpha = .3f) else if (color != Color.Unspecified) color else k.fg)
        if (tip) Podpowiedz(opis) { tip = false }
    }
}

@Composable
fun Podpowiedz(t: String, onEnd: () -> Unit) {
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(1600); onEnd() }
    Popup(Alignment.BottomCenter, IntOffset(0, 90), onDismissRequest = onEnd) { Box(Modifier.background(Zi.k.fg, RoundedCornerShape(Rog.r)).padding(10.dp, 6.dp)) { T(t, size = 13.sp, color = Zi.k.bg) } }
}

/** Przycisk z napisem: główny – ciemny, pozostałe – jasne z ramką. */
@Composable
fun PrzyciskT(t: String, modifier: Modifier = Modifier, glowny: Boolean = true, enabled: Boolean = true, onClick: () -> Unit) {
    val k = Zi.k; val bg = if (glowny) k.fg else k.bg
    Box(modifier.sizeIn(minHeight = 44.dp).rog().background(if (enabled) bg else k.line).ramka(if (glowny && enabled) bg else if (enabled) k.fg else k.line).dotyk(null, enabled, tlo = if (glowny) k.bg.copy(alpha = .18f) else k.fg.copy(alpha = .08f), onClick = onClick).padding(16.dp, 10.dp), Alignment.Center) {
        T(t, size = 15.sp, w = FontWeight.Medium, color = if (!enabled) k.muted else if (glowny) k.bg else k.fg, align = TextAlign.Center)
    }
}

/** Zaokrąglenia (średnie – wybór użytkownika 30.12.2026, tylko w aplikacji): wszystkie promienie biorą się stąd. */
object Rog { /** przyciski, pola i karty */ val r = 8.dp; /** okna */ val okno = 14.dp; /** małe pola wyboru */ val maly = 5.dp; /** kwadratowy znak linii: ułamek boku */ const val ZNAK = .19f }
fun Modifier.rog(r: Dp = Rog.r) = clip(RoundedCornerShape(r))
/** panel wysuwany z dołu: tło i ramka z zaokrąglonymi górnymi rogami */
@Composable
fun Modifier.arkusz(): Modifier { val k = Zi.k; return clip(RoundedCornerShape(topStart = Rog.okno, topEnd = Rog.okno)).background(k.bg).drawWithContent { drawContent(); val s = 1.dp.toPx(); val r = Rog.okno.toPx(); drawRoundRect(k.line, Offset(s / 2, s / 2), Size(size.width - s, size.height + 2 * r), CornerRadius(r - s / 2), Stroke(s)) } }
/** ramka z tym samym promieniem co [rog], rysowana na treści – wiersze z własnym tłem nie zasłaniają jej rogów */
fun Modifier.ramka(c: Color, w: Dp = 1.dp, r: Dp = Rog.r) = drawWithContent { drawContent(); val s = w.toPx(); val q = (minOf(r.toPx(), size.minDimension / 2) - s / 2).coerceAtLeast(0f); drawRoundRect(c, Offset(s / 2, s / 2), Size(size.width - s, size.height - s), CornerRadius(q), Stroke(s)) }

/** Przełącznik: okrągły tor i kółko. */
@Composable
fun Przelacznik(t: String, on: Boolean, modifier: Modifier = Modifier, /** funkcja próbna */ beta: Boolean = false, enabled: Boolean = true, onChange: (Boolean) -> Unit) = Row(modifier.fillMaxWidth().dotyk(enabled = enabled, role = Role.Switch) { onChange(!on) }.semantics { contentDescription = t + if (on) ", włączone" else ", wyłączone" }.alpha(if (enabled) 1f else .4f).padding(vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    val k = Zi.k
    Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { T(t, Modifier.weight(1f, false)); if (beta) Beta(k.muted) }
    Box(Modifier.size(40.dp, 22.dp).clip(CircleShape).background(if (on) k.fg else k.bg).ramka(if (on) k.fg else k.grey, 1.5.dp, 11.dp).padding(4.dp), if (on) Alignment.CenterEnd else Alignment.CenterStart) { Spacer(Modifier.size(14.dp).background(if (on) k.bg else k.grey, CircleShape)) }
}

/** Wybór jednej z kilku wartości: przyciski obok siebie, wybrany ciemny. Równe, a gdy najdłuższe słowo się nie mieści (inne języki) – szerokość według słów. */
@Composable
fun <V> Wybor(opcje: List<Pair<V, String>>, on: V, modifier: Modifier = Modifier, onPick: (V) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth().rog().ramka(Zi.k.line)) {
    val mt = rememberTextMeasurer(); val st = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Roboto); val napisy = opcje.map { tr(it.second) }; val w = constraints.maxWidth; val zapas = with(LocalDensity.current) { 14.dp.toPx() }
    val wagi = remember(napisy, w) { val sl = napisy.map { n -> n.split(' ').maxOf { mt.measure(it, st).size.width } + zapas }; val cale = napisy.map { mt.measure(it, st).size.width + zapas }; if (sl.all { it <= w.toFloat() / sl.size }) sl.map { 1f } else if (cale.sum() <= w) cale else sl }
    Row(Modifier.height(IntrinsicSize.Min)) { opcje.forEachIndexed { i, (v, t) -> val s = v == on; Box(Modifier.weight(wagi[i]).fillMaxHeight().background(if (s) Zi.k.fg else Color.Transparent).dotyk { onPick(v) }.padding(6.dp, 11.dp), Alignment.Center) { T(t, size = 14.sp, w = FontWeight.Medium, color = if (s) Zi.k.bg else Zi.k.fg, align = TextAlign.Center, max = 2) } } }
}

/** Wczytywanie, wyszukiwanie i komunikaty zamiast treści: na środku wolnego miejsca, nigdy przy górze (wymaganie użytkownika 30.12.2026). Gdy się nie mieszczą – przewijane. */
@Composable
fun Srodek(modifier: Modifier = Modifier.fillMaxSize(), tresc: @Composable () -> Unit) = BoxWithConstraints(modifier) { val h = maxHeight; Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = if (constraints.hasBoundedHeight) h else 0.dp), Arrangement.Center, Alignment.CenterHorizontally) { tresc() } }

/** Trwające wyszukiwanie: kółko i podpis. */
@Composable
fun Trwa(tekst: String) = Column(Modifier.fillMaxWidth().padding(24.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) { Kolko(46.dp); T(tekst, w = FontWeight.Medium, align = TextAlign.Center) }

/** Komunikat na środku: ikona, tytuł, wyjaśnienie. */
@Composable
fun Pusto(tytul: String, opis: String? = null, ikona: String = "info", modifier: Modifier = Modifier, dalej: (@Composable () -> Unit)? = null) = Column(modifier.fillMaxWidth().padding(24.dp, 56.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Ikona(ikona, 62.dp, Zi.k.muted); Spacer(Modifier.height(6.dp)); T(tytul, size = 18.sp, w = FontWeight.Bold, align = TextAlign.Center)
    if (opis != null) T(opis, color = Zi.k.muted, align = TextAlign.Center)
    if (dalej != null) { Spacer(Modifier.height(10.dp)); dalej() }
}

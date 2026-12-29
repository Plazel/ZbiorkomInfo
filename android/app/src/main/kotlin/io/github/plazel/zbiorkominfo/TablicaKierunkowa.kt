package io.github.plazel.zbiorkominfo

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.DaneKonta
import io.github.plazel.zbiorkominfo.core.Diody
import io.github.plazel.zbiorkominfo.core.Natural
import io.github.plazel.zbiorkominfo.core.Tablica
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ---- rysowanie

/** Punkty jednego koloru do narysowania naraz. */
private fun DrawScope.punkty(p: FloatArray, kolor: Int, srednica: Float) = drawIntoCanvas { it.nativeCanvas.drawPoints(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = kolor; strokeWidth = srednica; strokeCap = Paint.Cap.ROUND }) }
private inline fun srodki(kol: Int, wys: Int, p: Float, czy: (Int) -> Boolean): FloatArray { val o = FloatArray(kol * wys * 2); var n = 0; for (y in 0 until wys) for (x in 0 until kol) if (czy(y * kol + x)) { o[n++] = (x + .5f) * p; o[n++] = (y + .5f) * p }; return o.copyOf(n) }

/** Poświata: rozmyty obraz diod w rozmiarze siatki, rozciągany na tablicę (rozmycie 0,9 diody, jak na stronie). */
private fun poswiata(g: IntArray, kol: Int, wys: Int): Bitmap { val k = FloatArray(7) { Math.exp(-(it - 3) * (it - 3) / (2 * .81)).toFloat() }.let { a -> val s = a.sum(); FloatArray(7) { a[it] / s } }; val n = kol * wys; val c = Array(4) { FloatArray(n) }
    for (i in 0 until n) if (g[i] != 0) { c[0][i] = 1f; c[1][i] = (g[i] shr 16 and 255) / 255f; c[2][i] = (g[i] shr 8 and 255) / 255f; c[3][i] = (g[i] and 255) / 255f }
    for (a in c) { val t = FloatArray(n); for (y in 0 until wys) for (x in 0 until kol) { var s = 0f; for (d in -3..3) if (x + d in 0 until kol) s += a[y * kol + x + d] * k[d + 3]; t[y * kol + x] = s }; for (y in 0 until wys) for (x in 0 until kol) { var s = 0f; for (d in -3..3) if (y + d in 0 until wys) s += t[(y + d) * kol + x] * k[d + 3]; a[y * kol + x] = s } }
    val px = IntArray(n) { i -> val a = c[0][i]; val q = { j: Int -> (c[j][i] / a * 255).toInt().coerceIn(0, 255) }; if (a < .004f) 0 else ((a * .32f * 255).toInt().coerceIn(0, 255) shl 24) or (q(1) shl 16) or (q(2) shl 8) or q(3) }; return Bitmap.createBitmap(px, kol, wys, Bitmap.Config.ARGB_8888) }

/** Tablica z diod: zgaszone ledwo widoczne, zapalone z lekką poświatą. */
@Composable
fun Diodowa(g: IntArray?, kol: Int, wys: Int, opis: String, modifier: Modifier = Modifier, swieci: Boolean = true) { val swiatlo = remember(g) { if (swieci && g != null) poswiata(g, kol, wys).asImageBitmap() else null }
    Spacer(modifier.aspectRatio(kol.toFloat() / wys).semantics { contentDescription = opis }.drawWithCache { val p = size.width / kol; val zgaszone = srodki(kol, wys, p) { true }
        val warstwy = if (g == null) emptyList() else g.toHashSet().filter { it != 0 }.map { c -> (if (c == -1) 0xFFF3F6FF.toInt() else c) to srodki(kol, wys, p) { g[it] == c } }; val blask = if (g == null) FloatArray(0) else srodki(kol, wys, p) { g[it] != 0 }
        onDrawBehind { drawRect(Color(0xFF060707)); punkty(zgaszone, 0x0FFFFFFF, p * .68f); if (swiatlo != null) drawImage(swiatlo, IntOffset.Zero, IntSize(kol, wys), IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low); warstwy.forEach { (c, a) -> punkty(a, c, p * .86f) }; if (p > 3f) punkty(blask, 0x52FFFFFF, p * .34f) } }) }

/** FlipDot: obracane krążki; [faza] – ms od zmiany tekstu, krążki przewracają się falą od lewej. */
@Composable
fun Krazkowa(on: BooleanArray?, przed: BooleanArray?, faza: () -> Float, opis: String, modifier: Modifier = Modifier) { val kol = Diody.W; val wys = Diody.H
    Spacer(modifier.aspectRatio(kol.toFloat() / wys).semantics { contentDescription = opis }.drawWithCache { val p = size.width / kol; val r = p * .44f; val rusza = on != null && przed != null; val stale = { i: Int -> !rusza || on!![i] == przed!![i] }
        val zolte = if (on == null) FloatArray(0) else srodki(kol, wys, p) { on[it] && stale(it) }; val czarne = srodki(kol, wys, p) { on == null || !on[it] && stale(it) }; val swiatla = FloatArray(zolte.size) { zolte[it] - r * .3f }
        onDrawBehind { drawRect(Color(0xFF121413)); punkty(czarne, 0xFF24272A.toInt(), 2 * r); punkty(zolte, 0xFFF2E22A.toInt(), 2 * r); if (p > 3f) punkty(swiatla, 0x38FFFFFF, r * .56f)
            if (rusza) { val e = faza(); for (i in 0 until kol * wys) if (!stale(i)) { val x = i % kol; val t = ((e - FALA * x / kol) / OBROT).coerceIn(0f, 1f); val st = if (t < .5f) przed!![i] else on!![i]; val rx = maxOf(.01f, r * (if (t < 1f) Math.abs(Math.cos(t * Math.PI)).toFloat() else 1f)); drawOval(if (st) Color(0xFFF2E22A) else Color(0xFF24272A), Offset((x + .5f) * p - rx, (i / kol + .5f) * p - r), Size(2 * rx, 2 * r)) } } } }) }
private const val OBROT = 260f; private const val FALA = 520f

/** Tablica w działaniu: kolejne teksty co 6 s, za długi wiersz przewijany. */
@Composable
fun TablicaNaZywo(t: Tablica, modifier: Modifier = Modifier, pominiete: (List<String>) -> Unit = {}) { val w = t.wersje; var i by remember(w.size) { mutableIntStateOf(0) }; var sx by remember(t) { mutableIntStateOf(0) }; var plynie by remember { mutableStateOf(false) }; val cur = w[i % w.size]; val flap = t.mode == "flap"
    if (w.size > 1) CoCzas(1000L * Tablica.CO_ILE_S, w.size) { delay(1000L * Tablica.CO_ILE_S); i = (i + 1) % w.size }
    if (plynie) CoCzas(40, t) { sx++ }
    if (!flap) { var o by remember { mutableStateOf<Diody.Obraz?>(null) }; LaunchedEffect(cur, sx) { withContext(Dispatchers.Default) { Diody.obraz(cur, sx) }.let { o = it; plynie = it.plynie; pominiete(it.pominiete) } }; Diodowa(o?.siatka, Diody.W, Diody.H, cur.tytul, modifier) }
    else { var on by remember { mutableStateOf<BooleanArray?>(null) }; var przed by remember { mutableStateOf<BooleanArray?>(null) }; val faza = remember { mutableFloatStateOf(0f) }; var nr by remember { mutableIntStateOf(0) }
        LaunchedEffect(cur, sx) { val (n, pl) = withContext(Dispatchers.Default) { Diody.krazki(cur, sx) }; plynie = pl; pominiete(emptyList()); val obrot = nr != i && !pl && on != null; nr = i; faza.floatValue = 0f; przed = if (obrot) on else null; on = n
            if (obrot) { val t0 = withFrameNanos { it }; while (faza.floatValue < FALA + OBROT) faza.floatValue = withFrameNanos { it - t0 } / 1e6f; przed = null } }
        Krazkowa(on, przed, { faza.floatValue }, cur.tytul, modifier) } }

// ---- edytor

/** Edytowana tablica: zapamiętana w telefonie, zapisane – na koncie, wspólne ze stroną. */
class StanTablicyK(private val s: Stan) {
    var t by mutableStateOf(s.prefs.getString("tablica", null)?.let { x -> runCatching { Tablica.z(JsonParser.parseString(x).asJsonObject) }.getOrNull() } ?: Tablica.START); private set
    val pola = mutableStateMapOf<String, TextFieldValue>()
    val zapisane: List<Pair<String, Tablica>> get() = s.konta.dane?.let { DaneKonta.tablice(it) }.orEmpty()
    val zapisana: Tablica? get() = zapisane.firstOrNull { it.first == t.id }?.second
    val zmieniona: Boolean get() = zapisana.let { it == null || it.json() != t.json() }
    fun pole(k: String, v: String) = pola[k]?.takeIf { it.text == v } ?: TextFieldValue(v, TextRange(v.length))
    fun zmien(n: Tablica) { t = n; s.prefs.edit().putString("tablica", n.json().apply { n.id?.let { addProperty("id", it) } }.toString()).apply() }
    fun otworz(id: String, x: Tablica) { pola.clear(); zmien(x.copy(id = id)) }
    fun zapisz(nowa: Boolean = false) { val id = t.id?.takeIf { !nowa && zapisana != null } ?: DaneKonta.nowaTablica(); s.konta.zmien(DaneKonta.zmianaTablicy(id, t)); zmien(t.copy(id = id)) }
    /** nowa tablica zaczyna z tą samą treścią (np. ta sama linia w drugą stronę), a bieżąca jest najpierw zapisana */
    fun nowa() { if (!t.pusta && zmieniona) zapisz(); pola.clear(); zmien(t.copy(id = null)) }
    fun usun(id: String) { s.konta.zmien(DaneKonta.zmianaBezTablicy(id)); if (t.id == id) zmien(t.copy(id = null)) }
    fun ustaw(ids: List<String>) = s.konta.zmien(DaneKonta.zmianaKolejnosci(ids))
}

@Composable
fun TablicaKierunkowa(s: Stan) { val e = remember { StanTablicyK(s) }; val t = e.t; val k = Zi.k; var brak by remember { mutableStateOf(emptyList<String>()) }
    if (s.tablicaAuto && t.id != null && e.zapisana != null) LaunchedEffect(t) { delay(900); if (e.zmieniona) e.zapisz() }
    BoxWithConstraints(Modifier.fillMaxSize()) { val szer = maxWidth; val dwie = szer >= SZEROKO; val niski = maxHeight < 420.dp
        val naglowek: @Composable () -> Unit = { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Tytul("Tablica Kierunkowa", Modifier.weight(1f)); Przycisk("zapisz", if (e.zapisana != null) "Zapisz zmiany" else "Zapisz", enabled = !t.pusta && e.zmieniona) { e.zapisz() }; if (e.zapisana != null) Przycisk("zapisz1", "Zapisz jako nową") { e.zapisz(true) }; Przycisk("dodaj", "Nowa tablica") { e.nowa() } } }
        Column(Modifier.fillMaxSize().padding(top = if (niski) 2.dp else 10.dp)) { if (!niski) Box(Modifier.padding(start = 16.dp, end = 8.dp)) { naglowek() }
            // tablica zostaje na widoku także przy otwartej klawiaturze i przewiniętych ustawieniach
            Box(Modifier.fillMaxWidth().padding(horizontal = if (szer < 600.dp) 0.dp else 16.dp, vertical = 8.dp), Alignment.Center) { Box(Modifier.widthIn(max = 1200.dp).background(Color(0xFF121417)).padding(6.dp)) { TablicaNaZywo(t, Modifier.fillMaxWidth()) { brak = it } } }
            if (brak.isNotEmpty()) T("Pominięto nieobsługiwane znaki: " + brak.joinToString(" "), Modifier.padding(horizontal = 16.dp, vertical = 2.dp), 13.5.sp, color = k.muted)
            if (dwie) Row(Modifier.weight(1f).padding(horizontal = 16.dp), Arrangement.spacedBy(28.dp)) { Column(Modifier.weight(1.5f).verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 24.dp)) { if (niski) naglowek(); Edytor(e, szer * .55f) }; Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(top = 6.dp, bottom = 24.dp)) { Zapisane(e) } }
            else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp, 6.dp, 16.dp, 28.dp)) { if (niski) naglowek(); Edytor(e, szer - 32.dp); Spacer(Modifier.height(26.dp)); Zapisane(e) } } } }

@Composable
private fun Edytor(e: StanTablicyK, w: Dp) { val t = e.t; val k = Zi.k; var klaw by remember { mutableStateOf(false) }; var shift by remember { mutableStateOf(false) }; var ost by remember { mutableStateOf("top") }; var kolor by remember { mutableStateOf(false) }
    @Composable fun grupa(on: String, vararg o: Triple<String, String, String>, f: (String) -> Unit) = Row(Modifier.ramka(k.line)) { o.forEach { (v, ik, op) -> val s = v == on; Box(Modifier.size(44.dp, 42.dp).background(if (s) k.fg else Color.Transparent).dotyk(op) { f(v) }.semantics { contentDescription = op; selected = s }, Alignment.Center) { if (ik.length == 2) T(ik, size = 15.sp, w = FontWeight.Bold, color = if (s) k.bg else k.fg) else Ikona(ik, 20.dp, if (s) k.bg else k.fg) } } }
    fun tekst(kl: String, v: String): Tablica = when { kl == "top" -> t.copy(top = v); kl == "bottom" -> t.copy(bottom = v); kl == "line" -> t.copy(line = v); kl.startsWith("xt") -> t.copy(xt = t.xt.toMutableList().also { it[kl.drop(2).toInt()] = v }); else -> t.copy(xb = t.xb.toMutableList().also { it[kl.drop(2).toInt()] = v }) }
    fun wartosc(kl: String): String? = when { kl == "top" -> t.top; kl == "bottom" -> t.bottom; kl == "line" -> t.line; kl.startsWith("xt") -> t.xt.getOrNull(kl.drop(2).toInt()); else -> t.xb.getOrNull(kl.drop(2).toInt()) }
    fun limit(kl: String) = if (kl == "line") 4 else if (kl == "top" || kl.startsWith("xt")) 48 else 60
    fun wpisz(kl: String, n: TextFieldValue) { val v = if (n.text.length > limit(kl)) n.copy(text = n.text.take(limit(kl)), selection = TextRange(minOf(n.selection.end, limit(kl)))) else n; e.pola[kl] = v; if (v.text != wartosc(kl)) e.zmien(tekst(kl, v.text)) }
    @Composable fun pole(kl: String, opis: String, modifier: Modifier, pod: String = "", on: Boolean = true) = PoleT(e.pole(kl, wartosc(kl) ?: ""), { wpisz(kl, it) }, opis, modifier, podpowiedz = pod, enabled = on) { if (it) ost = kl }
    @Composable fun wiersz(tytul: String, kl: String, pod: String, dalsze: List<String>, on: Boolean) = Opis(tytul) { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Row(verticalAlignment = Alignment.CenterVertically) { pole(kl, tytul, Modifier.weight(1f), pod, on); Przycisk("klawiatura", "Znaki diakrytyczne", on = klaw && ost == kl, enabled = on) { val b = klaw && ost == kl; klaw = !b; ost = kl }; Przycisk("dodaj", "Dodaj kolejny tekst", enabled = on) { e.zmien(if (kl == "top") t.copy(xt = t.xt + "") else t.copy(xb = t.xb + "")) } }
        dalsze.indices.forEach { i -> val x = (if (kl == "top") "xt" else "xb") + i; Row(verticalAlignment = Alignment.CenterVertically) { pole(x, "$tytul, tekst ${i + 2}", Modifier.weight(1f), "Kolejny tekst ${i + 2}", on); Przycisk("zamknij", "Usuń tekst", ic = 16.dp) { e.pola.clear(); e.zmien(if (kl == "top") t.copy(xt = t.xt.filterIndexed { j, _ -> j != i }) else t.copy(xb = t.xb.filterIndexed { j, _ -> j != i })) } } } } }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val tryby = listOf("white" to "Biały", "amber" to "Bursztynowy", "color" to "Kolorowy", "flap" to "FlipDot"); val ust = { m: String -> e.zmien(t.copy(mode = m, digits = if (m == "color" || t.digits != "contrast") "auto" else t.digits)) }
        if (w >= 440.dp) Wybor(tryby, t.mode) { ust(it) } else Column(verticalArrangement = Arrangement.spacedBy((-1).dp)) { tryby.chunked(2).forEach { x -> Wybor(x, t.mode) { ust(it) } } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { grupa(t.rows2, Triple("equal", "wiersz2", "Dolny wiersz standardowy"), Triple("small", "wiersz1", "Dolny wiersz mały")) { e.zmien(t.copy(rows2 = it)) }; grupa(t.align, Triple("left", "dolewej", "Wyrównaj do lewej"), Triple("center", "wysrodkuj", "Wyśrodkuj")) { e.zmien(t.copy(align = it)) }
            grupa(t.long, Triple("fit", "zmniejsz", "Zmniejsz za długi tekst"), Triple("scroll", "przewijaj", "Przewijaj za długi tekst")) { e.zmien(t.copy(long = it)) }; grupa(t.case, Triple("upper", "AA", "Wielkie litery"), Triple("mixed", "Aa", "Litery jak wpisano"), Triple("lower", "aa", "Małe litery")) { e.zmien(t.copy(case = it)) } }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { Opis("Numer linii") { pole("line", "Numer linii", Modifier.width(92.dp)) }
            if (t.mode != "color") Opis(if (t.mode == "flap") "Wyświetlacz" else "Cyfry", Modifier.weight(1f)) { if (t.mode == "flap") Wybor(listOf("std" to "Standardowy", "contrast" to "Kontrast"), t.flap) { e.zmien(t.copy(flap = it)) } else Wybor(listOf("auto" to "Auto", "contrast" to "Kontrast"), t.digits) { e.zmien(t.copy(digits = it)) } } }
        if (t.mode == "color") Opis("Kolor pola") { FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { val wl = t.color.lowercase() !in Tablica.KOLORY; Tablica.KOLORY.forEach { c -> Probka(c, t.color.equals(c, true)) { e.zmien(t.copy(color = c)) } }; Probka(if (wl) t.color else "#444a52", wl, "Własny kolor", "+") { kolor = true } } }
        wiersz("Górny wiersz", "top", "", t.xt, true); wiersz("Dolny wiersz", "bottom", if (t.top.isBlank()) "Najpierw wpisz górny wiersz" else "", t.xb, t.top.isNotBlank())
        if (klaw) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { @Composable fun kl(t0: String?, opis: String, on: Boolean = false, f: () -> Unit) = Box(Modifier.size(40.dp, 42.dp).background(if (on) k.fg else k.panel).dotyk(opis, onClick = f), Alignment.Center) { if (t0 == null) Ikona("shift", 19.dp, if (on) k.bg else k.fg) else T(t0, size = 17.sp) }
            kl(null, "Wielkie litery", shift) { shift = !shift }; Tablica.znaki(shift).forEach { g -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { g.forEach { c -> kl(c, c) { val x = if (wartosc(ost) == null || ost == "line") "top" else ost; val v = e.pole(x, wartosc(x)!!); val a = v.selection.min; val b = v.selection.max; if (v.text.length - (b - a) < limit(x)) wpisz(x, TextFieldValue(v.text.replaceRange(a, b, c), TextRange(a + c.length))) } } } } }
        Opis("Piktogram") { FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Tablica.PIKTOGRAMY.forEach { (p, n) -> val on = t.picto == p; Box(Modifier.size(52.dp, 46.dp).background(if (on) k.fg else Color.Transparent).ramka(if (on) k.fg else k.line).dotyk(n) { e.zmien(t.copy(picto = p)) }.semantics { contentDescription = n; selected = on }, Alignment.Center) { if (p == "none") T("—", color = if (on) k.bg else k.muted) else Diodowa(remember(p) { Diody.piktogram(p)?.let { b -> IntArray(b.size) { if (b[it]) -1 else 0 } } }, 27, 24, n, Modifier.width(38.dp), false) } } } } }
    if (kolor) WlasnyKolor(t.color, { kolor = false }) { e.zmien(t.copy(color = it)) } }

@Composable
private fun Probka(c: String, on: Boolean, opis: String = c, znak: String? = null, f: () -> Unit) = Box(Modifier.size(38.dp).ramka(if (on) Zi.k.fg else Zi.k.line, if (on) 3.dp else 1.dp).padding(5.dp).background(Color(Diody.kolor(c))).dotyk(opis, onClick = f).semantics { contentDescription = opis; selected = on }, Alignment.Center) { if (znak != null) T(znak, size = 16.sp, color = if (Diody.jasnosc(c) > .55) Color.Black else Color.White) }

@Composable
private fun WlasnyKolor(c: String, koniec: () -> Unit, wez: (String) -> Unit) { var v by remember { mutableStateOf(TextFieldValue(c.removePrefix("#"))) }; val ok = v.text.length == 6
    Okno(koniec) { T("Własny kolor", size = 17.sp, w = FontWeight.Bold)
        // odcienie w kolumnach, jasność w wierszach
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { listOf(.92f, .75f, .55f, .38f, .22f).forEach { j -> Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { (0 until 12).forEach { h -> val x = Color.hsl(h * 30f, .85f, j * .62f + .06f); val hex = "%06x".format(x.toArgb() and 0xFFFFFF); Box(Modifier.weight(1f).height(34.dp).background(x).dotyk("#$hex") { v = TextFieldValue(hex) }) } } } }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { T("#"); PoleT(v, { n -> v = n.copy(text = n.text.lowercase().filter { it in '0'..'9' || it in 'a'..'f' }.take(6)) }, "Kod koloru", Modifier.width(120.dp)); Box(Modifier.weight(1f).height(44.dp).background(if (ok) Color(Diody.kolor(v.text)) else Color.Transparent).ramka(Zi.k.line)) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { PrzyciskT("Anuluj", glowny = false, onClick = koniec); PrzyciskT("Wybierz", enabled = ok) { wez("#" + v.text); koniec() } } } }

/** Zapisane tablice: foldery linii, w folderze przytrzymanie wiersza pozwala go przenieść. */
@Composable
private fun Zapisane(e: StanTablicyK) { val k = Zi.k; val l = e.zapisane; var f by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }; var usun by remember { mutableStateOf<Pair<String, Tablica>?>(null) }; val foldery = l.map { it.second.folder }.filter { it.isNotEmpty() }.distinct().sortedWith(Natural); val fo = f?.takeIf { it in foldery }
    androidx.activity.compose.BackHandler(fo != null) { f = null }
    Column { Row(Modifier.fillMaxWidth().dotyk("Wróć do listy", fo != null) { f = null }.padding(bottom = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (fo != null) Ikona("lewo", 16.dp); T(if (fo == null) "Zapisane tablice" else "Linia $fo", size = 15.8.sp, w = FontWeight.Medium) }
        if (l.isEmpty()) T("Nie masz jeszcze zapisanych tablic.", color = k.muted)
        if (fo == null) foldery.forEach { x -> Row(Modifier.fillMaxWidth().dotyk { f = x }.padding(4.dp, 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ikona("folder", 19.dp, k.muted); T(x, Modifier.weight(1f), w = FontWeight.Medium); T("${l.count { it.second.folder == x }}", color = k.muted); Ikona("prawo", 13.dp, k.muted) }; Kreska() }
        val tu = l.filter { it.second.folder == (fo ?: "") }; val ids = tu.map { it.first }; var kol by remember(ids) { mutableStateOf(ids) }; var bierze by remember { mutableStateOf<String?>(null) }; val dy = remember { mutableFloatStateOf(0f) }; val h = with(LocalDensity.current) { 68.dp.toPx() }; val dr = LocalHapticFeedback.current
        kol.mapNotNull { id -> tu.firstOrNull { it.first == id } }.forEach { (id, x) -> key(id) { val on = id == e.t.id; val niesie = bierze == id
            Row(Modifier.zIndex(if (niesie) 1f else 0f).graphicsLayer { translationY = if (niesie) dy.floatValue else 0f }.fillMaxWidth().height(68.dp).background(if (niesie || on) k.panel else k.bg).dotyk { e.otworz(id, x) }
                .pointerInput(id, ids) { detectDragGesturesAfterLongPress({ bierze = id; dy.floatValue = 0f; dr.performHapticFeedback(HapticFeedbackType.LongPress) }, { bierze = null; if (kol != ids) e.ustaw(kol) }, { bierze = null; kol = ids }) { c, d -> c.consume(); dy.floatValue += d.y; val i = kol.indexOf(id); if (dy.floatValue > h / 2 && i < kol.size - 1) { kol = kol.toMutableList().apply { removeAt(i); add(i + 1, id) }; dy.floatValue -= h } else if (dy.floatValue < -h / 2 && i > 0) { kol = kol.toMutableList().apply { removeAt(i); add(i - 1, id) }; dy.floatValue += h } } }
                .padding(start = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) { Miniatura(x); T(if (fo != null) x.top.trim().ifEmpty { x.tytul } else x.tytul, size = 13.5.sp, max = 1) }; Przycisk("usun", "Usuń", ic = 19.dp) { usun = id to x } }; Kreska() } } }
    usun?.let { (id, x) -> Okno({ usun = null }) { T("Usunąć tablicę?", size = 17.sp, w = FontWeight.Bold); T(x.tytul); Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { PrzyciskT("Anuluj", glowny = false) { usun = null }; PrzyciskT("Usuń") { usun = null; e.usun(id) } } } } }

@Composable
private fun Miniatura(t: Tablica) { val g by produceState<IntArray?>(null, t) { value = withContext(Dispatchers.Default) { if (t.mode == "flap") Diody.krazki(t).first.let { b -> IntArray(b.size) { if (b[it]) 0xFFF2E22A.toInt() else 0 } } else Diody.obraz(t).siatka } }; Diodowa(g, Diody.W, Diody.H, t.tytul, Modifier.widthIn(max = 260.dp).fillMaxWidth(), false) }

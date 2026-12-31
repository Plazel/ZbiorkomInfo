package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Przytrzymanie wiersza listy: [pokaz] dostaje kurs spod palca, a po puszczeniu – null. Gest jest na całej liście, a nie na wierszu, bo lista odświeża się w trakcie
 * przytrzymania. Przytrzymany palec nie przewija listy.
 */
@Composable
fun Modifier.przytrzymaj(kurs: (Offset) -> Run?, pokaz: (Run?) -> Unit): Modifier { val dr = LocalHapticFeedback.current; val ktory by rememberUpdatedState(kurs); val f by rememberUpdatedState(pokaz)
    return pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(false); val p = awaitLongPressOrCancellation(d.id) ?: return@awaitEachGesture; val run = ktory(p.position) ?: return@awaitEachGesture; dr.performHapticFeedback(HapticFeedbackType.LongPress); f(run)
        try { do { val e = awaitPointerEvent(PointerEventPass.Initial); e.changes.forEach { it.consume() } } while (e.changes.any { it.pressed }) } finally { f(null) } } } }

/** Numer wiersza listy pod palcem; odstęp nad pierwszym wierszem (contentPadding) nie wchodzi do położeń wierszy. */
fun LazyListState.wiersz(p: Offset): Int? { val y = p.y + layoutInfo.viewportStartOffset; return layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }?.index }

/** Środek wiersza listy pod palcem, w pionie, względem góry listy. */
fun LazyListState.srodekWiersza(p: Offset): Float? { val y = p.y + layoutInfo.viewportStartOffset; return layoutInfo.visibleItemsInfo.firstOrNull { y >= it.offset && y < it.offset + it.size }?.let { it.offset - layoutInfo.viewportStartOffset + it.size / 2f } }

/** Kurs przytrzymany na tablicy odjazdów; [srodek] – środek jego wiersza na ekranie (nieokreślony – podgląd otwarty czytnikiem ekranu). */
class Podgladany(val run: Run, val srodek: Offset)
/** podgląd z czytnika ekranu: drugi raz albo cofnięcie zamyka */
fun Stan.podejrzyj(r: Run) { podglad = if (podglad?.run?.key == r.key) null else Podgladany(r, Offset.Unspecified) }

/** Przytrzymanie odjazdu na tablicy: podgląd kursu do puszczenia palca, jak na liście przesiadek w mSIP. [kurs] – odjazd w danym miejscu tablicy, [srodek] – środek jego wiersza w pionie. */
@Composable
fun Modifier.podgladTablicy(s: Stan, srodek: (Offset) -> Float?, kurs: (Offset) -> Run?): Modifier { val gdzie = remember { arrayOfNulls<LayoutCoordinates>(1) }; val sr = remember { arrayOf(Offset.Unspecified) }; val wiersz by rememberUpdatedState(srodek)
    return onGloballyPositioned { gdzie[0] = it }.przytrzymaj({ p -> kurs(p)?.also { sr[0] = gdzie[0]?.takeIf { it.isAttached }?.let { g -> g.localToRoot(Offset(g.size.width / 2f, wiersz(p) ?: p.y)) } ?: Offset.Unspecified } }) { s.podglad = it?.let { r -> Podgladany(r, sr[0]) } } }

/** Podgląd nad całym ekranem, w miejscu przytrzymanego odjazdu: środek okienka na środku wiersza (wymaganie użytkownika), a przy brzegu ekranu – odsunięty tylko tyle, żeby zmieścił się w całości. */
@Composable
fun PodgladNadTablica(s: Stan) { val x = s.podglad ?: return; val m = s.miasto ?: return; val zamknij = { s.podglad = null }; androidx.activity.compose.BackHandler(onBack = zamknij)
    Spacer(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .42f)).dotyk("Zamknij", tlo = Color.Transparent, onClick = zamknij))
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)) { val h = maxHeight
        PodgladKursu(s, m, x.run, h, Modifier.layout { co, w -> val p = co.measure(w.copy(minWidth = 0, minHeight = 0)); layout(w.maxWidth, w.maxHeight) { val o = coordinates?.positionInRoot() ?: Offset.Zero; val wx = w.maxWidth - p.width; val wy = w.maxHeight - p.height
            if (x.srodek.isSpecified) p.place((x.srodek.x - o.x - p.width / 2f).roundToInt().coerceIn(0, maxOf(0, wx)), (x.srodek.y - o.y - p.height / 2f).roundToInt().coerceIn(0, maxOf(0, wy))) else p.place(wx / 2, wy / 2) } }) } }

/** Mały podgląd kursu: gdzie jest teraz pojazd, obecny (albo najbliższy) przystanek i dwa następne. [h] – najwięcej miejsca. */
@Composable
fun PodgladKursu(s: Stan, m: Miasto, run: Run, h: Dp, modifier: Modifier = Modifier) { val k = Zi.k; val j = remember(run) { Jazda.z(run, m.tt) }; var t by remember(run) { mutableStateOf<Live.Track?>(null) }
    CoCzas(5000, m, run) { withContext(Dispatchers.IO) { runCatching { m.live.track(run, t?.veh?.id, if (m.live.vehiclesLive) m.live.vehicles() else null) }.getOrNull() }?.let { t = it } }
    val x = t; val (hd, stoi) = x?.miejsce(j.st) ?: (0 to false); val hR = 38.dp; val hN = 58.dp; val hP = hR * 3 + 12.dp; val hM = (h - hN - hP).coerceAtMost(190.dp)
    Column(modifier.widthIn(max = 440.dp).fillMaxWidth().rog(Rog.okno).background(k.bg).ramka(k.line, r = Rog.okno).semantics { paneTitle = "Podgląd kursu"; liveRegion = LiveRegionMode.Polite }) {
        Row(Modifier.fillMaxWidth().heightIn(min = hN).padding(14.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Znak(j.r, m.pal, 36.dp, stale = j.r.n.length <= 4)
            Column(Modifier.weight(1f)) { T(j.head, size = 16.sp, w = FontWeight.Bold, max = 1, lh = 1.25f); val d = x?.delay
                val op = when { x == null -> null; d == null -> if (x.live) null else "według rozkładu"; abs(d) < 60 -> "na czas"; d > 0 -> "${d / 60} min opóźnienia"; else -> "${-d / 60} min przed czasem" }
                listOfNotNull(op, x?.veh?.label?.takeIf { it.isNotEmpty() }?.let { "pojazd $it" }).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { T(it, size = 13.sp, color = k.muted, max = 1, lh = 1.25f) } } }
        if (hM >= 70.dp) MapkaKursu(m, j, x, hd, Modifier.fillMaxWidth().height(hM))
        Box(Modifier.fillMaxWidth().height(hP).padding(vertical = 6.dp), Alignment.Center) { if (x == null) Kolko() else Column(Modifier.fillMaxSize()) { for (i in hd..minOf(j.last, hd + 2)) { val ten = i == hd
            Row(Modifier.fillMaxWidth().height(hR).drawBehind { val cx = 32.dp.toPx(); val cy = size.height / 2; val w = 4.dp.toPx(); val g = if (ten) cy else -1f; val dol = if (i == j.last) cy else size.height + 1; if (g < dol) drawLine(k.fg, Offset(cx, g), Offset(cx, dol), w); val r = (if (ten) 7 else 5).dp.toPx(); drawCircle(if (ten && stoi) k.fg else k.bg, r, Offset(cx, cy)); drawCircle(k.fg, r, Offset(cx, cy), style = Stroke(2.5.dp.toPx())) }.padding(start = 62.dp, end = 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                T(j.st[i].name, Modifier.weight(1f), if (ten) 16.sp else 15.sp, if (ten) FontWeight.Bold else FontWeight.Normal, max = 1); T(BoardTime.clock(x.times[i]), size = 15.sp, w = if (ten) FontWeight.Bold else FontWeight.Medium, color = if (ten) k.fg else k.muted, max = 1) } } } } } }

/** Mapka podglądu: trasa, trzy najbliższe przystanki i pojazd – znak jak na dużej mapie. Podkład rysowany raz, dopóki pojazd nie zbliży się do brzegu. */
@Composable
private fun MapkaKursu(m: Miasto, j: Jazda, t: Live.Track?, hd: Int, modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds().background(if (Zi.k.dark) Color(0xFF0C0C0C) else Color(0xFFF2F3F0)).semantics { contentDescription = "Położenie pojazdu na mapie" }) { val k = Zi.k; val c = LocalContext.current; val dn = LocalDensity.current.density; val w = maxWidth.value; val h = maxHeight.value; val run = j.run ?: return@BoxWithConstraints
    val trasa by produceState<Course?>(null, m, run) { value = withContext(Dispatchers.Default) { runCatching { Course.of(run, m.ix, m.przebiegi(run.r.id)) }.getOrNull() }; withContext(Dispatchers.IO) { runCatching { m.mapa; Course.of(run, m.ix, m.przebiegi(run.r.id)) }.getOrNull() }?.let { value = it } }
    var g by remember(run, w, h, k.dark) { mutableStateOf<Migawka?>(null) }; var obraz by remember(run, w, h, k.dark) { mutableStateOf<Migawka?>(null) }; val v = t?.takeIf { it.lat != 0.0 }; val pkt = remember(hd, j) { (hd..minOf(j.last, hd + 2)).map { j.st[it] }.filter { it.lat != 0.0 } }
    if (v != null) { val o = g; if (o == null || pozaKadrem(o, v.lat, v.lon)) SideEffect { g = kadrKursu(v.lat, v.lon, pkt, w, h, k.dark) } }
    LaunchedEffect(g) { val o = g ?: return@LaunchedEffect; var ile = 0; while (true) { val b = podklad(c, k.dark, o, dn, listOf(floatArrayOf(w / 2 - 20, h / 2 - 20, w / 2 + 20, h / 2 + 20))); if (b != null) { obraz = Migawka(b.b, o.lat, o.lon, o.z, o.w, o.h, o.dark); if (b.caly) break }; delay(minOf(10000L, 1500L * ++ile)) } }
    val kol = kolorHex(kolorNaMapie(j.r, m.pal)); val ob = remember(dn) { Obrazki(c, dn) }; val znak = remember(j.r, kol) { ob.pojazd(j.r.n, kol.toArgb(), if (j.r.f || j.r.t == "rail") kolorHex(m.pal.text(j.r)).toArgb() else -1) }; val strz = remember(kol) { ob.strzalka(kol.toArgb()) }; val f = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Spacer(Modifier.fillMaxSize().drawBehind { val o = g ?: return@drawBehind; val q = drawContext.canvas.nativeCanvas; /* poprzedni obraz zostaje na swoim miejscu, aż będzie gotowy nowy */ obraz?.let { b -> val e = 2.0.pow(o.z - b.z).toFloat() * dn; val x = o.x(b.lon) * dn; val y = o.y(b.lat) * dn; q.drawBitmap(b.b!!, null, android.graphics.RectF(x - b.w / 2 * e, y - b.h / 2 * e, x + b.w / 2 * e, y + b.h / 2 * e), f) }
        fun p(la: Double, lo: Double) = Offset(o.x(lo) * dn, o.y(la) * dn)
        trasa?.let { z -> val s = Path(); var ost: Offset? = null; var rys = false; for (i in z.lat.indices) { val a = p(z.lat[i], z.lon[i]); val b = ost; if (b != null && maxOf(a.x, b.x) > -40 && minOf(a.x, b.x) < size.width + 40 && maxOf(a.y, b.y) > -40 && minOf(a.y, b.y) < size.height + 40) { if (!rys) s.moveTo(b.x, b.y); s.lineTo(a.x, a.y); rys = true } else rys = false; ost = a }
            drawPath(s, if (k.dark) Color.Black.copy(alpha = .6f) else Color.White.copy(alpha = .9f), style = Stroke(7.5f * dn, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(s, kol, style = Stroke(4.5f * dn, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
        pkt.forEach { a -> val x = p(a.lat, a.lon); drawCircle(Color.White, 5f * dn, x); drawCircle(Color(0xFF14171A), 5f * dn, x, style = Stroke(2.2f * dn)) }
        if (v != null) { val x = p(v.lat, v.lon); v.bearing?.let { b -> withTransform({ rotate(b.toFloat(), x) }) { q.drawBitmap(strz, x.x - strz.width / 2f, x.y - strz.height / 2f, f) } }; q.drawBitmap(znak, x.x - znak.width / 2f, x.y - znak.height / 2f, f) } })
    if (g == null) Box(Modifier.fillMaxSize(), Alignment.Center) { if (v == null && t != null) Ikona("info", 30.dp, k.muted) }
    ZrodlaMapy(0.dp) }

/** Kadr z pojazdem i najbliższymi przystankami; gdy są daleko (pociąg, linia pozamiejska) – sama okolica pojazdu. */
internal fun kadrKursu(la: Double, lo: Double, l: List<Stop>, w: Float, h: Float, dark: Boolean): Migawka { val min = 13.2; val max = 15.6
    for (n in l.size downTo 1) { val g = kadr(l.take(n).map { it.lat to it.lon } + (la to lo), w, h, dark, 34f, 24f, max); if (g.z >= min) return g }
    return Migawka(null, la, lo, min, w, h, dark) }
/** Pojazd przy brzegu – czas na nowy kadr. Zapas musi być mniejszy niż wolny brzeg w [kadrKursu]: inaczej nowy kadr od razu znów jest za ciasny, wyznacza się w kółko i co chwilę przerywa pobieranie podkładu. */
internal fun pozaKadrem(g: Migawka, la: Double, lo: Double) = g.x(lo) !in ZAPAS..g.w - ZAPAS || g.y(la) !in ZAPAS..g.h - ZAPAS
private const val ZAPAS = 12f

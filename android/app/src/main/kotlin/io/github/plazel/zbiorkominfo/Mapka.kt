package io.github.plazel.zbiorkominfo

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.pow

/** Słupek na mapce okolicy: [nr] – numer, [rodzaje] – pojazdy, które na nim stają. */
class SlupekMapy(val st: StopSel, val id: String, val lat: Double, val lon: Double, val rodzaje: List<String>, val nr: String?)
/** Kadr mapki: środek, powiększenie, wielkość w dp; [b] – gotowy obraz podkładu tego kadru. */
class Migawka(val b: Bitmap?, val lat: Double, val lon: Double, val z: Double, val w: Float, val h: Float, val dark: Boolean) {
    private val swiat = 512 * 2.0.pow(z); private val x0 = Kafelek.mx(lon); private val y0 = Kafelek.my(lat)
    fun x(lo: Double) = ((Kafelek.mx(lo) - x0) * swiat).toFloat() + w / 2; fun y(la: Double) = ((Kafelek.my(la) - y0) * swiat).toFloat() + h / 2
    fun ten(o: Migawka) = w == o.w && h == o.h && dark == o.dark && Math.abs(z - o.z) < .01 && distM(lat, lon, o.lat, o.lon) < 8 * 40075016.7 * cos(lat * PI / 180) / swiat }

/** promień okolicy pokazywanej na mapce Home (wymaganie użytkownika) */ const val PROMIEN = 500

/** Okolica: położenie i najbliższe przystanki. Zostaje w pamięci, więc powrót na Home niczego nie szuka od nowa. */
class Okolica { private var kod: String? = null; var p by mutableStateOf<Polozenie?>(null); /** przystanki od najbliższego, z odległością; null – jeszcze nieznane */ var l by mutableStateOf<List<Pair<StopSel, Int>>?>(null); var slupki by mutableStateOf<List<SlupekMapy>>(emptyList())
    /** zespół dotknięty na mapce – zamiast najbliższego */ var wybrany by mutableStateOf<StopSel?>(null); /** słupek dotknięty w przybliżeniu – tylko jego odjazdy */ var nr by mutableStateOf<String?>(null); /** mapka przybliżona do tego zespołu */ var blisko by mutableStateOf<StopSel?>(null)
    var inne by mutableStateOf<String?>(null); var blad by mutableStateOf<String?>(null); /** podkład okolicy i przybliżonego zespołu */ var mig by mutableStateOf<Migawka?>(null); var migB by mutableStateOf<Migawka?>(null)
    fun dla(k: String) { if (kod != k) { kod = k; l = null; slupki = emptyList(); wybrany = null; nr = null; blisko = null; inne = null; p = null; mig = null; migB = null; blad = null } }
    fun najblizszy() { wybrany = null; nr = null; blisko = null }
    fun przybliz(st: StopSel) { nr = null; wybrany = st.takeIf { it != l?.firstOrNull()?.first }; blisko = st }
    fun rodzaje(st: StopSel) = slupki.filter { it.st.name == st.name && it.st.town == st.town }.flatMap { it.rodzaje }.distinct()
    /** zespoły w promieniu [PROMIEN] m; gdy w tej odległości nie ma żadnego – najbliższy */
    val zespoly: List<Pair<StopSel, List<SlupekMapy>>> get() { val w = slupki.groupBy { it.st }; return l.orEmpty().let { x -> x.filter { it.second <= PROMIEN }.ifEmpty { x.take(1) } }.mapNotNull { (st, _) -> w[st]?.let { st to it } } }
    suspend fun ustaw(m: Miasto, q: Polozenie) { val o = p; if (o != null && l != null && distM(o.lat, o.lon, q.lat, q.lon) < 25) { if (q.dokl < o.dokl) p = q; return }
        val n = withContext(Dispatchers.Default) { m.search.near(q.lat, q.lon, 3000.0, 40) }; val s = withContext(Dispatchers.Default) { slupki(m, n) }
        val gdzie = if (n.isEmpty() && q.dokl < 1500) withContext(Dispatchers.IO) { m.z.file("miasta.json")?.let { b -> runCatching { Search.cityAt(b, q.lat, q.lon) }.getOrNull() }?.takeIf { it.second < 3000 && it.first != m.kod }?.first } else null
        if (kod != m.kod) return; p = q; l = n; slupki = s; inne = gdzie; blad = null }
    /** po wczytaniu przebiegów linii rodzaj każdego słupka jest znany dokładnie (tramwaj i autobus pod jedną nazwą) */
    suspend fun dokladnie(m: Miasto) { withContext(Dispatchers.IO) { m.mapa }; val n = l ?: return; val s = withContext(Dispatchers.Default) { slupki(m, n) }; if (kod == m.kod && l === n) slupki = s }
    private fun slupki(m: Miasto, n: List<Pair<StopSel, Int>>) = n.flatMap { (st, _) -> m.bo.stopsNamed(st.name).filter { m.bo.accepts(st, it) && it.lat != 0.0 }.distinctBy { it.lat to it.lon }.map { SlupekMapy(st, it.id, it.lat, it.lon, m.rodzajeSlupka(it), it.pole?.ifEmpty { null }) } } }

/** Znak na mapce: zespół (po jednym symbolu na rodzaj pojazdu, obok siebie) albo – w przybliżeniu – pojedynczy słupek z nazwą i numerem; [dwa] – numer w drugim wierszu. [dx], [dy] – odsunięcie od sąsiednich znaków, [nx], [ny] – napis względem środka znaku; wszystko w dp. */
class ZnakMapki(val st: StopSel, val s: SlupekMapy?, val lat: Double, val lon: Double, val rodzaje: List<String>, val napis: String?, /** numer słupka po nazwie, poprzedzony znakiem słupka */ val nr: String? = null, var dx: Float = 0f, var dy: Float = 0f, var nx: Float? = null, var ny: Float = 0f, var dwa: Boolean = false) { val w get() = BOK + (rodzaje.size - 1) * KROK }
class WarstwaMapki(val g: Migawka, val znaki: List<ZnakMapki>) { fun srodek(z: ZnakMapki, k: Migawka = g) = Offset(k.x(z.lon) + z.dx, k.y(z.lat) + z.dy) }
/** znak słupka przed numerem: odstęp od nazwy, szerokość, odstęp od numeru */ private const val SL_O = 5f; private const val SL_W = 7.4f; private const val SL_N = 3f; private const val WIERSZ = 14.5f
private const val BOK = 20f; private const val KROK = 18.8f

/** kadr mieszczący punkty: [bok], [pion] – wolny brzeg w dp */
private fun kadr(l: List<Pair<Double, Double>>, w: Float, h: Float, dark: Boolean, bok: Float, pion: Float, max: Double): Migawka { val a = l.minOf { it.first }; val b = l.maxOf { it.first }; val c = l.minOf { it.second }; val d = l.maxOf { it.second }
    val zx = log2((w - 2 * bok).coerceAtLeast(40f) / 512 / (Kafelek.mx(d) - Kafelek.mx(c)).coerceAtLeast(1e-9)); val zy = log2((h - 2 * pion).coerceAtLeast(40f) / 512 / (Kafelek.my(a) - Kafelek.my(b)).coerceAtLeast(1e-9)); return Migawka(null, (a + b) / 2, (c + d) / 2, minOf(zx, zy, max), w, h, dark) }

/** Okolica (blisko = null): jeden znak na zespół. Przybliżenie: wszystkie słupki zespołu i te sąsiednie, które mieszczą się w kadrze. */
fun Okolica.warstwa(blisko: StopSel?, w: Float, h: Float, dark: Boolean, mierz: (String) -> Float): WarstwaMapki? { val p = p ?: return null
    val zn: List<ZnakMapki>; val g: Migawka; val swoje = blisko?.let { b -> slupki.filter { it.st == b } }.orEmpty()
    if (swoje.isEmpty()) { zn = zespoly.map { (st, l0) -> val l = l0.filter { distM(p.lat, p.lon, it.lat, it.lon) <= PROMIEN }.ifEmpty { l0 }; ZnakMapki(st, null, l.sumOf { it.lat } / l.size, l.sumOf { it.lon } / l.size, l0.flatMap { it.rodzaje }.distinct().sortedBy { WAGA.indexOf(it) }, st.name) }; if (zn.isEmpty()) return null
        g = kadr(zn.map { it.lat to it.lon } + (p.lat to p.lon), w, h, dark, minOf(64f, w * .16f), 34f, 16.8) }
    else { g = kadr(swoje.map { it.lat to it.lon }, w, h, dark, 48f, 34f, 17.8); zn = slupki.filter { it.st == blisko || g.x(it.lon) in 12f..w - 12 && g.y(it.lat) in 12f..h - 12 }.sortedBy { if (it.st == blisko) 0 else 1 }.map { ZnakMapki(it.st, it, it.lat, it.lon, it.rodzaje, it.st.name, it.nr) } }
    val o = WarstwaMapki(g, zn); val zaj = ArrayList<RectF>()
    fun wolne(r: RectF) = zaj.none { RectF.intersects(it, r) }
    fun ramka(z: ZnakMapki, m: Float) = o.srodek(z).let { (x, y) -> RectF(x - z.w / 2 - m, y - BOK / 2 - m, x + z.w / 2 + m, y + BOK / 2 + m) }
    // znaki, które by się nakładały, odsuwane na najbliższe wolne miejsce wokół
    zn.forEach { z -> if (!wolne(ramka(z, 1f))) szukaj@ for (r in 1..14) for (k in 0 until 16) { z.dx = r * 4 * cos(k * PI / 8).toFloat(); z.dy = r * 4 * Math.sin(k * PI / 8).toFloat(); if (wolne(ramka(z, 1f))) break@szukaj }; zaj.add(ramka(z, 1f)) }
    zaj.add(RectF(w - 44, h - 44, w, h)); if (blisko != null) zaj.add(RectF(w - 48, 0f, w, 48f)); val x0 = g.x(p.lon); val y0 = g.y(p.lat); zaj.add(RectF(x0 - 9, y0 - 9, x0 + 9, y0 + 9))
    // napis: najpierw w jednym wierszu, potem nazwa nad numerem; w przybliżeniu ma go każdy słupek – gdy nigdzie nie ma wolnego miejsca, tam, gdzie najmniej zasłania
    zn.forEach { z -> z.napis ?: return@forEach; val (x, y) = o.srodek(z); val a = z.w / 2 + 7; val b = BOK / 2 + 6; class P(val dx: Float, val dy: Float, val dwa: Boolean, val r: RectF)
        val l = (if (z.nr != null) listOf(false, true) else listOf(false)).flatMap { dwa -> val (tw, th) = z.wielkosc(dwa, mierz); val miejsca = arrayListOf(a to -th / 2, -a - tw to -th / 2, -tw / 2 to b, -tw / 2 to -b - th, a to b - 6, -a - tw to b - 6, a to -b - th + 6, -a - tw to -b - th + 6)
            if (blisko != null) for (r in 1..3) { val e = 9f * r; miejsca += listOf(a to -th / 2 - e, a to -th / 2 + e, -a - tw to -th / 2 - e, -a - tw to -th / 2 + e, -tw / 2 - e * 2 to b, -tw / 2 + e * 2 to b, -tw / 2 - e * 2 to -b - th, -tw / 2 + e * 2 to -b - th) }
            miejsca.map { (dx, dy) -> P(dx, dy, dwa, RectF(x + dx - 2, y + dy - 1, x + dx + tw + 2, y + dy + th + 1)) } }
        fun wKadrze(r: RectF) = r.left > 2 && r.top > 2 && r.right < w - 2 && r.bottom < h - 2
        fun zaslania(r: RectF) = zaj.sumOf { q -> (minOf(r.right, q.right) - maxOf(r.left, q.left)).coerceAtLeast(0f).toDouble() * (minOf(r.bottom, q.bottom) - maxOf(r.top, q.top)).coerceAtLeast(0f) } + if (wKadrze(r)) 0.0 else 1e4
        (l.firstOrNull { wKadrze(it.r) && wolne(it.r) } ?: if (blisko != null && z.st == blisko) l.minByOrNull { zaslania(it.r) } else null)?.let { z.nx = it.dx; z.ny = it.dy; z.dwa = it.dwa; zaj.add(it.r) } }
    return o }
/** szerokość i wysokość napisu przy znaku */
private fun ZnakMapki.wielkosc(dwa: Boolean, mierz: (String) -> Float): Pair<Float, Float> { val n = mierz(napis ?: ""); val s = nr?.let { SL_W + SL_N + mierz(it) } ?: return n to 13f; return if (dwa) maxOf(n, s) to 13f + WIERSZ else n + SL_O + s to 13f }
/** znak słupka przystankowego przed numerem – ten sam kształt co ikona „slupek”; [p] – pędzel napisu albo jego obwódki */
private fun znakSlupka(cv: android.graphics.Canvas, p: Paint, x: Float, y: Float, dn: Float) { val r = Paint(p); val ob = p.style == Paint.Style.STROKE; r.style = Paint.Style.STROKE; r.strokeCap = Paint.Cap.ROUND; r.strokeWidth = (if (ob) 1.4f + 3.4f else 1.4f) * dn; val w = SL_W * dn
    cv.drawRoundRect(x + .7f * dn, y + .7f * dn, x + w - .7f * dn, y + 5.6f * dn, 1.2f * dn, 1.2f * dn, r); cv.drawLine(x + w / 2, y + 5.6f * dn, x + w / 2, y + 10.4f * dn, r) }
/** miejsca zajęte przez znaki i nazwy – nazwy ulic je omijają */
private fun WarstwaMapki.zajete(p: Polozenie, mierz: (String) -> Float) = znaki.flatMap { z -> val (x, y) = srodek(z); listOfNotNull(floatArrayOf(x - z.w / 2 - 2, y - 12, x + z.w / 2 + 2, y + 12), z.nx?.let { floatArrayOf(x + it - 3, y + z.ny - 2, x + it + z.wielkosc(z.dwa, mierz).first + 3, y + z.ny + z.wielkosc(z.dwa, mierz).second + 2) }) } + floatArrayOf(g.w - 44, g.h - 44, g.w, g.h) + floatArrayOf(g.x(p.lon) - 12, g.y(p.lat) - 12, g.x(p.lon) + 12, g.y(p.lat) + 12)

/** kadr między dwoma: powiększenie zmienia się równo, a punkt, do którego zbliża się mapka, idzie prosto na swoje miejsce */
private fun miedzy(a: Migawka, b: Migawka, t: Float): Migawka { if (t >= 1f) return b; val z = a.z + (b.z - a.z) * t; val dz = b.z - a.z; val u = if (Math.abs(dz) < .02) t.toDouble() else (1 - 2.0.pow(-(z - a.z))) / (1 - 2.0.pow(-dz)); return Migawka(null, a.lat + (b.lat - a.lat) * u, a.lon + (b.lon - a.lon) * u, z, b.w, b.h, b.dark) }

/** Mapka okolicy: gotowe obrazy podkładu (przewija się razem z ekranem i nie trzyma w pamięci drugiej mapy), a na nich znaki przystanków. Dotknięty zespół trafia na tablicę, a mapka przybliża się do jego słupków; dotknięty słupek – tylko jego odjazdy. Puste miejsce nic nie robi (wymaganie użytkownika). */
@Composable
fun Mapka(s: Stan, m: Miasto, modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds().background(if (Zi.k.dark) Color(0xFF1A1E23) else Color(0xFFE9ECEF))) { val q = s.okolica; val p = q.p ?: return@BoxWithConstraints; val c = LocalContext.current; val k = Zi.k; val dn = LocalDensity.current.density; val w = maxWidth.value; val h = maxHeight.value; if (w < 40 || h < 40) return@BoxWithConstraints
    val ob = remember(dn) { Obrazki(c, dn) }; val pn = remember(dn) { Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(c, R.font.roboto_500); textSize = 12f * dn } }; val mierz = { t: String -> pn.measureText(t) / dn }; val zycie = LocalLifecycleOwner.current
    val okolica = remember(q.slupki, q.l, p, w, h, k.dark) { q.warstwa(null, w, h, k.dark, mierz) } ?: return@BoxWithConstraints; val bl = q.blisko?.takeIf { b -> q.slupki.any { it.st == b } }; var ostB by remember { mutableStateOf<StopSel?>(bl) }; if (bl != null) ostB = bl
    val zblizenie = remember(q.slupki, ostB, w, h, k.dark) { ostB?.let { q.warstwa(it, w, h, k.dark, mierz) } }; val t = remember { Animatable(if (bl != null) 1f else 0f) }; var z0 by remember { mutableStateOf<Migawka?>(null) }
    LaunchedEffect(bl) { if (bl != null && t.value > .99f && z0 != null) t.snapTo(0f); t.animateTo(if (bl != null) 1f else 0f, tween(420, easing = FastOutSlowInEasing)); z0 = if (bl != null) zblizenie?.g else null }
    /** nowy obraz po zmianie wielkości, motywu albo miejsca; znaki są od razu, a bez połączenia podkład dochodzi, gdy sieć wróci */
    @Composable fun obraz(o: WarstwaMapki?, jest: Migawka?, daj: (Migawka) -> Unit) = LaunchedEffect(o?.g?.let { listOf(it.lat, it.lon, it.z, it.w, it.h, it.dark) }) { if (o != null) zycie.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { if (jest?.b != null && jest.ten(o.g)) return@repeatOnLifecycle
        while (true) { val b = podklad(c, k.dark, o.g, dn, o.zajete(p, mierz)); if (b != null) { val g = o.g; daj(Migawka(b, g.lat, g.lon, g.z, w, h, k.dark)); break }; kotlinx.coroutines.delay(20000) } } }
    obraz(okolica, q.mig) { q.mig = it }; obraz(zblizenie, q.migB) { q.migB = it }
    val st = q.wybrany ?: q.l?.firstOrNull()?.first
    Spacer(Modifier.fillMaxSize().semantics { contentDescription = "Mapa okolicy"; customActions = okolica.znaki.map { z -> CustomAccessibilityAction("Przybliż: ${z.st.name}") { q.przybliz(z.st); true } } }
        .pointerInput(okolica, zblizenie, bl) { detectTapGestures { a -> val o = (if (bl != null) zblizenie else okolica) ?: return@detectTapGestures; val x = o.znaki.map { z -> val (x, y) = o.srodek(z); z to maxOf(Math.abs(a.x / dn - x) - z.w / 2, Math.abs(a.y / dn - y) - BOK / 2) }.minByOrNull { it.second }?.takeIf { it.second < 14 }?.first ?: return@detectTapGestures
            if (bl == null || x.st != bl) q.przybliz(x.st) else x.s?.nr?.let { q.nr = if (q.nr == it) null else it } } }
        .drawWithCache { val napis = Paint(pn).apply { color = k.fg.toArgb() }; val obwodka = Paint(pn).apply { style = Paint.Style.STROKE; strokeWidth = 3.4f * dn; strokeJoin = Paint.Join.ROUND; color = k.bg.toArgb() }; val f = Paint(Paint.FILTER_BITMAP_FLAG); val r = Paint()
            onDrawBehind { val cv = drawContext.canvas.nativeCanvas; val u = t.value; val kam = zblizenie?.let { miedzy(okolica.g, it.g, u) } ?: okolica.g
                fun podloz(g: Migawka?, a: Float) { val b = g?.b ?: return; if (a <= 0f || g.dark != k.dark) return; val e = 2.0.pow(kam.z - g.z).toFloat() * dn; val x = kam.x(g.lon) * dn; val y = kam.y(g.lat) * dn; f.alpha = (a * 255).toInt(); cv.drawBitmap(b, null, RectF(x - g.w / 2 * e, y - g.h / 2 * e, x + g.w / 2 * e, y + g.h / 2 * e), f) }
                podloz(q.mig, 1f); if (zblizenie != null) podloz(q.migB?.takeIf { it.ten(zblizenie.g) }, ((u - .25f) / .75f).coerceIn(0f, 1f))
                fun warstwa(o: WarstwaMapki, a: Float) { if (a <= 0.02f) return; val al = (a * 255).toInt(); val l = o.znaki.sortedBy { if (it.st == st) 1 else 0 }
                    l.forEach { z -> val (x, y) = o.srodek(z, kam); if (z.st == st && (z.s == null || q.nr != null && z.s.nr == q.nr)) listOf(4.2f to k.fg, 3f to k.mark).forEach { (m0, kol) -> r.color = kol.toArgb(); r.alpha = al; cv.drawRoundRect((x - z.w / 2 - m0) * dn, (y - BOK / 2 - m0) * dn, (x + z.w / 2 + m0) * dn, (y + BOK / 2 + m0) * dn, (Obrazki.ROG * BOK + m0) * dn, (Obrazki.ROG * BOK + m0) * dn, r) }
                        f.alpha = al; z.rodzaje.forEachIndexed { i, n -> cv.drawBitmap(ob.przystanek(n, BOK), (x - z.w / 2 + i * KROK) * dn, (y - BOK / 2) * dn, f) } }
                    listOf(obwodka, napis).forEach { pp -> pp.alpha = al; l.forEach { z -> z.nx?.let { nx -> val (x, y) = o.srodek(z, kam); val x1 = x + nx; val y1 = y + z.ny + 11f; cv.drawText(z.napis!!, x1 * dn, y1 * dn, pp); if (z.nr != null) { val x2 = if (z.dwa) x1 else x1 + mierz(z.napis) + SL_O; val y2 = if (z.dwa) y1 + WIERSZ else y1; cv.drawText(z.nr, (x2 + SL_W + SL_N) * dn, y2 * dn, pp); znakSlupka(cv, pp, x2 * dn, (y2 - 10.4f) * dn, dn) } } } } }
                warstwa(okolica, 1 - u * 2); zblizenie?.let { warstwa(it, u * 2 - 1) }
                val x0 = kam.x(p.lon) * dn; val y0 = kam.y(p.lat) * dn; drawCircle(Color(0xFF1A73E8).copy(alpha = .16f), (p.dokl.coerceAtMost(400f) / (40075016.7 * cos(p.lat * PI / 180) / (512 * 2.0.pow(kam.z)))).toFloat().coerceAtLeast(12f) * dn, Offset(x0, y0)); drawCircle(Color.White, 8 * dn, Offset(x0, y0)); drawCircle(Color(0xFF1A73E8), 5.8f * dn, Offset(x0, y0)) } })
    if (bl != null) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).rog().background(k.bg)) { Przycisk("calosc", "Pokaż okolicę", size = 38.dp, ic = 19.dp) { q.blisko = null; q.nr = null } }
    BackHandler(bl != null) { q.blisko = null; q.nr = null }
    ZrodlaMapy(0.dp) }

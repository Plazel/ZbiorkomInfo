package io.github.plazel.zbiorkominfo

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log2
import kotlin.math.pow

/** Gdzie jest pojazd: położenie, kierunek jazdy i droga od początku kursu; [gps] – z odbiornika, inaczej z rozkładu. */
private class MiejsceMk(val lat: Double, val lon: Double, val kat: Float, val s: Double, val gps: Boolean, val dokl: Float)

/** Położenie z GPS, dociągnięte do trasy, gdy pojazd jest na niej (do 40 m), a bez GPS – z rozkładu między ostatnim a następnym przystankiem. */
private fun miejsce(b: Bieg, c: Course, fix: Polozenie?, teraz: Double): MiejsceMk { val st = c.stops
    fun trasa(s: Double) = c.atS(s).let { a -> val n = c.atS(s + 25); Triple(a[0], a[1], (if (distM(a[0], a[1], n[0], n[1]) > 5) Course.brg(a[0], a[1], n[0], n[1]) else a[2]).toFloat()) }
    if (fix != null) { val od = st?.let { it[maxOf(0, b.k - 1)] - 200 } ?: -1.0; val do_ = st?.let { it[minOf(b.last, b.j + 2)] + 200 } ?: 1e18; val z = c.snap(fix.lat, fix.lon, od, do_) ?: c.snap(fix.lat, fix.lon)
        if (z != null) { val (la, lo, kt) = trasa(z[3]); return if (distM(la, lo, fix.lat, fix.lon) <= maxOf(40f, minOf(fix.dokl, 80f))) MiejsceMk(la, lo, kt, z[3], true, fix.dokl) else MiejsceMk(fix.lat, fix.lon, fix.kier ?: kt, z[3], true, fix.dokl) }
        return MiejsceMk(fix.lat, fix.lon, fix.kier ?: 0f, st?.get(b.k) ?: 0.0, true, fix.dokl) }
    val k = b.k; val f = if (b.stoi || k >= b.last) 0.0 else ((teraz - b.t(k)) / (b.t(k + 1) - b.t(k)).coerceAtLeast(.3)).coerceIn(0.03, .97)
    if (st == null) { val a = b.st[k]; val n = b.st[minOf(k + 1, b.last)]; return MiejsceMk(a.lat + (n.lat - a.lat) * f, a.lon + (n.lon - a.lon) * f, Course.brg(a.lat, a.lon, n.lat, n.lon).toFloat(), 0.0, false, 0f) }
    val s = if (f > 0) st[k] + (st[k + 1] - st[k]) * f else st[k]; val (la, lo, kt) = trasa(s); return MiejsceMk(la, lo, kt, s, false, 0f) }

/** Kawałek trasy wokół pojazdu: podkład ([g], obrócony z nazwami do kierunku [kat]) i gotowe do narysowania linie; wszystko względem środka [g], w pikselach. */
private class KadrMk(val g: Migawka, val kat: Float, c: Course, b: Bieg, val dn: Float) {
    private val bok = g.w * dn / 2; fun x(lo: Double) = (g.x(lo) - g.w / 2) * dn; fun y(la: Double) = (g.y(la) - g.h / 2) * dn
    private val px = FloatArray(c.lat.size) { x(c.lon[it]) }; private val py = FloatArray(c.lat.size) { y(c.lat[it]) }; private val cum = c.cum
    private fun widac(i: Int) = minOf(px[i - 1], px[i]) < bok && maxOf(px[i - 1], px[i]) > -bok && minOf(py[i - 1], py[i]) < bok && maxOf(py[i - 1], py[i]) > -bok
    private fun sciezka(do_: Int) = Path().apply { var ost = -1; for (i in 1..do_) if (widac(i)) { if (ost != i - 1) moveTo(px[i - 1], py[i - 1]); lineTo(px[i], py[i]); ost = i } }
    val trasa = sciezka(px.size - 1); private var nr = -1; private var za = Path()
    /** przejechana część – do punktu [x], [y] w odległości [s] od początku */ fun przejechane(s: Double, x: Float, y: Float): Path { val i = cum.binarySearch(s).let { if (it < 0) -it - 2 else it }.coerceIn(0, cum.size - 1); if (i != nr) { nr = i; za = sciezka(i) }; return Path().apply { addPath(za); if (hypot(px[i] - x, py[i] - y) < bok) { moveTo(px[i], py[i]); lineTo(x, y) } } }
    val przystanki = b.st.mapIndexedNotNull { i, z -> val (la, lo) = c.stops?.let { c.atS(it[i]) }?.let { it[0] to it[1] } ?: (z.lat to z.lon); val x = x(lo); val y = y(la); if (abs(x) < bok && abs(y) < bok) i to Offset(x, y) else null }
    /** nazwy ulic omijają trasę i przystanki */ fun zajete(): List<FloatArray> { val o = ArrayList<FloatArray>(); val p = g.w / 2; for (i in 1 until px.size) if (widac(i)) { val dl = hypot(px[i] - px[i - 1], py[i] - py[i - 1]) / dn; val n = (dl / 9).toInt() + 1; if (n < 400) for (j in 0..n) { val x = (px[i - 1] + (px[i] - px[i - 1]) * j / n) / dn; val y = (py[i - 1] + (py[i] - py[i - 1]) * j / n) / dn; if (abs(x) < p && abs(y) < p) o += floatArrayOf(x + p - 5, y + p - 5, x + p + 5, y + p + 5) } }; return o } }

/** Mapka kierowcy: kierunek jazdy zawsze u góry, pojazd w dolnej części, przed nim ok. 300 m trasy. Podkład to gotowy obraz okolicy (bez drugiej dużej mapy), rysowany od nowa, gdy pojazd zbliża się do jego brzegu. */
@Composable
fun MapkaMk(m: Miasto, q: Komputer, b: Bieg, teraz: Double, modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds().background(if (Zi.k.dark) Color(0xFF0C0C0C) else Color(0xFFF2F3F0)).semantics { contentDescription = "Mapa trasy" }) { val k = Zi.k; val c = LocalContext.current; val dn = LocalDensity.current.density; val w = maxWidth.value; val h = maxHeight.value; if (w < 40 || h < 40) return@BoxWithConstraints
    val kursy by produceState<Pair<List<String>, Course>?>(null, m, b.ids) { val ids = b.ids; if (b.run != null) value = ids to withContext(Dispatchers.Default) { b.przebieg(m.ix, null) }; val x = withContext(Dispatchers.IO) { runCatching { m.mapa }.getOrNull() }; value = ids to withContext(Dispatchers.Default) { b.przebieg(m.ix, x) } }
    val c0 = kursy?.takeIf { it.first === b.ids }?.second; val y0 = h * .66f; val z = remember(m, w, h) { log2(40075016.7 * cos(b.st[0].lat * PI / 180) / (512 * 300 / maxOf(w / 2, y0))) }; val bok = 2 * (hypot(w / 2, y0) + 130); val d = minOf(dn, 2000 / bok)
    val cel = c0?.let { miejsce(b, it, q.fix?.takeIf { q.gpsOk() }, teraz) }; val od = remember { DoubleArray(4) }; var jest by remember { mutableStateOf(false) }; val t = remember { Animatable(1f) }; val kat = remember { Animatable(0f) }; var kadr by remember(c0, z, k.dark) { mutableStateOf<KadrMk?>(null) }; var obraz by remember(z, k.dark) { mutableStateOf<Migawka?>(null) }; val ruch = rememberCoroutineScope()
    fun la() = od[0] + (od[2] - od[0]) * t.value
    fun lo() = od[1] + (od[3] - od[1]) * t.value
    // ruch jest równy: do następnego odczytu (co sekundę) pojazd dojeżdża w sekundę, a obrót dogania zakręt
    LaunchedEffect(cel?.lat, cel?.lon) { val x = cel ?: return@LaunchedEffect; val a = la(); val o = lo(); val skok = !jest || distM(a, o, x.lat, x.lon) > 400; od[0] = if (skok) x.lat else a; od[1] = if (skok) x.lon else o; od[2] = x.lat; od[3] = x.lon; jest = true; t.snapTo(0f); if (skok) t.snapTo(1f) else t.animateTo(1f, tween(1000, easing = LinearEasing)) }
    LaunchedEffect(cel?.kat) { val x = cel ?: return@LaunchedEffect; val r = Math.IEEEremainder((x.kat - kat.targetValue).toDouble(), 360.0).toFloat(); if (kadr == null) kat.snapTo(x.kat) else if (abs(r) > .5f) ruch.launch { kat.animateTo(kat.targetValue + r, tween(600, easing = FastOutSlowInEasing)) } }
    if (cel != null && c0 != null) { val o = kadr; val daleko = o == null || hypot(o.x(cel.lon), o.y(cel.lat)) > 85 * dn || abs(Math.IEEEremainder((o.kat - cel.kat).toDouble(), 360.0)) > 100; if (daleko) SideEffect { kadr = KadrMk(Migawka(null, cel.lat, cel.lon, z, bok, bok, k.dark), cel.kat, c0, b, dn) } }
    LaunchedEffect(kadr) { val o = kadr ?: return@LaunchedEffect; val g = o.g; while (true) { val x = podklad(c, k.dark, g, d, o.zajete(), o.kat); if (x != null) { obraz = Migawka(x.b, g.lat, g.lon, g.z, g.w, g.h, g.dark); if (x.caly) break }; delay(20000) } }
    val f = remember { android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG) }
    Spacer(Modifier.fillMaxSize().drawBehind { val o = kadr ?: return@drawBehind; val x = cel ?: return@drawBehind; if (!jest) return@drawBehind; val lat = la(); val lon = lo(); val px = o.x(lon); val py = o.y(lat); val sr = Offset(w / 2 * dn, y0 * dn); val za = if (k.dark) Color(0xFF6B737B) else Color(0xFF8A938D)
        withTransform({ translate(sr.x, sr.y); rotate(-kat.value, Offset.Zero) }) { obraz?.let { g -> val r = bok * dn / 2; val gx = (g.x(lon) - g.w / 2) * dn; val gy = (g.y(lat) - g.h / 2) * dn; drawContext.canvas.nativeCanvas.drawBitmap(g.b!!, null, android.graphics.RectF(-gx - r, -gy - r, -gx + r, -gy + r), f) }
            translate(-px, -py) { fun s(g: Float) = Stroke(g * dn, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawPath(o.trasa, if (k.dark) Color.Black.copy(alpha = .6f) else Color.White.copy(alpha = .9f), style = s(10f)); drawPath(o.trasa, k.accent, style = s(6.5f)); drawPath(o.przejechane(x.s, px, py), za, style = s(6.5f))
                o.przystanki.forEach { (i, p) -> val ten = i == b.j; drawCircle(Color.White, (if (ten) 10 else 7) * dn, p); drawCircle(if (i < b.j) za else Color(0xFF14171A), (if (ten) 10 else 7) * dn, p, style = Stroke((if (ten) 4.5f else 3.5f) * dn)) } } }
        // niedokładność GPS – najwyżej mała obwódka (dokładność w metrach jest przy ikonie satelity); wskaźnik ma nie zasłaniać ulic
        if (x.gps) { val r = (x.dokl / (40075016.7 * cos(lat * PI / 180) / (512 * 2.0.pow(z)))).toFloat(); if (r > 12) drawCircle(Color(0xFF42A5F5).copy(alpha = .16f), minOf(r, 26f) * dn, sr) }
        val e = .85f * dn; val strz = Path().apply { moveTo(sr.x, sr.y - 16 * e); lineTo(sr.x + 11 * e, sr.y + 12 * e); lineTo(sr.x, sr.y + 6 * e); lineTo(sr.x - 11 * e, sr.y + 12 * e); close() }; drawPath(strz, Color.White, style = Stroke(4 * dn, join = StrokeJoin.Round)); drawPath(strz, if (x.gps) Color(0xFF1E88E5) else k.accent) })
    ZrodlaMapy(0.dp) }

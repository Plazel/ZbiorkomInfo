package io.github.plazel.zbiorkominfo

import android.graphics.Bitmap
import android.graphics.Canvas as Plotno
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.tween
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.core.content.res.ResourcesCompat
import io.github.plazel.zbiorkominfo.core.Palette
import io.github.plazel.zbiorkominfo.core.Route
import io.github.plazel.zbiorkominfo.core.Schemat
import io.github.plazel.zbiorkominfo.core.SpisSchematow
import io.github.plazel.zbiorkominfo.core.StopSel
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng

/** Położenie schematu na ekranie: środek (jednostki schematu) i skala – jednostki na dp. */
class WidokSch(val x: Double, val y: Double, val k: Double)

/** Schemat wybrany w miejscu mapy: zestaw linii i położenie zostają przy przejściu do kursu i do innej sekcji. */
class StanSchematu { var widok by mutableStateOf<WidokSch?>(null); var miasto: String? = null; var klucz: String? = null; /** zestaw zostający bez zaznaczonych linii (przystanek z wyszukiwarki albo dotknięty) */ var zestaw by mutableStateOf<String?>(null); /** trwa gest albo przejazd */ var ruch by mutableStateOf(false); /** prośba o pokazanie, dla której wybrano już zestaw */ var wybrana by mutableIntStateOf(0); /** położenie mapy, z którego przeszło się na schemat */ var zMapy: String? = null }

/** położenia przystanków widocznych na schemacie nad panelem – to samo miejsce na mapie; widać prawie całą sieć – całe miasto. [vw], [vh], [dol], [gora] w dp */
fun StanSchematu.okolica(sch: Schemat, m: Miasto, vw: Float, vh: Float, dol: Float, gora: Float): List<LatLng>? { val w = widok ?: return null; val x0 = w.x - vw * w.k / 2; val x1 = w.x + vw * w.k / 2; val y0 = w.y - (vh / 2 - gora) * w.k; val y1 = w.y + (vh / 2 - minOf(dol, vh * .7f)) * w.k
    val q = sch.przystanki.mapNotNull { p -> if (p.dalej) null else p.id?.let { m.ix.stops[it] }?.takeIf { it.lat != 0.0 }?.let { p to LatLng(it.lat, it.lon) } }; val tu = q.filter { (p, _) -> p.cx in x0..x1 && p.cy in y0..y1 }.map { it.second }
    if (tu.size > q.size * .7) return m.zasieg; if (tu.size < 2) return q.minByOrNull { (p, _) -> hypot(p.cx - (x0 + x1) / 2, p.cy - (y0 + y1) / 2) }?.let { listOf(it.second) }
    /* pojedyncze dalekie przystanki (kolej) nie oddalają mapy */ if (tu.size < 25) return tu; val la = tu.map { it.latitude }.sorted(); val lo = tu.map { it.longitude }.sorted(); val a = (tu.size * .04).toInt(); return listOf(LatLng(la[a], lo[a]), LatLng(la[tu.size - 1 - a], lo[tu.size - 1 - a])) }
private fun tenSam(a: CameraPosition?, b: CameraPosition?): Boolean { val p = a?.target ?: return false; val q = b?.target ?: return false; return abs(p.latitude - q.latitude) < 1e-4 && abs(p.longitude - q.longitude) < 1e-4 && abs(a.zoom - b.zoom) < .02 }

/** kreska do narysowania: t = 0 linia, 1 obwódka, 2 przystanki, 3 znaczki kierunku */
private class Kreska(val t: Int, val p: Path, val b: DoubleArray, val kolor: Int, val w: Float, val on: Boolean = true)

private fun cl(t: Double, a: Double, b: Double) = ((t - a) / (b - a)).coerceIn(0.0, 1.0)
/** promień przystanku w dp: z daleka maleje do zera; przy zaznaczonych liniach zostają małe kropki */
private fun promien(r: Double, on: Boolean, zazn: Boolean, k: Double): Double { val x = r / k; val y = x * cl(x, .85, 1.35); return if (on && zazn) max(y, 1.9) else if (on) y else y * cl(1 / k, .28, .36) }
private fun mieszaj(c: Int, tlo: Int, a: Double): Int { val q = { s: Int -> Math.round((c shr s and 255) * a + (tlo shr s and 255) * (1 - a)).toInt().coerceIn(0, 255) }; return (0xFF shl 24) or (q(16) shl 16) or (q(8) shl 8) or q(0) }

/** Wszystko, co zależy od schematu, zaznaczenia i motywu – liczone raz, poza głównym wątkiem. Linie i zwykłe przystanki rysowane są na obrazie większym od ekranu (w tle), a nazwy, strzałki i krańce – w każdej klatce. */
private class RysunekSch(val sch: Schemat, val zazn: Set<String>?, val cur: Schemat.Przystanek?, val m: Miasto, val k: Kolory, val f: Czcionki) {
    class Obraz(val b: Bitmap, val x: Double, val y: Double, val k: Double) { fun obejmuje(x0: Double, y0: Double, x1: Double, y1: Double, d: Double) = x0 >= x && y0 >= y && x1 <= x + b.width * k / d && y1 <= y + b.height * k / d }
    private val pal: Palette = m.pal; val tlo = k.panel.toArgb(); val fg = k.fg.toArgb(); val blady = mieszaj(fg, tlo, .22)
    private val kol = HashMap<String, String?>()
    fun kolor(id: String): String? = kol.getOrPut(id) { m.ix.byId[id]?.let { r -> sch.kolory[id]?.takeIf { r.f && r.k == null } ?: kolorTrasy(r, pal, k.dark) } }
    private val kreski: List<Kreska>; val podpisy: List<Schemat.Podpis>; /** strzałki (przystanek w jedną stronę) i groty dalszej trasy */ val osobne = sch.przystanki.filter { it.dalej || it.od != null }
    @Volatile var przeglad: Obraz? = null; var obraz by mutableStateOf<Obraz?>(null)

    init { val o = ArrayList<Kreska>()
        fun pas(q: Schemat.Pas, blade: Boolean) { val c = kolorHex(q.kolor).toArgb(); val s = q.czesci.map { sciezka(it.d) to it.b }; if (!blade) s.forEach { (p, b) -> o.add(Kreska(1, p, b, tlo, q.w.toFloat())) }; s.forEach { (p, b) -> o.add(Kreska(0, p, b, if (blade) mieszaj(c, tlo, .16) else c, q.w.toFloat())) } }
        if (zazn != null) sch.pasy(null, ::kolor).forEach { pas(it, true) }; sch.pasy(zazn, ::kolor).forEach { pas(it, false) }
        sch.znaczki(zazn, ::kolor) { c -> val h = kolorHex(c).toArgb(); if (.299 * (h shr 16 and 255) + .587 * (h shr 8 and 255) + .114 * (h and 255) > 160) "#111111" else "#ffffff" }.forEach { z -> o.add(Kreska(3, lamane(z.c.linie), z.c.b, kolorHex(z.kolor).toArgb(), z.w.toFloat())) }
        sch.belki(zazn).forEach { b -> o.add(Kreska(2, lamane(b.c.linie), b.c.b, 0, b.r.toFloat(), b.on)) }; kreski = o; podpisy = sch.podpisy(zazn, cur, f::mierz) }
    private fun lamane(l: List<DoubleArray>) = Path().apply { l.forEach { q -> for (i in q.indices step 2) if (i == 0) moveTo(q[0].toFloat(), q[1].toFloat()) else lineTo(q[i].toFloat() + .01f, q[i + 1].toFloat()) } }
    private fun sciezka(d: List<Schemat.Kawalek>) = Path().apply { var x = Double.NaN; var y = Double.NaN; val r = RectF(); d.forEach { q -> if (q.x != x || q.y != y) moveTo(q.x.toFloat(), q.y.toFloat()); x = q.x2; y = q.y2
        if (q.r > 0) { val (cx, cy, a, s) = q.luk(); r.set((cx - q.r).toFloat(), (cy - q.r).toFloat(), (cx + q.r).toFloat(), (cy + q.r).toFloat()); arcTo(r, Math.toDegrees(a).toFloat(), Math.toDegrees(s).toFloat(), false) } else lineTo(q.x2.toFloat(), q.y2.toFloat()) } }

    /** linie i zwykłe przystanki okna: lewy górny róg, jednostki na dp, wielkość w dp, piksele na dp */
    fun maluj(c: Plotno, x: Double, y: Double, k: Double, w: Double, h: Double, d: Double) { val m = 1 / k; val x1 = x + w * k; val y1 = y + h * k; val ob = 2.6 * (1 - cl(k, 2.6, 3.4)); val lw = max(.8, min(2.0, 1.9 * m)); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }; var u = 0.0; c.save(); val s0 = c.save()
        for (o in kreski) { val b = o.b; if (b[2] < x || b[0] > x1 || b[3] < y || b[1] > y1 || o.t == 1 && ob < .05) continue; val zn = if (o.t == 3) cl(o.w * m, 4.2, 6.5) else 1.0; if (zn < .02) continue; val e = if (o.t > 1) 1.0 else .1
            if (u != e) { u = e; c.restoreToCount(s0); c.save(); val z = (d * m * e).toFloat(); c.translate((-x * d * m).toFloat(), (-y * d * m).toFloat()); c.scale(z, z) }
            when (o.t) { 3 -> { p.color = o.kolor; p.alpha = (zn * 255).toInt(); p.strokeWidth = o.w * .155f; c.drawPath(o.p, p); p.alpha = 255 }
                2 -> { val r = promien(o.w.toDouble(), o.on, zazn != null, k); if (r >= .25) { p.color = if (o.on) fg else blady; p.strokeWidth = (2 * r * k).toFloat(); c.drawPath(o.p, p); if (r > lw) { p.color = tlo; p.strokeWidth = (2 * (r - lw) * k).toFloat(); c.drawPath(o.p, p) } } }
                else -> { p.color = o.kolor; p.strokeWidth = ((o.w + (if (o.t == 1) ob else 0.0)) * 10).toFloat(); c.drawPath(o.p, p) } } }
        c.restore(); c.restore() }
    /** cały schemat, zawsze pod spodem – przy szybkim przesunięciu nigdy nie ma pustego miejsca */
    fun calosc(sprzet: Boolean) { val r = sch.ramka; val d = min(1.6, 1700 / max(r[2], r[3])); val b = Bitmap.createBitmap(ceil(r[2] * d).toInt(), ceil(r[3] * d).toInt(), Bitmap.Config.ARGB_8888); b.eraseColor(tlo); maluj(Plotno(b), r[0], r[1], 1 / d, r[2] * d, r[3] * d, 1.0); przeglad = Obraz(gotowy(b, sprzet), r[0], r[1], 1 / d) }
    /** obraz na sprzętową pamięć obrazu wysyłany od razu tutaj, w tle – inaczej robiłaby to klatka na ekranie */
    fun gotowy(b: Bitmap, sprzet: Boolean): Bitmap = (if (sprzet) runCatching { b.copy(Bitmap.Config.HARDWARE, false) }.getOrNull() else null) ?: b.copy(Bitmap.Config.ARGB_8888, false)
}

/** Kroje napisów schematu i szerokości przy wielkości 20. */
class Czcionki(c: android.content.Context) { val zwykla = ResourcesCompat.getFont(c, R.font.roboto_400); val gruba = ResourcesCompat.getFont(c, R.font.roboto_700); val waska = ResourcesCompat.getFont(c, R.font.roboto_condensed_600)
    private val p = Paint(); private val szer = HashMap<String, Double>()
    @Synchronized private fun w(t: String, n: Int) = szer.getOrPut("$n|$t") { p.typeface = if (n == 0) zwykla else if (n == 1) gruba else waska; p.textSize = 20f; p.measureText(t).toDouble() }
    fun mierz(t: String, gruby: Boolean) = w(t, if (gruby) 1 else 0); fun numer(t: String) = w(t, 2) }

private const val ZAPAS = .22
private const val K0 = .3

/** Schemat sieci w miejscu podkładu mapy: przesuwanie, przybliżanie dwoma palcami i podwójnym dotknięciem, wybór przystanku i linii. [dol], [gora] – części zasłonięte panelem i paskiem systemu (dp). */
@Composable
fun WidokSchematu(s: Stan, m: Miasto, sch: Schemat, st: StanSchematu, /** wczytuje się inny zestaw */ zmiana: Boolean, dol: Float, gora: Float) { val sm = s.mapa; val k = Zi.k; val c = LocalContext.current; val dn = LocalDensity.current; val d = dn.density; val f = remember { Czcionki(c) }; val zakres = rememberCoroutineScope(); val sprzet = LocalView.current.isHardwareAccelerated && !BEZ_MAPY
    BoxWithConstraints(Modifier.fillMaxSize()) { val vw = maxWidth.value.toDouble(); val vh = maxHeight.value.toDouble(); if (vw < 20 || vh < 20) return@BoxWithConstraints; val dolT by rememberUpdatedState(dol.toDouble().coerceAtMost(vh * .7)); val goraT by rememberUpdatedState(gora.toDouble())
        // zaznaczenie: linie z listy albo wszystkie linie dotkniętego przystanku
        val cur = remember(sch, sm.przystanek, m) { sm.przystanek?.let { p -> val ids = m.slupki(p); sch.znak(ids, p.name) } }
        val zazn = remember(sch, sm.linie, cur, sm.przystanek, sm.zWezla) { if (sm.linie.isNotEmpty()) sm.linie.toSet() else if (cur != null) sm.zWezla?.let { n -> /* w okienku odjazdy z jednego przystanku węzła – zaznaczone tylko jego linie */ val tu = m.bo.routesAt(n).mapTo(HashSet()) { it.id }; cur.ids.filterTo(LinkedHashSet()) { it in tu }.ifEmpty { null } } ?: cur.ids else if (sm.przystanek != null) m.bo.routesAt(sm.przystanek!!.name).map { it.id }.filter { it in sch.poLinii }.toSet().ifEmpty { null } else null }
        fun granice(w: WidokSch): WidokSch { val r = sch.ramka; return WidokSch(w.x.coerceIn(r[0], r[0] + r[2]), w.y.coerceIn(r[1], r[1] + r[3]), w.k.coerceIn(K0, max(r[2] / vw, r[3] / vh) * 1.5)) }
        var jazda by remember { mutableStateOf<Job?>(null) }
        /* położenie: takie jak na mapie, z której się przechodzi; inny zestaw – ten sam przystanek w środku (przejazd w układzie poprzedniego schematu jest przerywany) */
        remember(sch) { jazda?.cancel(); val w = st.widok; val g = sm.kamera?.let { q -> val t = q.target ?: return@let null; val lon = vw / (512 * Math.pow(2.0, q.zoom)) * 360; val lat = lon * vh / vw * cos(Math.toRadians(t.latitude)); doubleArrayOf(t.longitude - lon / 2, t.latitude - lat / 2, t.longitude + lon / 2, t.latitude + lat / 2) }; val zM = g?.joinToString { "%.4f".format(it) }
            val nowy = if (w != null && st.miasto == m.kod && st.klucz != null && st.klucz != sch.klucz && STARE[m]?.klucz == st.klucz) { val o = STARE[m]!!; val b = o.przystanki.filter { sch.odpowiednik(it) != null }.minByOrNull { hypot(it.cx - w.x, it.cy - w.y) }?.let { sch.odpowiednik(it) }; sch.widok(vw, vh, b?.let { doubleArrayOf(it.cx, it.cy, w.k) }, w.k * vw > o.ramka[2] * .75 || w.k * vh > o.ramka[3] * .75) }
                else if (w != null && st.miasto == m.kod && st.klucz == sch.klucz && (st.zMapy == zM || g == null || tenSam(sm.poSchemacie, sm.kamera))) null else sch.widok(vw, vh, if (g != null && m.zasieg.let { z -> z.size > 1 && g[3] - g[1] < (z[1].latitude - z[0].latitude) * .75 }) sch.miejsce(g, { m.ix.stops[it] }, sm.linie.takeIf { it.isNotEmpty() }?.toSet(), vw, vh) else null)
            if (nowy != null) st.widok = granice(WidokSch(nowy[0] + vw * nowy[2] / 2, nowy[1] + vh * nowy[2] / 2, nowy[2])); st.miasto = m.kod; st.klucz = sch.klucz; st.zMapy = zM; STARE[m] = sch; true }
        var rys by remember { mutableStateOf<RysunekSch?>(null) }; val wejscie = remember(sch) { Animatable(0f) }; var takt by remember { mutableLongStateOf(0L) }
        LaunchedEffect(sch, zazn, cur, k.dark, m) { val r = withContext(Dispatchers.Default) { RysunekSch(sch, zazn, cur, m, k, f) }; rys?.takeIf { it.sch === sch }?.let { o -> val a = o.podpisy.associate { it.klucz to it.al }; r.podpisy.forEach { p -> p.al = a[p.klucz]?.coerceAtLeast(0.0) ?: 0.0 } }
            /* obraz linii: w trakcie ruchu odświeżany, gdy skala odejdzie o ćwierć albo kończy się zapas, po zatrzymaniu – dokładnie dla skali na ekranie */
            var robocza: Bitmap? = null; val dd = min(d.toDouble(), sqrt(7e6 / (vw * vh * (1 + 2 * ZAPAS) * (1 + 2 * ZAPAS)))); var calosc = false
            while (true) { val w = st.widok!!; val ruch = st.ruch; val o = r.obraz; val hw = vw * w.k / 2; val hh = vh * w.k / 2; val q = if (o != null) w.k / o.k else 0.0
                if (o != null && o.obejmuje(w.x - hw * (if (ruch) 1.12 else 1.0), w.y - hh * (if (ruch) 1.12 else 1.0), w.x + hw * (if (ruch) 1.12 else 1.0), w.y + hh * (if (ruch) 1.12 else 1.0), dd) && (if (ruch) q in .78..1.25 else q in .9995..1.0005)) {
                    if (!calosc) { calosc = true; withContext(Dispatchers.Default) { r.calosc(sprzet) }; continue }; snapshotFlow { st.widok to st.ruch }.first { it.first !== w || it.second != ruch }; continue }
                val nowy = withContext(Dispatchers.Default) { val pw = ceil(vw * (1 + 2 * ZAPAS) * dd).toInt(); val ph = ceil(vh * (1 + 2 * ZAPAS) * dd).toInt(); val b = robocza ?: Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888).also { robocza = it }; b.eraseColor(r.tlo); val x = w.x - pw / dd * w.k / 2; val y = w.y - ph / dd * w.k / 2; r.maluj(Plotno(b), x, y, w.k, pw / dd, ph / dd, dd); RysunekSch.Obraz(r.gotowy(b, sprzet), x, y, w.k) }
                r.obraz = nowy; if (rys !== r) { rys = r; if (wejscie.value < 1f) launch { wejscie.animateTo(1f, tween(180)) } } } }
        // przejazd do wskazanego miejsca
        fun jedz(cel: WidokSch, ms: Int = 420) { jazda?.cancel(); jazda = zakres.launch { st.ruch = true; try { val a = st.widok!!; val b = granice(cel); val lk = ln(b.k / a.k); animate(0f, 1f, animationSpec = tween(ms, easing = FastOutSlowInEasing)) { t, _ -> val kk = a.k * exp(lk * t); /* (punkt stały przybliżania – ruch po linii prostej na ekranie) */ val u = if (abs(lk) < 1e-3) t.toDouble() else (kk - a.k) / (b.k - a.k); st.widok = WidokSch(a.x + (b.x - a.x) * u, a.y + (b.y - a.y) * u, kk) } } finally { st.ruch = false } } }
        /** ramka (jednostki schematu) w części widocznej nad panelem */
        fun pokaz(b: DoubleArray, kMin: Double = .8) { val hh = vh - dolT - goraT; val kk = max(kMin, max((b[2] - b[0] + 60) / (vw - 30), (b[3] - b[1] + 60) / (hh - 20).coerceAtLeast(60.0))); jedz(WidokSch((b[0] + b[2]) / 2, (b[1] + b[3]) / 2 + (dolT - goraT) / 2 * kk, kk)) }
        // prośba o pokazanie linii albo przystanku; linie zaznaczone na liście: schemat rusza tylko wtedy, gdy żadnej z nich nie widać
        LaunchedEffect(sch, sm.pokaz, zmiana, st.wybrana) { if (sm.pokaz == 0 || sm.pokazane == sm.pokaz || zmiana || st.wybrana != sm.pokaz) return@LaunchedEffect; val p = sm.doPrzystanku; if (p != null) { val x = cur ?: return@LaunchedEffect; sm.pokazane = sm.pokaz; sm.doPrzystanku = null; val kk = min(st.widok!!.k, 1.0); jedz(WidokSch(x.cx, x.cy + (dolT - goraT) / 2 * kk, kk)) } else if (sm.linie.isNotEmpty()) { val b = sch.ramkaLinii(sm.linie) ?: return@LaunchedEffect; sm.pokazane = sm.pokaz; pokaz(b) } }
        var byly by remember { mutableStateOf(sm.linie) }
        LaunchedEffect(sch, sm.linie, zmiana) { if (zmiana) return@LaunchedEffect; val nowe = sm.linie - byly.toSet(); byly = sm.linie; if (nowe.isEmpty() || sm.pokaz > 0 && sm.pokazane != sm.pokaz) return@LaunchedEffect; val w = st.widok!!; if (!sch.widac(nowe, w.x - vw * w.k / 2, w.y - (vh / 2 - goraT) * w.k, w.x + vw * w.k / 2, w.y + (vh / 2 - dolT) * w.k)) sch.ramkaLinii(nowe)?.let { pokaz(it) } }
        // dotknięty przystanek zasłonięty panelem – schemat się odsuwa
        LaunchedEffect(cur) { val x = cur ?: return@LaunchedEffect; delay(380); if (sm.pokaz > 0 && sm.pokazane != sm.pokaz || st.ruch) return@LaunchedEffect; val w = st.widok!!; val sy = (x.cy - w.y) / w.k + vh / 2; val sx = (x.cx - w.x) / w.k + vw / 2; if (sy > vh - dolT - 26 || sy < goraT + 20 || sx < 16 || sx > vw - 16) jedz(WidokSch(x.cx, x.cy + (dolT - goraT) / 2 * w.k, w.k)) }
        val calosc = sm.calosc; LaunchedEffect(calosc) { if (calosc == 0 || sm.caloscZ == calosc) return@LaunchedEffect; sm.caloscZ = calosc; sch.ramkaLinii(sm.linie)?.let { pokaz(it) } ?: run { val w = sch.widok(vw, vh - dolT - goraT, null); jedz(WidokSch(w[0] + vw * w[2] / 2, w[1] + (vh - dolT - goraT) * w[2] / 2 + (dolT - goraT) / 2 * w[2], w[2])) } }
        val view = LocalView.current; val pedzel = remember { Pedzel(f) }
        /* bez przycięcia rysunek zasłania pasek sekcji na tablecie */ Canvas(Modifier.fillMaxSize().clipToBounds().background(k.panel).semantics { contentDescription = "Schemat sieci" }.graphicsLayer { alpha = wejscie.value }.pointerInput(sch) { val vc = viewConfiguration
            /** dotknięcie: przystanek (symbol albo nazwa), a poza nim linie pod palcem */
            fun dotkniete(p: Offset) { val w = st.widok ?: return; val x = w.x + (p.x / d - vw / 2) * w.k; val y = w.y + (p.y / d - vh / 2) * w.k; val z = if (sm.linie.isNotEmpty()) sm.linie.toSet() else null
                val q = sch.trafiony(x, y, w.k, 14.0, z) ?: rys?.let { r -> pedzel.pokazane.firstOrNull { (o, b) -> o.s != null && !o.s!!.dalej && p.x / d in b[0]..b[2] && p.y / d in b[1]..b[3] && r.sch === sch }?.first?.s }
                if (q != null) { val x0 = q.id?.let { m.ix.stops[it] } ?: q.n.split(" / ").firstNotNullOfOrNull { n -> m.bo.stopsNamed(n).firstOrNull() } ?: return; st.zestaw = sch.zestaw; sm.linie = emptyList(); sm.przystanek = StopSel(x0.name, m.kod, town = x0.area.takeIf { it in StopSel.TRI3 && m.kod == "all" }); return }
                if (sm.przystanek != null) { sm.przystanek = null; return }; val l = sch.linieW(x, y, w.k).filter { m.ix.byId.containsKey(it) }; if (l.isNotEmpty()) sm.linie = if (l.all { it in sm.linie }) sm.linie - l.toSet() else (sm.linie + l).distinct() }
            fun rusz(pan: Offset, zoom: Float, c0: Offset) { val w = st.widok ?: return; val mx = c0.x / d - vw / 2; val my = c0.y / d - vh / 2; val kk = granice(WidokSch(w.x, w.y, w.k / zoom)).k; st.widok = granice(WidokSch(w.x + mx * w.k - (mx + pan.x / d) * kk, w.y + my * w.k - (my + pan.y / d) * kk, kk)) }
            awaitEachGesture { val p0 = awaitFirstDown(requireUnconsumed = false); jazda?.cancel(); val vt = VelocityTracker(); var ruszony = false; var kilka = false; var suma = Offset.Zero; var skala = 1f; var ost = p0.position
                while (true) { val e = awaitPointerEvent(); val on = e.changes.filter { it.pressed }; if (on.isEmpty()) break; if (on.size > 1) { kilka = true; vt.resetTracking() } else if (e.changes.size == 1) vt.addPosition(on[0].uptimeMillis, on[0].position); ost = on[0].position
                    val pan = e.calculatePan(); val zoom = e.calculateZoom(); if (!ruszony) { suma += pan; skala *= zoom; if (suma.getDistance() > vc.touchSlop || kilka && abs(skala - 1) > .02f) { ruszony = true; st.ruch = true } }
                    if (ruszony) { if (pan != Offset.Zero || zoom != 1f) rusz(pan, zoom, e.calculateCentroid(useCurrent = false)); e.changes.forEach { if (it.positionChanged()) it.consume() } } }
                if (!ruszony) { if (kilka) return@awaitEachGesture
                    val drugi = withTimeoutOrNull(vc.doubleTapTimeoutMillis) { awaitFirstDown() }; if (drugi == null) { dotkniete(ost); return@awaitEachGesture }
                    // podwójne dotknięcie: przybliżenie wokół palca, a z przesunięciem w górę i w dół – płynne
                    val a = drugi.position; var ciagnie = false; while (true) { val e = awaitPointerEvent(); val x = e.changes.firstOrNull { it.pressed } ?: break; val dy = x.position.y - x.previousPosition.y; if (!ciagnie && abs(x.position.y - a.y) > vc.touchSlop) { ciagnie = true; st.ruch = true }; if (ciagnie) { rusz(Offset.Zero, exp(dy / (110 * d)), a); x.consume() } }
                    if (ciagnie) st.ruch = false else st.widok?.let { w -> val kk = max(K0, w.k / 2); val mx = a.x / d - vw / 2; val my = a.y / d - vh / 2; jedz(WidokSch(w.x + mx * (w.k - kk), w.y + my * (w.k - kk), kk), 280) }; return@awaitEachGesture }
                val v = vt.calculateVelocity(); if (kilka || hypot(v.x, v.y) < 120 * d) { st.ruch = false; return@awaitEachGesture }
                jazda = zakres.launch { try { var l = Offset.Zero; AnimationState(Offset.VectorConverter, Offset.Zero, Offset(v.x, v.y)).animateDecay(splineBasedDecay(dn)) { val q = value - l; l = value; val w = st.widok!!; rusz(q, 1f, Offset.Zero); if (st.widok!!.let { it.x == w.x && it.y == w.y } && q != Offset.Zero) cancelAnimation() } } finally { st.ruch = false } } } }) {
            takt; val w = st.widok; val r = rys; if (w != null && r != null) drawIntoCanvas { if (pedzel.rysuj(it.nativeCanvas, r, w, vw, vh, d)) view.postOnAnimation { takt++ } } }
    } }
/** ostatnio pokazany schemat miasta (do zachowania miejsca przy zmianie zestawu) */ private val STARE = java.util.WeakHashMap<Miasto, Schemat>()

/** Rysuje jedną klatkę: obraz linii, strzałki, nazwy i znaki linii. */
private class Pedzel(private val f: Czcionki) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val ob = Paint(Paint.FILTER_BITMAP_FLAG); private val rc = RectF(); private var czas = 0L; /** podpisy z ostatniej klatki z ramką w dp */ var pokazane: List<Pair<Schemat.Podpis, DoubleArray>> = emptyList(); private set
    fun rysuj(c: Plotno, r: RysunekSch, w: WidokSch, vw: Double, vh: Double, d: Float): Boolean { val k = w.k; val m = 1 / k; val ox = w.x - vw * k / 2; val oy = w.y - vh * k / 2; val teraz = System.nanoTime(); val dt = if (czas > 0) min(50.0, (teraz - czas) / 1e6) else 0.0; var wiecej = false; val sel = r.zazn
        fun obraz(o: RysunekSch.Obraz, dp: Double) { val x = ((o.x - ox) * m * d).toFloat(); val y = ((o.y - oy) * m * d).toFloat(); val z = o.k * m * d / dp; val rowno = abs(z - 1) < 1e-3; val x0 = if (rowno) Math.round(x).toFloat() else x; val y0 = if (rowno) Math.round(y).toFloat() else y; rc.set(x0, y0, x0 + (o.b.width * z).toFloat(), y0 + (o.b.height * z).toFloat()); c.drawBitmap(o.b, null, rc, ob) }
        r.przeglad?.let { obraz(it, 1.0) }; r.obraz?.let { obraz(it, it.b.width / (vw * (1 + 2 * ZAPAS))) }
        c.save(); c.scale(d, d); val lw = max(.8, min(2.0, 1.9 * m)); fun rad(x: Double, on: Boolean) = promien(x, on, sel != null, k)
        fun kr(kolor: Int, s: Double) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; p.color = kolor; p.strokeWidth = s.toFloat() }
        fun belka(s: Schemat.Przystanek, rr: Double, g: Double, al: Double = 1.0) { val q = Path(); s.belki.forEach { b -> for (i in b.indices step 2) { val x = ((b[i] - ox) * m).toFloat(); val y = ((b[i + 1] - oy) * m).toFloat(); if (i == 0) q.moveTo(x, y) else q.lineTo(x + .01f, y) } }; if (g > 0) { kr(r.tlo, 2 * (rr + g) + 4); c.drawPath(q, p) }; kr(r.fg, 2 * (rr + g)); p.alpha = (al * 255).toInt(); c.drawPath(q, p); if (rr > lw) { kr(r.tlo, 2 * (rr - lw)); p.alpha = (al * 255).toInt(); c.drawPath(q, p) } }
        // w jedną stronę – strzałka; koniec pokazanego odcinka kolei – grot w stronę dalszej trasy
        for (s in r.osobne) { val on = sel == null || s.ids.any { it in sel }; val x = (s.cx - ox) * m; val y = (s.cy - oy) * m; if (x < -60 || y < -60 || x > vw + 60 || y > vh + 60) continue; val al = if (on) 1.0 else .22; val a8 = (al * 255).toInt()
            if (s.dalej) { val sz = max(s.b[2] - s.b[0], s.b[3] - s.b[1]) * m / 2 + max(7 * m, 4.0); val h = max(12 * m, 7.0); val ca = cos(s.kat); val sa = sin(s.kat); val q = Path(); listOf(-1.0 to -sz, h to 0.0, -1.0 to sz).forEachIndexed { i, (a, b) -> val px = (x + a * ca - b * sa).toFloat(); val py = (y + a * sa + b * ca).toFloat(); if (i == 0) q.moveTo(px, py) else q.lineTo(px, py) }; q.close(); kr(r.tlo, 1.5); p.alpha = a8; c.drawPath(q, p); p.style = Paint.Style.FILL; p.color = r.fg; p.alpha = a8; c.drawPath(q, p); continue }
            val rr = rad(s.r, on); if (rr < .25) continue; val od = s.od!!; fun trojkat(z: Double) = Path().apply { for (i in 0..2) { val t = od + i * 2.0944; val px = (x + z * cos(t)).toFloat(); val py = (y + z * sin(t)).toFloat(); if (i == 0) moveTo(px, py) else lineTo(px, py) }; close() }
            if (s.belki.size == 1 && hypot(s.b[2] - s.b[0], s.b[3] - s.b[1]) < 2) { val q = trojkat(rr + 4 * m); p.style = Paint.Style.FILL; p.color = r.tlo; p.alpha = a8; c.drawPath(q, p); kr(r.fg, lw); p.alpha = a8; c.drawPath(q, p) } else { belka(s, rr, 0.0, al); p.style = Paint.Style.FILL; p.color = r.fg; p.alpha = a8; c.drawPath(trojkat(max(1.0, rr - 2 * m)), p) } }
        // podpisy w kadrze; zmiana widoczności – krótkie przenikanie (poza kadrem od razu)
        val z = ArrayList<Pair<Schemat.Podpis, DoubleArray>>(); for (q in r.podpisy) { val cel = if (k <= q.km) 1.0 else 0.0; if (cel == 0.0 && q.al <= 0) { q.al = 0.0; continue }; val u = max(m, q.u); val x = (q.ax - ox) * m; val y = (q.ay - oy) * m; val b = doubleArrayOf(x + q.o[0] * u, y + q.o[1] * u, x + q.o[2] * u, y + q.o[3] * u, u, x, y); if (b[2] < -8 || b[3] < -8 || b[0] > vw + 8 || b[1] > vh + 8) { q.al = cel; continue }
            if (q.al < 0) q.al = cel else if (q.al != cel) { q.al = if (cel > 0) min(1.0, q.al + dt / 90) else max(0.0, q.al - dt / 90); if (q.al != cel) wiecej = true }; if (q.al > 0) z.add(q to b) }
        for ((q, b) in z) { val s = q.s ?: continue; if (!s.dalej && s.od == null && b[4] > m * 1.001 && s !== r.cur) { val rr = 2.4 * q.al; if (rr > rad(s.r, true)) belka(s, rr, 0.0) } }
        r.cur?.takeIf { !it.dalej }?.let { val rr = max(rad(it.r, true), 2.4); belka(it, rr, max(2.5, rr * .5)) }
        fun znak(li: Int, cx: Double, cy: Double, sz: Double, h: Double, kraniec: Boolean, al: Double, czesc: Boolean = false) { val l = r.sch.linie.getOrNull(li) ?: return; val t = r.m.ix.byId[l.id] ?: return; val a = ((if (sel == null || l.id in sel) 1.0 else .25) * al * 255).toInt(); val kol = if (t.f || t.t == "rail") r.kolor(t.id)?.let { kolorHex(it).toArgb() } ?: return else kolorLinii(t, r.m.pal, r.k).toArgb(); rc.set((cx - sz / 2).toFloat(), (cy - h / 2).toFloat(), (cx + sz / 2).toFloat(), (cy + h / 2).toFloat()); val rog = if (kraniec && (t.t == "tram" || t.t == "rail" || t.nt)) (h / 2).toFloat() else (h * Rog.ZNAK).toFloat()
            if (!kraniec) { kr(r.tlo, 1.2); p.alpha = a; c.drawRoundRect(rc, rog, rog, p) }; if (czesc) rc.inset(.9f, .9f); p.style = Paint.Style.FILL; p.color = if (czesc) -1 else kol; p.alpha = a; c.drawRoundRect(rc, rog, rog, p); if (czesc) { p.style = Paint.Style.STROKE; p.strokeWidth = 1.8f; p.color = kol; p.alpha = a; c.drawRoundRect(rc, rog, rog, p); p.style = Paint.Style.FILL }; p.color = if (czesc) kol else if (t.f || t.t == "rail") kolorHex(r.m.pal.text(t)).toArgb() else -1; p.alpha = a; var fs = if (kraniec) (if (t.n.length <= 2) 12.5 else if (t.n.length == 3) 10.5 else 10.0) else if (t.n.length <= 2) 14.5 else 12.5; val tw = f.numer(t.n) * fs / 20; val mj = sz - (if (czesc) 5 else 3); if (tw > mj) fs *= mj / tw; p.typeface = f.waska; p.textSize = fs.toFloat(); p.textAlign = Paint.Align.CENTER; c.drawText(t.n, cx.toFloat(), (cy + fs * .355).toFloat(), p) }
        fun nazwa(s: Schemat.Przystanek, x: Double, y: Double, u: Double, al: Double, kolor: Int) { val dx = (s.tx - s.ax) * u; val dy = (s.ty - s.ay) * u; c.save(); c.translate((x + dx).toFloat(), (y + dy).toFloat()); if (s.rot != 0.0) c.rotate(s.rot.toFloat()); c.scale(u.toFloat(), u.toFloat()); p.typeface = if (s.kraniec) f.gruba else f.zwykla; p.textSize = s.fs.toFloat(); val wyr = if (s.an == 0) Paint.Align.LEFT else if (s.an == 2) Paint.Align.RIGHT else Paint.Align.CENTER; p.textAlign = wyr
            s.tekst.forEachIndexed { i, t -> val ty = (s.fs * (.92 + i * 1.16)).toFloat(); kr(r.tlo, max(2 / u, 3.5)); p.alpha = (al * 255).toInt(); c.drawText(t, 0f, ty, p); p.style = Paint.Style.FILL; p.color = kolor; p.alpha = (al * 255).toInt(); c.drawText(t, 0f, ty, p) }; s.znaki.forEach { g -> znak(g.li, g.x + g.w / 2, g.y + Schemat.BH / 2, g.w, Schemat.BH, true, al, g.czesc) }; c.restore() }
        for ((q, b) in z) q.e?.let { e -> c.save(); c.translate(b[5].toFloat(), b[6].toFloat()); c.scale(b[4].toFloat(), b[4].toFloat()); e.forEach { znak(it.li, it.x - q.ax, it.y - q.ay, it.w, 22.0, false, q.al) }; c.restore() }
        // nazwy przystanków poza zaznaczonymi liniami – blado, tylko z bliska
        val bl = if (sel != null) 1 - cl(k, 1.3, 1.65) else 0.0; if (bl > 0) for (s in r.sch.przystanki) { if (s.ids.any { it in sel!! }) continue; val x = (s.ax - ox) * m; val y = (s.ay - oy) * m; if (x < -260 || y < -160 || x > vw + 260 || y > vh + 160) continue; nazwa(s, x, y, m, bl, r.blady) }
        for ((q, b) in z) q.s?.let { nazwa(it, b[5], b[6], b[4], q.al, r.fg) }
        c.restore(); p.alpha = 255; pokazane = z; czas = if (wiecej) teraz else 0L; return wiecej }
}

/** Schemat do pokazania; [sch] = null – jeszcze się wczytuje. */
class PokazanySchemat(val sch: Schemat?, /** wczytuje się inny zestaw */ val zmiana: Boolean, private val spis: SpisSchematow, private val miasto: String) { /** czy linia jest na którymś schemacie miasta (w największych miastach nie ma na nich rzadkich autobusów) */ fun jest(r: Route) = spis.zestawDla(miasto, listOf(r)) != null }

/** Schemat wybrany przyciskiem na mapie; null – mapa: nie wybrano go, miasto nie ma schematu albo nie dało się go pobrać. Zestaw linii wybiera zaznaczenie: najprostszy z zaznaczonymi liniami, bez zaznaczenia – pierwszy zestaw miasta. */
@Composable
fun wybranySchemat(s: Stan, m: Miasto): PokazanySchemat? { if (s.podklad != "schemat") return null; val sm = s.mapa; val st = sm.schemat
    val spis by produceState<Pair<Miasto, SpisSchematow?>?>(null, m) { value = m to withContext(Dispatchers.IO) { m.spisSchematow } }; val sp = spis?.takeIf { it.first === m } ?: return if (sm.zamiast) null else PokazanySchemat(null, true, SpisSchematow.PUSTY, m.kod); val sc = sp.second?.takeIf { it.zestawy(m.kod).isNotEmpty() } ?: return null
    val zest = sc.zestawDla(m.kod, sm.linie.mapNotNull { m.ix.byId[it] }) ?: st.zestaw?.takeIf { it in sc.zestawy(m.kod) } ?: sc.zestawy(m.kod).first(); val klucz = sc.klucz(m.kod, zest, s.scalaj)
    var sch by remember(m) { mutableStateOf(m.schematy[klucz]) }; var brak by remember(m, sm.proba) { mutableStateOf<String?>(null) }
    LaunchedEffect(m, klucz, sm.proba) { if (sch?.klucz != klucz) withContext(Dispatchers.IO) { m.schemat(klucz, zest) }.let { if (it != null) sch = it else brak = klucz } }
    // „Pokaż na mapie” i wyszukiwarka: przystanek na pierwszym zestawie, który go ma; czego nie ma na żadnym schemacie – na zwykłej mapie
    LaunchedEffect(m, sm.pokaz, sm.zamiast) { if (sm.zamiast || sm.pokaz == 0 || sm.pokazane == sm.pokaz) return@LaunchedEffect; val p = sm.doPrzystanku; if (p != null) { val ids = m.slupki(p); val z = (listOf(zest) + sc.zestawy(m.kod)).distinct().firstOrNull { q -> withContext(Dispatchers.IO) { m.schemat(sc.klucz(m.kod, q, s.scalaj), q) }?.let { x -> x.znak(ids, p.name) != null } == true }; if (z == null) s.podklad = "mapa" else st.zestaw = z } else if (sm.linie.isNotEmpty() && sc.zestawDla(m.kod, sm.linie.mapNotNull { m.ix.byId[it] }) == null) s.podklad = "mapa"; st.wybrana = sm.pokaz }
    return if (brak == klucz || sm.zamiast) null else PokazanySchemat(sch, sch?.klucz != klucz, sc, m.kod) }

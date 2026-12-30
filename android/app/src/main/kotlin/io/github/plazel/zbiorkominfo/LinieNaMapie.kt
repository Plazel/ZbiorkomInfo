package io.github.plazel.zbiorkominfo

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import io.github.plazel.zbiorkominfo.core.LinieMapy
import io.github.plazel.zbiorkominfo.core.Palette
import io.github.plazel.zbiorkominfo.core.ParLine
import io.github.plazel.zbiorkominfo.core.Route
import io.github.plazel.zbiorkominfo.core.Rzut
import io.github.plazel.zbiorkominfo.core.Uklad
import io.github.plazel.zbiorkominfo.core.Wiazki
import io.github.plazel.zbiorkominfo.core.ZnakPrzyst
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString
import org.maplibre.geojson.Point

/** Kolor linii na mapie – ten sam co na stronie: kolorowe linie częste i kolej, nocne czarne (na ciemnej mapie jasne), pozostałe szare. */
fun kolorTrasy(r: Route, p: Palette, dark: Boolean): String = if (r.f || r.t == "rail") kolorNaMapie(r, p) else if (r.t == "night") (if (dark) "#d5dae0" else "#000000") else if (dark) "#5b6470" else "#a3abb5"

/** Rysunki przystanków i krańców na liniach. Obraz krańca: nazwa i znaki linii, które na nim kończą. */
class ZnakiLinii(c: android.content.Context, private val d: Float, private val dark: Boolean, private val pal: Palette) {
    private val gruba = ResourcesCompat.getFont(c, R.font.roboto_700); private val zwykla = ResourcesCompat.getFont(c, R.font.roboto_500); private val waska = ResourcesCompat.getFont(c, R.font.roboto_condensed_600)
    private val tlo = if (dark) 0xFF14181D.toInt() else -1; private val fg = if (dark) 0xFFE7EBF0.toInt() else 0xFF1F2A37.toInt()
    private val m1 = Paint().apply { typeface = gruba; textSize = 16f }; private val m0 = Paint().apply { typeface = zwykla; textSize = 14f }; private val szer = java.util.concurrent.ConcurrentHashMap<String, Float>()
    /** szerokość napisu w jednostkach ekranu: nazwa krańca ([gr]) albo zwykła */ val mierz = { t: String, gr: Boolean -> szer.getOrPut((if (gr) "1" else "0") + t) { synchronized(m1) { (if (gr) m1 else m0).measureText(t) } } }
    private fun ciemny(k: Int) = dark && android.graphics.Color.luminance(k) < .03

    /** kółko przystanku albo strzałka (ostrzem w prawo) z obwódką w kolorze linii */
    fun znak(kolor: String, kraniec: Boolean, strzalka: Boolean): Bitmap { val k = kolorHex(kolor).toArgb(); val s = (20 * d).toInt() + 1; val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val q = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val x = s / 2f; val odw = ciemny(k); val wn = if (dark && !odw) tlo else -1; val ob = if (odw) 0xFF000000.toInt() else k
        if (strzalka) { val r = (if (kraniec) 8f else 6.5f) * d; val a = android.graphics.Path(); a.moveTo(x + r, x); a.lineTo(x - r * .7f, x + r * .8f); a.lineTo(x - r * .7f, x - r * .8f); a.close(); p.color = wn; q.drawPath(a, p); p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * d; p.strokeJoin = Paint.Join.MITER; p.color = ob; q.drawPath(a, p) }
        else { val r = (if (kraniec) 6.5f else 5f) * d; p.color = wn; q.drawCircle(x, x, r, p); p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f * d; p.color = ob; q.drawCircle(x, x, r, p) }
        return b }

    /** nazwa ze znakami linii; dookoła [ZAPAS] na obwódkę liter */
    fun blok(z: ZnakPrzyst): Bitmap { val o = z.blok!!; val w = ((o[2] + 2 * ZAPAS) * d).toInt() + 1; val h = ((o[3] + 2 * ZAPAS) * d).toInt() + 1; val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val q = Canvas(b); q.scale(d, d); q.translate(ZAPAS, ZAPAS); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.typeface = if (z.kraniec) gruba else zwykla; p.textSize = if (z.kraniec) 16f else 14f; val y = if (z.kraniec) 15f else 13f
        p.style = Paint.Style.STROKE; p.strokeWidth = 4.5f; p.strokeJoin = Paint.Join.ROUND; p.color = tlo; q.drawText(z.nazwa, 0f, y, p); p.style = Paint.Style.FILL; p.color = fg; q.drawText(z.nazwa, 0f, y, p)
        z.wiersze.forEachIndexed { i, l -> var x = 0f; l.forEach { (r, wariant) -> val s = LinieMapy.szerZnaku(r, mierz); linia(q, r, x, 20f + i * 28, s, wariant); x += s + 4 } }; return b }
    private fun linia(q: Canvas, r: Route, x: Float, y: Float, s: Float, wariant: Boolean) { val p = Paint(Paint.ANTI_ALIAS_FLAG); val k = (if (r.f || r.t == "rail") kolorHex(kolorNaMapie(r, pal)).toArgb() else if (r.t == "night") 0xFF22262B.toInt() else 0xFF8A929B.toInt()); val okr = LinieMapy.okragly(r); val tx = if (wariant) k else if (r.f || r.t == "rail") kolorHex(pal.text(r)).toArgb() else -1
        val o = if (wariant) 1.1f else 0f; val rr = RectF(x + o, y + o, x + s - o, y + 25 - o); val rog = if (okr || r.t == "rail") 12.5f else ROG_ZNAKU; p.color = if (wariant) -1 else k; q.drawRoundRect(rr, rog, rog, p); if (wariant) { p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f; p.color = k; q.drawRoundRect(rr, rog, rog, p); p.style = Paint.Style.FILL }
        p.color = tx; p.typeface = waska; p.textAlign = Paint.Align.CENTER; p.textSize = if (r.n.length <= 2) 14.5f else 13f; val tw = p.measureText(r.n); val miejsce = s - 5; if (tw > miejsce) p.textScaleX = miejsce / tw; val m = p.fontMetrics; q.drawText(r.n, x + s / 2, y + 12.5f - (m.ascent + m.descent) / 2, p) }
    companion object { const val ZAPAS = 4f; const val ROG_ZNAKU = 25 * Rog.ZNAK }
}

/** Linie zaznaczone na mapie: jedna obok drugiej, dokładnie przylegające, z przystankami na nich. Układ zależy od powiększenia: w trakcie gestu skaluje się razem z mapą i jest liczony w tle od nowa co kilka procent, a po zatrzymaniu – dokładnie dla skali na ekranie. */
@Composable
fun LinieZaznaczone(z: MapaZi, lm: LinieMapy?, pal: Palette, dark: Boolean, pojazdy: Boolean, kurs: Boolean, narysowane: (Boolean) -> Unit) {
    val zn = remember(z, pal, dark) { ZnakiLinii(z.view.context, z.view.resources.displayMetrics.density, dark, pal) }
    LaunchedEffect(z, lm, zn, pojazdy, kurs) { if (lm == null || lm.przebiegi.isEmpty()) { listOf("linie", "blade", "belka", "bloki").forEach { z.set(it, emptyList()) }; if (!kurs) z.set("przystL", emptyList()); narysowane(false); return@LaunchedEffect }   // (kurs na mapie rysuje swoje przystanki sam)
        val sygnal = Channel<Unit>(Channel.CONFLATED); var ruch = false; var u: Uklad? = null; var obrot = -1e9; var miejsca = emptyMap<String, Int>()
        val a = MapLibreMap.OnCameraMoveStartedListener { ruch = true }; val b = MapLibreMap.OnCameraMoveListener { sygnal.trySend(Unit) }; val c = MapLibreMap.OnCameraIdleListener { ruch = false; sygnal.trySend(Unit) }
        z.map.addOnCameraMoveStartedListener(a); z.map.addOnCameraMoveListener(b); z.map.addOnCameraIdleListener(c); sygnal.trySend(Unit)
        try { for (x in sygnal) { val cam = z.map.cameraPosition; val k = lm.rzut.k(cam.zoom); val w = z.widok(0); val x0 = lm.rzut.x(w[0]); val x1 = lm.rzut.x(w[2]); val y0 = lm.rzut.y(w[3]); val y1 = lm.rzut.y(w[1]); if (!(x1 > x0) || !(y1 > y0)) continue; val q = u; val rusza = ruch
                if (q != null) { val o = q.win; val mx = (x1 - x0) * .04; val my = (y1 - y0) * .04; if (x0 - mx >= o[0] && y0 - my >= o[1] && x1 + mx <= o[0] + o[2] && y1 + my <= o[1] + o[3] && Math.abs(k / q.k - 1) < (if (rusza) .08 else 2e-4) && (rusza || Math.abs(cam.bearing - obrot) < .5)) continue }
                val okno = doubleArrayOf(x0 - (x1 - x0) * .6, y0 - (y1 - y0) * .6, (x1 - x0) * 2.2, (y1 - y0) * 2.2); val kat = -cam.bearing
                val r = withContext(Dispatchers.Default) { val n = lm.wiazki.geo(k, okno, q?.lv); Rysunek2(n, lm, cam.zoom, lm.znaki(n, kat, zn.mierz, miejsca, pojazdy), pojazdy) }
                u = r.u; obrot = cam.bearing; miejsca = r.znaki.mapNotNull { p -> p.blok?.let { p.nazwa to it[4].toInt() } }.toMap()
                r.obrazy.forEach { (n, f) -> z.obrazek(n) { f(zn) } }; z.set("linie", r.linie); z.set("blade", r.blade); z.set("belka", r.belka); z.set("bloki", r.bloki); z.set("przystL", r.kropki); narysowane(true) } }
        finally { z.map.removeOnCameraMoveStartedListener(a); z.map.removeOnCameraMoveListener(b); z.map.removeOnCameraIdleListener(c) } } }

/** nazwa rysunku przystanku na linii */
fun nazwaKropki(kolor: String, kraniec: Boolean, strzalka: Boolean) = "l$kolor${if (kraniec) "k" else ""}${if (strzalka) "s" else ""}"

/** Gotowe obiekty mapy dla jednego układu (liczone w tle). Szerokość linii zapisana przy każdej z nich dla powiększenia układu – w trakcie gestu rośnie razem z mapą, więc linie dalej przylegają. */
private class Rysunek2(val u: Uklad, lm: LinieMapy, zoom: Double, val znaki: List<ZnakPrzyst>, pojazdy: Boolean) { val linie = ArrayList<Feature>(); val blade = ArrayList<Feature>(); val belka = ArrayList<Feature>(); val bloki = ArrayList<Feature>(); val kropki = ArrayList<Feature>(); val obrazy = LinkedHashMap<String, (ZnakiLinii) -> Bitmap>()
    init { val rz = lm.rzut; val w = LinieMapy.PAR_W * Math.pow(2.0, -zoom); fun p(x: Double, y: Double) = Point.fromLngLat(rz.lon(x), rz.lat(y))
        val wiele = lm.przebiegi.filter { !it.pale }.map { it.g }.distinct().size > 1
        fun ln(f: FloatArray) = List(f.size / 2) { p(u.ox + f[2 * it] * u.k, u.oy + f[2 * it + 1] * u.k) }
        Wiazki.kolejnosc(lm.przebiegi).forEach { i -> val q: ParLine = lm.przebiegi[i]; val l = u.kreski[i] ?: return@forEach; val o = props("c" to q.g.substringBefore('|'), "w" to w); if (wiele && !q.pale) o.addProperty("u", true); (if (q.pale) blade else linie).add(Feature.fromGeometry(MultiLineString.fromLngLats(l.map { ln(it.p) }), o)) }
        znaki.asReversed().forEach { z -> val b = z.belka
            if (b != null) { val d = Math.hypot(b[2] - b[0], b[3] - b[1]); val e = if (d > 0) LinieMapy.BELKA / 2 / d else 0.0; val x = b[2] - b[0]; val y = b[3] - b[1]; belka.add(Feature.fromGeometry(LineString.fromLngLats(listOf(p(z.x + (b[0] + x * e) * u.k, z.y + (b[1] + y * e) * u.k), p(z.x + (b[2] - x * e) * u.k, z.y + (b[3] - y * e) * u.k))), props("w" to w))) }
            else { val n = nazwaKropki(z.kolor, z.kraniec, z.kat != null); obrazy[n] = { it.znak(z.kolor, z.kraniec, z.kat != null) }; val o: JsonObject = props("i" to n, "id" to z.id); z.kat?.let { o.addProperty("a", it) }; if (z.blok == null && !pojazdy && !z.kraniec) o.addProperty("n", z.nazwa); kropki.add(Feature.fromGeometry(p(z.x, z.y), o)) }
            z.blok?.let { m -> val n = "b" + z.nazwa + z.wiersze.joinToString("/") { l -> l.joinToString(",") { (r, v) -> r.id + (if (v) "~" else "") } } + (if (z.kraniec) "" else "-"); obrazy[n] = { it.blok(z) }; val o = props("i" to n, "id" to z.id, "w" to (if (z.belka != null) 0 else 1)); o.add("o", JsonArray().apply { add(m[0] - ZnakiLinii.ZAPAS); add(m[1] - ZnakiLinii.ZAPAS) }); bloki.add(Feature.fromGeometry(p(z.x, z.y), o)) } } } }

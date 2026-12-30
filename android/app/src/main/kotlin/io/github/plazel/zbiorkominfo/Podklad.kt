package io.github.plazel.zbiorkominfo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.content.res.ResourcesCompat
import io.github.plazel.zbiorkominfo.core.Kafelek
import io.github.plazel.zbiorkominfo.core.Kafelki
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow

/** Podkład mapki okolicy: jeden obraz rysowany z kafelków poza głównym wątkiem, w kolorach dużej mapy (assets/mapa_*.json) – bez uruchamiania drugiej mapy. */
private class Barwy(val tlo: Int, val park: Int, val osiedle: Int, val las: Int, val woda: Int, val dom: Int, val obrys: Int, val sciezka: Int, val mala: Int, val brzeg: Int, val duza: Int, val tor: Int, val torS: Int, val napis: Int)
private val B_JASNE = Barwy(0xFFF2F3F0.toInt(), 0xFFE6E9E5.toInt(), 0xFFEDEEEA.toInt(), 0xFFDCE0DC.toInt(), 0xFFC2C8CA.toInt(), 0xFFEAEAE5.toInt(), 0xFFDBDBDA.toInt(), 0xFFEAEAEA.toInt(), 0xFFE0E0E0.toInt(), 0xFFD5D5D5.toInt(), -1, 0xFFDDDDDD.toInt(), 0xFFFAFAFA.toInt(), 0xFF7A828B.toInt())
private val B_CIEMNE = Barwy(0xFF0C0C0C.toInt(), 0xFF161616.toInt(), 0xFF0D0D0D.toInt(), 0xFF141414.toInt(), 0xFF1B1B1D.toInt(), 0xFF0A0A0A.toInt(), 0xFF1B1B1D.toInt(), 0xFF1B1B1D.toInt(), 0xFF181818.toInt(), 0xFF323232.toInt(), 0xFF121212.toInt(), 0xFF232323.toInt(), 0xFF0C0C0C.toInt(), 0xFF7F8994.toInt())
private val DUZE = setOf("motorway", "trunk", "primary", "secondary", "tertiary")

/** [zajete] – prostokąty (w dp) nazw i symboli przystanków, na których nie ma być nazw ulic; null – brak kafelków (bez połączenia). [Podklad.caly] = false: części kafelków nie udało się pobrać – trzeba spróbować jeszcze raz */
class Podklad(val b: Bitmap, val caly: Boolean)

suspend fun podklad(c: Context, dark: Boolean, g: Migawka, d: Float, zajete: List<FloatArray>, /** obrót, z jakim obraz będzie pokazany – nazwy ulic mają być wtedy do góry nogami jak najrzadziej */ obrot: Float = 0f): Podklad? = withContext(Dispatchers.IO) { if (g.w < 1 || g.h < 1) return@withContext null; val swiat = 512 * 2.0.pow(g.z); val sk = Kafelki(File(c.cacheDir, "mapka"), ADRES_KAFELKOW)
    val l = coroutineScope { Kafelki.zakres(g.lat, g.lon, g.w / swiat, g.h / swiat).map { (x, y) -> async { sk.kafelek(14, x, y) } }.awaitAll() }; if (l.all { it == null }) return@withContext null; sk.porzadek()
    withContext(Dispatchers.Default) { Podklad(rysuj(c, l.filterNotNull(), if (dark) B_CIEMNE else B_JASNE, g, d, swiat, zajete, obrot), l.none { it == null }) } }
var ADRES_KAFELKOW = BuildConfig.KAFELKI

private fun rysuj(c: Context, l: List<Kafelki.Kaf>, b: Barwy, g: Migawka, d: Float, swiat: Double, zajete: List<FloatArray>, obrot: Float): Bitmap { val o = Bitmap.createBitmap((g.w * d).toInt(), (g.h * d).toInt(), Bitmap.Config.ARGB_8888); val q = Canvas(o); q.drawColor(b.tlo)
    val bok = (swiat / 16384 * d).toFloat(); val f = Paint(Paint.ANTI_ALIAS_FLAG); val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    fun x0(k: Kafelki.Kaf) = ((k.x / 16384.0 - Kafelek.mx(g.lon)) * swiat * d + o.width / 2.0).toFloat()
    fun y0(k: Kafelki.Kaf) = ((k.y / 16384.0 - Kafelek.my(g.lat)) * swiat * d + o.height / 2.0).toFloat()
    fun sciezka(k: Kafelki.Kaf, w: Kafelek.Obiekt): Path = Path().apply { val e = bok / k.k.bok; val a = x0(k); val z = y0(k); w.czesci.forEach { t -> moveTo(a + t[0] * e, z + t[1] * e); for (i in 2 until t.size step 2) lineTo(a + t[i] * e, z + t[i + 1] * e); if (w.typ == 3) close() }; if (w.typ == 3) fillType = Path.FillType.EVEN_ODD }
    fun obszary(n: String, kolor: Int, obrys: Int = 0, tylko: (Kafelek.Obiekt) -> Boolean = { true }) = l.forEach { k -> q.save(); q.clipRect(x0(k), y0(k), x0(k) + bok, y0(k) + bok); f.color = kolor; k.k.warstwy[n].orEmpty().forEach { w -> if (w.typ == 3 && tylko(w)) { val p = sciezka(k, w); q.drawPath(p, f); if (obrys != 0) { s.color = obrys; s.strokeWidth = d * .8f; q.drawPath(p, s) } } }; q.restore() }
    /** szerokość linii w dp zależna od powiększenia – jak w stylu dużej mapy */ fun szer(b0: Double, z0: Double, a: Double, z1: Double, e: Double) = ((b0.pow(g.z - z0) - 1) / (b0.pow(z1 - z0) - 1) * (e - a) + a).toFloat()
    fun linie(n: String, kolor: Int, w: Float, przer: Boolean = false, tylko: (Kafelek.Obiekt) -> Boolean) { s.color = kolor; s.strokeWidth = w * d; if (przer) { s.strokeCap = Paint.Cap.BUTT; s.pathEffect = android.graphics.DashPathEffect(floatArrayOf(3 * w * d, 3 * w * d), 0f) }; l.forEach { k -> k.k.warstwy[n].orEmpty().forEach { if (it.typ == 2 && tylko(it)) q.drawPath(sciezka(k, it), s) } }; s.pathEffect = null; s.strokeCap = Paint.Cap.ROUND }
    obszary("landuse", b.osiedle) { it.klasa == "residential" }; obszary("landcover", b.las) { it.klasa == "wood" }; obszary("park", b.park); obszary("landuse", b.park) { it.klasa == "park" || it.klasa == "cemetery" }; obszary("water", b.woda) { !it.tunel }; linie("waterway", b.woda, 1.3f) { !it.tunel }; obszary("building", b.dom, b.obrys)
    val t = "transportation"; linie(t, b.sciezka, szer(1.2, 13.0, 1.0, 20.0, 10.0)) { it.klasa == "path" }; linie(t, b.mala, szer(1.55, 13.0, 1.8, 20.0, 20.0)) { it.klasa == "minor" || it.klasa == "service" || it.klasa == "track" }
    linie(t, b.brzeg, szer(1.3, 10.0, 3.0, 20.0, 23.0)) { it.klasa in DUZE }; linie(t, b.duza, szer(1.3, 10.0, 2.0, 20.0, 20.0)) { it.klasa in DUZE }; linie(t, b.tor, 3f) { it.klasa == "rail" && !it.boczny && !it.tunel }; linie(t, b.torS, 2f, true) { it.klasa == "rail" && !it.boczny && !it.tunel }
    // nazwy ulic wzdłuż najdłuższego prostego kawałka, każda raz
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(c, R.font.roboto_400); textSize = 10.5f * d; textAlign = Paint.Align.CENTER; color = b.napis }; val ob = Paint(p).apply { style = Paint.Style.STROKE; strokeWidth = 2.6f * d; strokeJoin = Paint.Join.ROUND; color = b.tlo }; val zaj = zajete.map { RectF(it[0] * d, it[1] * d, it[2] * d, it[3] * d) }.toMutableList()
    class Kaw(val n: String, val x: Float, val y: Float, val k: Float, val dl: Float, val w: Int); val kaw = ArrayList<Kaw>(); val caly = RectF(4 * d, 4 * d, o.width - 4 * d, o.height - 4 * d)
    l.forEach { k -> val e = bok / k.k.bok; k.k.warstwy["transportation_name"].orEmpty().forEach { w -> val n = w.nazwa ?: return@forEach; if (w.typ != 2 || w.klasa == "path" || w.klasa == "rail") return@forEach
        w.czesci.forEach { a -> var i = 0; while (i < a.size - 2) { val kat = atan2((a[i + 3] - a[i + 1]).toFloat(), (a[i + 2] - a[i]).toFloat()); var j = i + 2; while (j < a.size - 2 && Math.abs(Math.IEEEremainder((atan2((a[j + 3] - a[j + 1]).toFloat(), (a[j + 2] - a[j]).toFloat()) - kat).toDouble(), 2 * Math.PI)) < .16) j += 2
            val xa = x0(k) + a[i] * e; val ya = y0(k) + a[i + 1] * e; val xb = x0(k) + a[j] * e; val yb = y0(k) + a[j + 1] * e; var kk = Math.toDegrees(atan2(yb - ya, xb - xa).toDouble()).toFloat(); kk -= obrot; while (kk > 90) kk -= 180; while (kk < -90) kk += 180; kk += obrot; kaw.add(Kaw(n, (xa + xb) / 2, (ya + yb) / 2, kk, hypot(xb - xa, yb - ya), if (w.klasa in DUZE) 0 else 1)); i = j } } } }
    val byly = HashSet<String>(); kaw.sortedWith(compareBy({ it.w }, { -it.dl })).forEach { w -> if (w.n in byly) return@forEach; val tw = p.measureText(w.n); if (tw > w.dl * 1.05f) return@forEach; val r = Math.toRadians(w.k.toDouble()); val hx = (tw / 2 * Math.abs(Math.cos(r)) + 6 * d * Math.abs(Math.sin(r))).toFloat(); val hy = (tw / 2 * Math.abs(Math.sin(r)) + 6 * d * Math.abs(Math.cos(r))).toFloat(); val m = RectF(w.x - hx, w.y - hy, w.x + hx, w.y + hy)
        if (!caly.contains(m) || zaj.any { RectF.intersects(it, m) }) return@forEach; byly.add(w.n); zaj.add(m); q.save(); q.rotate(w.k, w.x, w.y); q.drawText(w.n, w.x, w.y + 3.6f * d, ob); q.drawText(w.n, w.x, w.y + 3.6f * d, p); q.restore() }
    return o }

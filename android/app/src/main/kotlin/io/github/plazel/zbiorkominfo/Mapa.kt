package io.github.plazel.zbiorkominfo

import androidx.activity.compose.BackHandler
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.gson.JsonObject
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.location.LocationComponentActivationOptions
import org.maplibre.android.location.modes.RenderMode
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.*
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import kotlin.math.pow

/** wybrana trasa zaznaczonej linii: wariant i kierunek (null – oba) */
data class WybranaTrasa(val wariant: Int = MapChoice.MAIN, val kierunek: Int? = null)
/** Widok mapy zapamiętany między przejściami: zaznaczone linie, przystanek, położenie widoku. */
class StanMapy { private var l by mutableStateOf<List<String>>(emptyList()); /** zaznaczone linie; odznaczona traci wybraną trasę */ var linie: List<String> get() = l; set(v) { if (v != l) { l = v; trasy = trasy.filterKeys { it in v }; if (otwarta !in v) otwarta = null } }
    /** trasy zaznaczonych linii inne niż podstawowa w obu kierunkach */ var trasy by mutableStateOf<Map<String, WybranaTrasa>>(emptyMap()); private set
    fun trasa(id: String) = trasy[id] ?: WybranaTrasa(); fun wybierz(id: String, t: WybranaTrasa) { trasy = if (t == WybranaTrasa()) trasy - id else trasy + (id to t) }
    /** linia, której ustawienia trasy są rozwinięte w panelu „Linie” */ var otwarta by mutableStateOf<String?>(null); private var p by mutableStateOf<StopSel?>(null); var przystanek: StopSel? get() = p; set(v) { if (v != p) { p = v; zWezla = null } }; /** przystanek węzła ze schematu, z którego są odjazdy w okienku (null – ze wszystkich) */ var zWezla by mutableStateOf<String?>(null); var kamera: CameraPosition? = null; var miasto: String? = null
    /** prośba o pokazanie: linie albo przystanek w całości na ekranie */
    var pokaz by mutableIntStateOf(0); var doPrzystanku by mutableStateOf<StopSel?>(null); /** miejsce do pokazania z bliska */ var miejsce: LatLng? = null; var caly by mutableStateOf(false)
    /** schemat w miejscu podkładu: jego położenie; spełniona prośba o pokazanie; „Pokaż całość” */ val schemat = StanSchematu(); var pokazane = 0; var calosc by mutableIntStateOf(0); var caloscZ = 0
    /** podkład „Schemat”, ale włączone pojazdy: chwilowo mapa z pojazdami, po ich wyłączeniu znów schemat (samego ustawienia podkładu to nie zmienia) */ var zamiast by mutableStateOf(false); /** okolica, którą było widać na schemacie – do pokazania na mapie; widok mapy tuż po tym (nieprzesunięta mapa = schemat wraca dokładnie tam, gdzie był) */ var okolica by mutableStateOf<List<LatLng>?>(null); var poSchemacie: CameraPosition? = null; /** kolejna próba wczytania schematu (po braku internetu) */ var proba by mutableIntStateOf(0) }
/** czy na mapie widać pojazdy */ val Stan.widacPojazdy: Boolean get() = if (podklad == "schemat" && mapa.zamiast) true else pojazdy
val Stan.mapa: StanMapy get() = MAPY.getOrPut(this) { StanMapy() }
private val MAPY = java.util.WeakHashMap<Stan, StanMapy>()

/** mapa należy do wybranego miasta: po zmianie miasta zaczyna się od nowa (także przed pierwszym otwarciem – prośba o pokazanie linii nie może przepaść) */
fun Stan.mapaMiasta() { val sm = mapa; if (sm.miasto != kod) { sm.miasto = kod; sm.schemat.zestaw = null; sm.linie = emptyList(); sm.przystanek = null; sm.doPrzystanku = null; sm.kamera = null; sm.miejsce = null; sm.zamiast = false; sm.okolica = null; sm.poSchemacie = null } }
fun Stan.mapaMiejsca(la: Double, lo: Double) { mapaMiasta(); mapa.przystanek = null; mapa.linie = emptyList(); mapa.doPrzystanku = null; mapa.miejsce = LatLng(la, lo); podklad = "mapa"; mapa.pokaz++; nav.idzW(Sekcja.MAPA, null) }
fun Stan.mapaLinii(ids: List<String>, przystanek: String? = null) { mapaMiasta(); mapa.linie = ids; mapa.przystanek = null; mapa.doPrzystanku = null; mapa.caly = false; mapa.pokaz++; nav.idzW(Sekcja.MAPA, null) }
fun Stan.mapaPrzystanku(st: StopSel) { mapaMiasta(); mapa.przystanek = st.copy(poles = emptyList()); mapa.linie = emptyList(); mapa.doPrzystanku = st; mapa.pokaz++; nav.idzW(Sekcja.MAPA, null) }

val KOL = mapOf<String, Long>("T" to 0xFFD71920, "A" to 0xFF2F63AD, "R" to 0xFF1D8A3E, "M" to 0xFF1565C0, "F" to 0xFF0277BD)
val IKONA = mapOf("T" to "tram", "A" to "bus", "R" to "rail", "M" to "metro", "F" to "ferry")
fun rodzaj(r: Route) = when { r.cat == "metro" -> "M"; r.t == "rail" -> "R"; r.t == "tram" || r.nt -> "T"; r.cat == "ferry" -> "F"; else -> "A" }

fun point(la: Double, lo: Double) = Point.fromLngLat(lo, la)
fun Shape.line(): LineString = LineString.fromLngLats(List(size) { Point.fromLngLat(lon(it), lat(it)) })
fun props(vararg p: Pair<String, Any>) = JsonObject().apply { p.forEach { (k, v) -> when (v) { is Number -> addProperty(k, v); is Boolean -> addProperty(k, v); else -> addProperty(k, v.toString()) } } }
/** źródła rysowane punkt w punkt (bez upraszczania) – linie obok siebie */ private val DOKLADNE = setOf("linie", "blade", "belka")
private val PUSTE: FeatureCollection = FeatureCollection.fromFeatures(emptyList<Feature>())

/** Symbole na mapie rysowane raz na rodzaj i kolor. */
class Obrazki(private val c: android.content.Context, private val d: Float) {
    private val waski = ResourcesCompat.getFont(c, R.font.roboto_condensed_600)
    private val PR = HashMap<String, Bitmap>()
    companion object { /** promień rogu symbolu przystanku względem boku: lekkie zaokrąglenie, symbol zostaje kwadratem */ const val ROG = .16f }
    fun przystanek(k: String, bok: Float = 21f): Bitmap = PR.getOrPut("$k$bok") { rysuj(k, bok) }
    private fun rysuj(k: String, bok: Float): Bitmap { val s = (bok * d).toInt(); val b = ImageBitmap(s, s); CanvasDrawScope().draw(Density(d), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(b), androidx.compose.ui.geometry.Size(s.toFloat(), s.toFloat())) { val rog = ROG * s; drawRoundRect(Color.White, cornerRadius = androidx.compose.ui.geometry.CornerRadius(rog)); val o = 1.2f * d; val kol = KOL[k]?.let { Color(it) } ?: Color(0xFF8A929B); drawRoundRect(kol, Offset(o, o), androidx.compose.ui.geometry.Size(s - 2 * o, s - 2 * o), androidx.compose.ui.geometry.CornerRadius(rog - o * .6f)); IKONA[k]?.let { ik -> with(Rysunek.of(c, ik)) { rysuj(Color.White, kol, 3 * d, 3 * d, s - 6 * d, 1.25f) } } }; return b.asAndroidBitmap() }
    /** pojazd: koło w kolorze linii z jej numerem; dłuższy numer – mniejszymi i węższymi cyframi */
    fun pojazd(n: String, kolor: Int, tekst: Int): Bitmap { val h = 25 * d; val b = Bitmap.createBitmap(h.toInt() + 2, h.toInt() + 2, Bitmap.Config.ARGB_8888); val q = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val x = h / 2 + 1; p.color = 0xFFFFFFFF.toInt(); q.drawCircle(x, x, h / 2, p); p.color = kolor; q.drawCircle(x, x, h / 2 - 1.6f * d, p)
        p.color = tekst; p.typeface = waski; p.textAlign = Paint.Align.CENTER; p.textSize = (if (n.length <= 2) 14f else if (n.length == 3) 12.5f else 11f) * d; val miejsce = h - (if (n.length <= 3) 4.6f else 5.4f) * d; val tw = p.measureText(n); if (tw > miejsce) { p.textScaleX = maxOf(.8f, miejsce / tw); val t2 = tw * p.textScaleX; if (t2 > miejsce) p.textSize *= miejsce / t2 }
        val m = p.fontMetrics; q.drawText(n, x, x - (m.ascent + m.descent) / 2, p); return b }
    /** przystanek nieobsługiwany na objeździe */
    fun krzyzyk(kolor: Int): Bitmap { val h = 20 * d; val b = Bitmap.createBitmap(h.toInt(), h.toInt(), Bitmap.Config.ARGB_8888); val q = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }; for ((kk, w) in listOf(0xFFFFFFFF.toInt() to 6.5f, kolor to 3.4f)) { p.color = kk; p.strokeWidth = w * d; val x = 5 * d; q.drawLine(x, x, h - x, h - x, p); q.drawLine(x, h - x, h - x, x, p) }; return b }
    /** numer brygady albo opóźnienie obok koła (z prawej albo z lewej); środek obrazka = środek pojazdu */
    fun brygada(n: String, kolor: Int, prawo: Boolean): Bitmap { val p = Paint(Paint.ANTI_ALIAS_FLAG); p.typeface = waski; p.textSize = 12f * d; val tw = p.measureText(n); val h = 17 * d; val w = 10.5f * d + tw + 6.5f * d; val b = Bitmap.createBitmap((2 * w).toInt() + 4, h.toInt() + 2, Bitmap.Config.ARGB_8888); val q = Canvas(b); val x = b.width / 2f; val r = if (prawo) RectF(x, 1f, x + w, h + 1) else RectF(x - w, 1f, x, h + 1)
        p.color = kolor; q.drawRoundRect(r, 4 * d, 4 * d, p); r.inset(1.3f * d, 1.3f * d); p.color = 0xFFFFFFFF.toInt(); q.drawRoundRect(r, 2.7f * d, 2.7f * d, p); p.color = 0xFF1F2A37.toInt(); p.textAlign = Paint.Align.CENTER; val m = p.fontMetrics; q.drawText(n, if (prawo) x + w - 3.9f * d - tw / 2 else x - w + 3.9f * d + tw / 2, b.height / 2f - (m.ascent + m.descent) / 2, p); return b }
    fun strzalka(kolor: Int): Bitmap { val s = (44 * d).toInt(); val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val q = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); val x = s / 2f; fun t(o: Float, k: Int) { p.color = k; val a = android.graphics.Path(); a.moveTo(x, (1.2f - o) * d + o * d); a.lineTo(x + (7f + o) * d, (11f + o) * d); a.lineTo(x - (7f + o) * d, (11f + o) * d); a.close(); q.drawPath(a, p) }; t(1.4f, 0xFFFFFFFF.toInt()); p.color = kolor; val a = android.graphics.Path(); a.moveTo(x, 3.2f * d); a.lineTo(x + 5.6f * d, 11f * d); a.lineTo(x - 5.6f * d, 11f * d); a.close(); q.drawPath(a, p); return b }
}

/** Uchwyt mapy: styl, źródła i warstwy; wszystkie zmiany treści przechodzą tędy. */
class MapaZi(val view: MapView, val map: MapLibreMap, val style: Style, val ob: Obrazki, dark: Boolean) {
    /** ostatnio narysowane położenia pojazdów */ val polozenia = HashMap<String, DoubleArray>()
    private val src = HashMap<String, GeoJsonSource>(); private val obr = HashSet<String>()
    fun set(n: String, l: List<Feature>) { src[n]?.setGeoJson(if (l.isEmpty()) PUSTE else FeatureCollection.fromFeatures(l)) }
    fun obrazek(n: String, f: () -> Bitmap) { if (obr.add(n)) style.addImage(n, f()) }
    init { listOf("linie", "blade", "belka", "bloki", "kurs", "przyst", "przystL", "poj", "wyb", "punkty", "trasa", "objazd", "objazdX").forEach { val s = GeoJsonSource(it, PUSTE, GeoJsonOptions().withTolerance(if (it in DOKLADNE) 0f else .375f).withSynchronousUpdate(it == "poj")); style.addSource(s); src[it] = s }; KOL.keys.forEach { k -> obrazek("s$k") { ob.przystanek(k) } }
        val napis = if (dark) "#e7ebf0" else "#1f2a37"; val tlo = if (dark) "#14181d" else "#ffffff"
        fun w(k: Float) = interpolate(linear(), zoom(), stop(9, literal(1.6f * k)), stop(12, literal(3.6f * k)), stop(15, literal(5f * k)))
        /* linie ułożone obok siebie: szerokość zapisana dla powiększenia układu, w trakcie gestu rośnie razem z mapą (do 2×); gdy nowy układ nie nadąża za przybliżaniem o kilka poziomów, dawny blednie. Wartości w całych poziomach – w takich liczy je silnik mapy. */
        val poziomy = 3..22; fun razy(z: Int) = product(get("w"), literal(2f.pow(z)))
        fun sk(k: Float) = interpolate(exponential(2f), zoom(), *Array(poziomy.count()) { val z = poziomy.first + it; stop(z, product(literal(k), max(literal(2.5f), min(literal(10f), razy(z))))) })
        fun kryje(k: Float) = interpolate(linear(), zoom(), *Array(poziomy.count()) { val z = poziomy.first + it; stop(z, product(literal(k), max(literal(0f), min(literal(1f), division(subtract(literal(20f), razy(z)), literal(11f)))))) })
        fun linia(n: String, s: String, vararg p: org.maplibre.android.style.layers.PropertyValue<*>) = style.addLayer(LineLayer(n, s).withProperties(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), *p))
        linia("blade", "blade", lineColor(toColor(get("c"))), lineWidth(sk(1f)), lineOpacity(kryje(.38f)))
        // pod wiązką te same linie odrobinę szersze: na styku dwóch linii nie prześwituje tło
        style.addLayer(LineLayer("linie0", "linie").withProperties(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), lineColor(toColor(get("c"))), lineWidth(sk(1.16f)), lineOpacity(kryje(1f))).withFilter(has("u"))); linia("linie", "linie", lineColor(toColor(get("c"))), lineWidth(sk(1f)), lineOpacity(kryje(1f)))
        // objazd: odcinek bez kursów szary, droga objazdu w kolorze linii z obwódką
        fun gr(a: Float) = interpolate(linear(), zoom(), stop(10, literal(a * .6f)), stop(14, literal(a)), stop(17, literal(a * 1.5f)))
        style.addLayer(LineLayer("objazd0", "objazd").withProperties(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), lineColor(if (dark) "#5b6572" else "#aab2bc"), lineWidth(gr(7f))).withFilter(eq(get("t"), literal(0))))
        style.addLayer(LineLayer("objazd1", "objazd").withProperties(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), lineColor(if (dark) "#ff6b61" else "#c4161c"), lineWidth(gr(11f))).withFilter(eq(get("t"), literal(1)))); style.addLayer(LineLayer("objazd2", "objazd").withProperties(lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND), lineColor(toColor(get("c"))), lineWidth(gr(5f))).withFilter(eq(get("t"), literal(1))))
        linia("belka0", "belka", lineColor("#1f2a37"), lineWidth(sk(2.4f)), lineOpacity(kryje(1f))); linia("belka", "belka", lineColor("#ffffff"), lineWidth(sk(1.4f)), lineOpacity(kryje(1f)))
        linia("trasa0", "trasa", lineColor(tlo), lineWidth(8f)); style.addLayer(LineLayer("trasaP", "trasa").withProperties(lineColor(if (dark) "#c3cad3" else "#5d6977"), lineWidth(3.5f), lineDasharray(arrayOf(.1f, 1.8f)), lineCap(Property.LINE_CAP_ROUND)).withFilter(eq(get("p"), literal(1)))); style.addLayer(LineLayer("trasa", "trasa").withProperties(lineColor(toColor(get("c"))), lineWidth(5.5f), lineCap(Property.LINE_CAP_ROUND), lineJoin(Property.LINE_JOIN_ROUND)).withFilter(neq(get("p"), literal(1))))
        linia("kurs0", "kurs", lineColor(tlo), lineWidth(w(1.6f))); linia("kurs", "kurs", lineColor(toColor(get("c"))), lineWidth(w(1.15f)))
        // przystanki: z daleka kropki, z bliska kwadraty z rysunkiem pojazdu; przejście jest płynne
        style.addLayer(CircleLayer("kropki", "przyst").withProperties(circleColor(toColor(get("c"))), circleRadius(interpolate(linear(), zoom(), stop(9, literal(1f)), stop(12, literal(2.2f)), stop(14.2f, literal(4.6f)))), circleStrokeColor(tlo), circleStrokeWidth(interpolate(linear(), zoom(), stop(11, literal(0f)), stop(13, literal(1f)))), circleOpacity(interpolate(linear(), zoom(), stop(14.2f, literal(1f)), stop(14.7f, literal(0f)))), circleStrokeOpacity(interpolate(linear(), zoom(), stop(14.2f, literal(1f)), stop(14.7f, literal(0f))))))
        style.addLayer(CircleLayer("wyb", "wyb").withProperties(circleColor("#ffe27a"), circleRadius(9f), circleStrokeColor("#1f2a37"), circleStrokeWidth(2.4f)))
        fun nazwy(n: String, s: String, od: Float) = style.addLayer(SymbolLayer(n, s).withProperties(textField(step(zoom(), get("n"), stop(15.4f, coalesce(get("nn"), get("n"))))), textFont(arrayOf("Noto Sans Regular")), textSize(interpolate(linear(), zoom(), stop(13, literal(11.5f)), stop(16, literal(14f)))), textVariableAnchor(arrayOf(Property.TEXT_ANCHOR_LEFT, Property.TEXT_ANCHOR_RIGHT, Property.TEXT_ANCHOR_TOP, Property.TEXT_ANCHOR_BOTTOM)), textRadialOffset(1.05f), textJustify(Property.TEXT_JUSTIFY_AUTO), textMaxWidth(9f), textColor(napis), textHaloColor(tlo), textHaloWidth(1.6f), textOptional(true)).apply { minZoom = od })
        nazwy("nazwy", "przyst", 14.6f); nazwy("nazwyL", "przystL", 10.5f); nazwy("nazwyW", "wyb", 3f)
        // przystanki na liniach: kółka i strzałki, nad nimi krańce z nazwą i znakami linii – w trakcie gestu znikają tam, gdzie zachodziłyby na siebie (nazwy omijają jedne i drugie)
        style.addLayer(SymbolLayer("przystL", "przystL").withProperties(iconImage(get("i")), iconRotate(coalesce(get("a"), literal(0f))), iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP), iconAllowOverlap(true), iconSize(interpolate(linear(), zoom(), stop(9, literal(.4f)), stop(11.5f, literal(.72f)), stop(13, literal(1f))))))
        obrazek("objX") { ob.krzyzyk(if (dark) 0xFFFF6B61.toInt() else 0xFFC4161C.toInt()) }; style.addLayer(SymbolLayer("objazdX", "objazdX").withProperties(iconImage("objX"), iconAllowOverlap(true), iconIgnorePlacement(true), iconSize(interpolate(linear(), zoom(), stop(10, literal(.45f)), stop(14, literal(1f))))))
        style.addLayer(SymbolLayer("bloki", "bloki").withProperties(iconImage(get("i")), iconAnchor(Property.ICON_ANCHOR_TOP_LEFT), iconOffset(get("o")), iconPadding(0f), symbolSortKey(get("w"))))
        // symbole nad nazwami: miejsca przydzielane są od najwyższej warstwy, więc nazwa nie stanie na symbolu sąsiedniego przystanku
        style.addLayer(SymbolLayer("symbole", "przyst").withProperties(iconImage(concat(literal("s"), get("k"))), iconAllowOverlap(true), iconSize(interpolate(linear(), zoom(), stop(14, literal(.45f)), stop(15.5f, literal(1f)))), iconOpacity(interpolate(linear(), zoom(), stop(14.1f, literal(0f)), stop(14.5f, literal(1f))))).apply { minZoom = 14f })
        style.addLayer(SymbolLayer("strz", "poj").withProperties(iconImage(get("a")), iconRotate(get("b")), iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP), iconAllowOverlap(true), iconIgnorePlacement(true), iconSize(interpolate(linear(), zoom(), stop(10.5f, literal(.4f)), stop(13.5f, literal(1f))))).withFilter(has("b")))
        style.addLayer(SymbolLayer("bryg", "poj").withProperties(iconImage(get("g")), iconAllowOverlap(true), iconIgnorePlacement(true), iconSize(interpolate(linear(), zoom(), stop(10.5f, literal(.4f)), stop(13.5f, literal(1f)))), iconOpacity(interpolate(linear(), zoom(), stop(11.5f, literal(0f)), stop(12.2f, literal(1f))))).withFilter(has("g")).apply { minZoom = 11.5f })
        style.addLayer(SymbolLayer("poj", "poj").withProperties(iconImage(get("i")), iconAllowOverlap(true), iconIgnorePlacement(true), iconSize(interpolate(linear(), zoom(), stop(10.5f, literal(.4f)), stop(13.5f, literal(1f))))))
        style.addLayer(CircleLayer("punkty", "punkty").withProperties(circleColor(toColor(get("c"))), circleRadius(get("r")), circleStrokeColor("#ffffff"), circleStrokeWidth(2f))); style.addLayer(SymbolLayer("punktyN", "punkty").withProperties(textField(get("t")), textFont(arrayOf("Noto Sans Bold")), textSize(12f), textColor("#ffffff"), textAllowOverlap(true), textIgnorePlacement(true)))
    }
    private val d = view.resources.displayMetrics.density
    fun dp(x: Int) = (x * d).toInt()
    fun pokaz(pts: List<LatLng>, dol: Int = 0, animuj: Boolean = true, maxZ: Double = 15.5, gora: Int = 0) { if (pts.isEmpty()) return; val m = (34 * d).toInt(); if (pts.distinct().size < 2) return najedz(pts[0], maxZ, dol, if (animuj) 550 else 0)
        val b = LatLngBounds.Builder().includes(pts).build(); val q = map.getCameraForLatLngBounds(b, intArrayOf(m, m + gora, m, m + dol)) ?: return; if (q.zoom > maxZ) return najedz(b.center, maxZ, dol, if (animuj) 550 else 0); val u = CameraUpdateFactory.newCameraPosition(q)
        if (animuj) map.animateCamera(u, 550) else map.moveCamera(u) }
    /** punkt na środku widocznej części mapy: nad panelem o wysokości [dol] pikseli */
    /** środek widoku, przy którym punkt [p] stoi na środku części mapy nad panelem */ fun srodek(p: LatLng, zoom: Double, dol: Int): LatLng { val y = Kafelek.my(p.latitude) + dol / 2.0 / d / (512 * 2.0.pow(zoom)); return LatLng(Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(Math.PI * (1 - 2 * y)))), p.longitude) }
    fun najedz(p: LatLng, zoom: Double, dol: Int, ms: Int) { val u = CameraUpdateFactory.newLatLngZoom(srodek(p, zoom, dol), zoom); if (ms > 0) map.animateCamera(u, ms) else map.moveCamera(u) }
    /** zachód, południe, wschód, północ widocznej części mapy (bez panelu) */
    fun widok(dol: Int): DoubleArray { val r = map.projection; val a = listOf(PointF(0f, 0f), PointF(view.width.toFloat(), 0f), PointF(0f, (view.height - dol).toFloat()), PointF(view.width.toFloat(), (view.height - dol).toFloat())).map { r.fromScreenLocation(it) }; return doubleArrayOf(a.minOf { it.longitude }, a.minOf { it.latitude }, a.maxOf { it.longitude }, a.maxOf { it.latitude }) }
    fun trafione(p: PointF, r: Float, vararg w: String): List<Feature> = map.queryRenderedFeatures(RectF(p.x - r * d, p.y - r * d, p.x + r * d, p.y + r * d), *w)
}

/** Sam widok mapy z podkładem OpenStreetMap; gotowa mapa trafia do [gotowa]. W testach zrzutów – szare tło. */
@Composable
fun WidokMapy(modifier: Modifier, start: CameraPosition?, gotowa: (MapaZi?) -> Unit) { val c = LocalContext.current; val dark = Zi.k.dark; val o = LocalLifecycleOwner.current
    if (LocalInspectionMode.current || BEZ_MAPY) { Spacer(modifier.background(if (dark) Color(0xFF1A1E23) else Color(0xFFE9ECEF))); return }
    key(dark) { val view = remember { MapLibre.getInstance(c); MapView(c, MapLibreMapOptions.createFromAttributes(c).textureMode(false).attributionEnabled(false).logoEnabled(false).compassGravity(Gravity.TOP or Gravity.START).foregroundLoadColor(if (dark) 0xFF1A1E23.toInt() else 0xFFF2F3F0.toInt()).apply { start?.let { camera(it) } }).apply { onCreate(null); przesuwanie() } }
        DisposableEffect(o) { val ob = LifecycleEventObserver { _, e -> when (e) { Lifecycle.Event.ON_START -> view.onStart(); Lifecycle.Event.ON_RESUME -> view.onResume(); Lifecycle.Event.ON_PAUSE -> view.onPause(); Lifecycle.Event.ON_STOP -> view.onStop(); else -> {} } }; o.lifecycle.addObserver(ob)
            onDispose { o.lifecycle.removeObserver(ob); gotowa(null); view.onPause(); view.onStop(); view.onDestroy() } }
        val dn = LocalDensity.current.density
        LaunchedEffect(view) { view.getMapAsync { m -> m.uiSettings.apply { isAttributionEnabled = false; isLogoEnabled = false; isTiltGesturesEnabled = false; val g = (12 * dn).toInt(); setCompassMargins(g, g, 0, 0) }; m.setMinZoomPreference(7.0); m.setMaxZoomPreference(18.5)
            m.setStyle(Style.Builder().fromJson(stylMapy(c, dark))) { s -> gotowa(MapaZi(view, m, s, Obrazki(c, dn), dark)) } } }
        AndroidView({ view }, modifier) } }
fun stylMapy(c: android.content.Context, dark: Boolean) = c.assets.open(if (dark) "mapa_ciemna.json" else "mapa_jasna.json").bufferedReader().use { it.readText() }.replace("https://tiles.openfreemap.org", BuildConfig.KAFELKI)
var BEZ_MAPY = false
/** przeciąganie po mapie należy do mapy – bez tego ruch w bok przejąłby ekran (Powloka) */
@android.annotation.SuppressLint("ClickableViewAccessibility")
private fun MapView.przesuwanie() = setOnTouchListener { v, e -> if (e.actionMasked == android.view.MotionEvent.ACTION_DOWN) v.parent?.requestDisallowInterceptTouchEvent(true); false }

/** Źródła mapy pod szarym „i” w prawym dolnym rogu. */
@Composable
fun BoxScope.ZrodlaMapy(dol: androidx.compose.ui.unit.Dp, dodatek: String? = null, zrodlo: String = "Podkład: OpenFreeMap © OpenMapTiles, dane © autorzy OpenStreetMap", /** odsunięcie od prawej krawędzi, gdy panel sięga pod przyciski mapy */ bok: androidx.compose.ui.unit.Dp = 10.dp) { var open by remember { mutableStateOf(false) }; val k = Zi.k; val uri = androidx.compose.ui.platform.LocalUriHandler.current
    Column(Modifier.align(Alignment.BottomEnd).padding(end = bok, bottom = dol + 10.dp), Arrangement.spacedBy(6.dp), Alignment.End) {
        if (open) Column(Modifier.widthIn(max = 280.dp).rog().background(k.bg).ramka(k.line).padding(12.dp, 10.dp), Arrangement.spacedBy(6.dp)) { if (dodatek != null) T(dodatek, size = 13.sp); T(zrodlo, Modifier.dotyk { runCatching { uri.openUri("https://www.openstreetmap.org/copyright") } }, 13.sp) }
        Box(Modifier.size(30.dp).rog().background(k.bg.copy(alpha = .72f)).semantics { contentDescription = "Źródła danych" }.dotyk { open = !open }, Alignment.Center) { Ikona("info", 18.dp, k.muted) } } }

private fun kolorOp(d: Int?): Int = (when { d == null -> 0xFF8A9099; d > 1200 -> 0xFF111111; d > 600 -> 0xFF9B1C1C; d > 300 -> 0xFFEF4444; d > -60 -> 0xFF2E9E44; else -> 0xFF4FC3F7 }).toInt()

@Composable
fun Mapa(s: Stan, widac: Boolean) { val m = s.miasto; if (m == null) { Srodek { if (s.brak) Pusto("Brak połączenia z internetem", ikona = "uwaga") else Wczytywanie() }; return }
    val sm = s.mapa; s.mapaMiasta()
    val kurs = s.nav.kurs; val c = LocalContext.current; val k = Zi.k; var mz by remember { mutableStateOf<MapaZi?>(null) }; val ge by produceState<MapData?>(null, m) { value = withContext(Dispatchers.IO) { m.mapa } }
    val dn = LocalDensity.current
    val gora = WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding(); BackHandler(widac && kurs == null && sm.przystanek != null && !s.nav.zTresci) { sm.przystanek = null }
    BoxWithConstraints(Modifier.fillMaxSize()) { val h = maxHeight - gora; var panelH by remember { mutableStateOf(56.dp) }; val bok = maxWidth >= SZEROKO; val szer = minOf(maxWidth * .38f, 390.dp)
      val sch = if (kurs == null) wybranySchemat(s, m) else null; val maSchemat by produceState(false, m) { value = withContext(Dispatchers.IO) { m.spisSchematow }?.zestawy(m.kod)?.isNotEmpty() == true }
      Box(Modifier.fillMaxSize().padding(start = if (bok) szer else 0.dp)) {
        val srodek = m.srodek
        var mapaByla by remember { mutableStateOf(false) }; if (sch == null) mapaByla = true   // (mapa pod schematem zostaje, jeśli już była – powrót do niej od razu)
        if (mapaByla) WidokMapy(Modifier.fillMaxSize(), sm.kamera ?: CameraPosition.Builder().target(LatLng(srodek[0], srodek[1])).zoom(11.2).build()) { mz = it }
        if (kurs != null) DaneKursu(m, kurs); val z = mz
        if (sch != null) { if (sch.sch == null) Srodek(Modifier.fillMaxSize().background(k.bg)) { Wczytywanie() } else WidokSchematu(s, m, sch.sch, sm.schemat, sch.zmiana, panelH.value, gora.value) }
        else if (z != null) { DisposableEffect(z) { val l = MapLibreMap.OnCameraIdleListener { sm.kamera = z.map.cameraPosition }; z.map.addOnCameraIdleListener(l); onDispose { sm.kamera = runCatching { z.map.cameraPosition }.getOrNull() ?: sm.kamera; z.map.removeOnCameraIdleListener(l) } }
            Tresc(s, m, z, ge, kurs, with(dn) { panelH.roundToPx() }) }
        if (z != null) LaunchedEffect(z, gora) { with(dn) { val g = 12.dp.roundToPx(); z.map.uiSettings.setCompassMargins(g, g + gora.roundToPx(), 0, 0) } }
        // pod zegarem i ikonami systemu mapa przygaszona, żeby były czytelne
        Spacer(Modifier.fillMaxWidth().height(gora).background(k.bg.copy(alpha = .72f)))
        // przyciski
        val zak = rememberCoroutineScope(); var doMnie by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }; val zgoda = zgodaNaPolozenie { if (it) z?.let { q -> doMnie = zak.launch { q.doMnie(c, with(dn) { panelH.roundToPx() }) } } }
        // śledzony kurs: bez położenia użytkownika (wraca po zamknięciu kursu), a rozpoczęte szukanie położenia nie odciąga mapy od pojazdu
        if (z != null) LaunchedEffect(z, kurs != null) { if (kurs != null) { doMnie?.cancel(); z.bezMnie() } else if (maZgode(c)) z.moje(c) }
        if (kurs == null) Column(Modifier.align(Alignment.TopEnd).padding(top = gora).padding(10.dp).rog().background(k.bg).ramka(k.line)) {
            val okolica = { sm.okolica = sch?.sch?.let { x -> sm.schemat.okolica(x, m, (if (bok) this@BoxWithConstraints.maxWidth - szer else this@BoxWithConstraints.maxWidth).value, this@BoxWithConstraints.maxHeight.value, panelH.value, gora.value) } }
            // mapa albo schemat – to samo miejsce na jednym i na drugim
            if (maSchemat) Przycisk("schemat", "Schemat", on = sch != null) { if (sch != null) { okolica(); s.podklad = "mapa" } else { sm.proba++; /* „Pokaż na mapie” już spełnione – inaczej linia, której nie ma na schematach, od razu przywracałaby mapę */ sm.pokazane = sm.pokaz; s.podklad = "schemat" }; sm.zamiast = false }
            if (m.live.vehiclesAny) Przycisk("bus", "Pojazdy", on = s.widacPojazdy && sch == null) { if (sch != null) { okolica(); sm.zamiast = true } else if (sm.zamiast && s.podklad == "schemat") sm.zamiast = false else s.pojazdy = !s.pojazdy }
            Przycisk("calosc", "Pokaż całość") { if (sch != null) sm.calosc++ else z?.let { q -> val p = if (sm.linie.isNotEmpty() && ge != null) sm.linie.flatMap { id -> ge!!.lines[id]?.shapes.orEmpty().flatMap { g -> List(g.size) { LatLng(g.lat(it), g.lon(it)) } } } else m.zasieg; q.pokaz(p, with(dn) { panelH.roundToPx() }, gora = with(dn) { gora.roundToPx() }) } }
            if (sch == null) Przycisk("namierz", "Moje położenie", on = false) { zgoda() } }
        val zb = if (kurs == null && this@BoxWithConstraints.maxHeight - gora - panelH < 200.dp) 64.dp else 10.dp
        if (sch != null) ZrodlaMapy(panelH, zrodlo = "Mapa: © autorzy OpenStreetMap", bok = zb) else ZrodlaMapy(panelH, bok = zb, dodatek = if (s.widacPojazdy && !m.live.vehiclesLive || kurs?.veh?.est == true) "Położenia pojazdów są szacowane na podstawie rozkładu jazdy." else if (s.widacPojazdy) "Położenia pojazdów: ${zrodloPojazdow(m.kod)}" else null)
      }
      CompositionLocalProvider(LocalBok provides bok) { Box(if (bok) Modifier.width(szer).fillMaxHeight().background(k.bg).padding(top = gora) else Modifier.fillMaxSize()) { when { kurs != null -> PanelKursu(s, m, kurs, h) { panelH = it }; sm.przystanek != null -> PanelPrzystanku(s, m, sm.przystanek!!.let { p -> remember(m, sch?.sch, p) { m.wezel(sch?.sch, p) } }, h) { panelH = it }; else -> PanelLinii(s, m, h, if (sch != null) null else ge, { r -> sch?.sch != null && !sch.jest(r) }) { panelH = it } } } }
    } }

private fun zrodloPojazdow(c: String) = when (c) { in TRI_CITIES -> "ZTM Gdańsk (ckan.multimediagdansk.pl), zbiorkom.live"; in Feeds.ZB -> "zbiorkom.live"; else -> "otwarte dane przewoźnika" }

/** kierunki i warianty linii do wyboru na mapie */
fun wyborTrasy(s: Stan, m: Miasto, ge: MapData?, id: String): MapChoice? = ge?.lines?.get(id)?.let { MapChoice(it, { x -> m.ix.stops[x]?.name ?: "?" }, s.bezZajezdni, s.nerdy) }

/** środek miasta: mediana położeń przystanków miejskich */
fun Miasto.liczZasieg(): List<LatLng> { val a = if (kod == "all") setOf("gda", "sop", "gdy") else setOf(kod); val l = ix.stops.values.filter { it.area in a && it.lat != 0.0 }; if (l.isEmpty()) return emptyList(); val la = l.map { it.lat }.sorted(); val lo = l.map { it.lon }.sorted(); 
    fun q(x: List<Double>, p: Double) = x[((x.size - 1) * p).toInt()]
    return listOf(LatLng(q(la, .04), q(lo, .04)), LatLng(q(la, .96), q(lo, .96))) }
fun Miasto.liczSrodek(): DoubleArray { val a = if (kod == "all") setOf("gda", "sop", "gdy") else setOf(kod); val l = ix.stops.values.filter { it.area in a && it.lat != 0.0 }.ifEmpty { ix.stops.values.filter { it.lat != 0.0 } }; val la = l.map { it.lat }.sorted(); val lo = l.map { it.lon }.sorted(); return doubleArrayOf(la[la.size / 2], lo[lo.size / 2]) }

@android.annotation.SuppressLint("MissingPermission")
private fun MapaZi.moje(c: android.content.Context) { runCatching { val l = map.locationComponent; if (!l.isLocationComponentActivated) l.activateLocationComponent(LocationComponentActivationOptions.builder(c, style).useDefaultLocationEngine(true).build()); l.isLocationComponentEnabled = true; l.renderMode = RenderMode.COMPASS } }
@android.annotation.SuppressLint("MissingPermission")
private fun MapaZi.bezMnie() { runCatching { val l = map.locationComponent; if (l.isLocationComponentActivated) l.isLocationComponentEnabled = false } }
/** pokazuje położenie; tuż po zgodzie jeszcze go nie ma – czeka na pierwszy odczyt */
@android.annotation.SuppressLint("MissingPermission")
private suspend fun MapaZi.doMnie(c: android.content.Context, dol: Int) { moje(c); val p = runCatching { map.locationComponent.lastKnownLocation }.getOrNull()?.let { LatLng(it.latitude, it.longitude) } ?: withTimeoutOrNull(15000) { polozenia(c, 1000).first() }?.let { LatLng(it.lat, it.lon) } ?: return; najedz(p, maxOf(15.0, map.cameraPosition.zoom), dol, 700) }

/** czy odcinek przechodzi przez prostokąt [o] (także bez punktu w środku) */
internal fun przecina(o: DoubleArray, x1: Double, y1: Double, x2: Double, y2: Double): Boolean { var a = 0.0; var b = 1.0; val dx = x2 - x1; val dy = y2 - y1
    for ((p, q) in listOf(-dx to x1 - o[0], dx to o[2] - x1, -dy to y1 - o[1], dy to o[3] - y1)) { if (p == 0.0) { if (q < 0) return false } else { val t = q / p; if (p < 0) a = maxOf(a, t) else b = minOf(b, t); if (a > b) return false } }; return true }

/** Treść mapy: linie, przystanki, pojazdy, śledzony kurs, dotknięcia. */
@Composable
private fun Tresc(s: Stan, m: Miasto, z: MapaZi, ge: MapData?, kurs: Ekran.Kurs?, dol: Int) { val sm = s.mapa; val dark = Zi.k.dark
    // linie zaznaczone albo przejeżdżające przez dotknięty przystanek
    val linie = remember(sm.linie, sm.przystanek, m, kurs, ge) { if (kurs != null) emptyList() else if (sm.linie.isNotEmpty()) sm.linie.mapNotNull { m.ix.byId[it] } else sm.przystanek?.let { p -> val ids = m.slupki(p); m.bo.routesAt(p.name).filter { r -> ge?.lines?.get(r.id)?.stopIds?.any { it in ids } == true } }.orEmpty() }
    val trasy = remember(ge, linie, sm.trasy, s.nerdy, s.bezZajezdni) { if (sm.linie.isEmpty()) emptyMap() else linie.filter { linie.size == 1 || it.id in sm.trasy }.mapNotNull { r -> wyborTrasy(s, m, ge, r.id)?.takeIf { it.jest }?.let { w -> val t = sm.trasa(r.id); r.id to w.trasa(t.wariant, t.kierunek) } }.toMap() }
    // linie obok siebie z przystankami na nich (LinieNaMapie.kt); zwykłe przystanki tylko wtedy, gdy nic nie jest zaznaczone
    val dotkniety = if (sm.linie.isEmpty()) sm.przystanek else null
    val lm by produceState<LinieMapy?>(null, ge, linie, trasy, dotkniety, s.bezWariantow, s.bezZajezdni, s.nerdy, s.scalaj, dark, m) { val g = ge; value = if (g == null || linie.isEmpty()) null else withContext(Dispatchers.Default) { val st = { id: String -> m.ix.stops[id] }
        val rz = Rzut(m.srodek[0]); LinieMapy(linie.filter { it.id in g.lines }.map { r -> g.linia(r, kolorTrasy(r, m.pal, dark), trasy[r.id], s.bezWariantow, s.bezZajezdni, s.nerdy, rz.takeIf { s.scalaj && linie.size == 1 && dotkniety == null }, st) }, rz, st, dotkniety?.let { m.slupki(it) }.orEmpty(), m.kolejnosc) } }
    var narysowane by remember(z) { mutableStateOf(false) }
    LinieZaznaczone(z, lm.takeIf { linie.isNotEmpty() }, m.pal, dark, s.widacPojazdy, kurs != null) { narysowane = it }   // (zwykłe przystanki zostają, dopóki linie nie są gotowe)
    // przystanek dotknięty w miejscu, które zasłonił panel: mapa odsuwa się tak, by było go widać
    val dolT by rememberUpdatedState(dol)
    LaunchedEffect(z, sm.przystanek, kurs) { val p = sm.przystanek ?: return@LaunchedEffect; if (kurs != null || sm.pokaz != z.pokazano) return@LaunchedEffect; kotlinx.coroutines.delay(380); val l = m.bo.stopsNamed(p.name).filter { m.bo.accepts(p, it) && it.lat != 0.0 }; if (l.isEmpty()) return@LaunchedEffect; val o = z.widok(dolT + z.dp(26)); val la = l.map { it.lat }.average(); val lo = l.map { it.lon }.average()
        if (la < o[1] || la > o[3] || lo < o[0] || lo > o[2]) z.najedz(LatLng(la, lo), z.map.cameraPosition.zoom, dolT, 450) }
    ObjazdNaMapie(s, m, z, ge, if (kurs != null) listOfNotNull(kurs.stan().run?.r) else if (sm.linie.isEmpty()) emptyList() else linie, if (kurs != null) kurs.stan().run?.let { mapOf(it.r.id to it.di) }.orEmpty() else sm.trasy.mapValues { it.value.kierunek })
    LaunchedEffect(z, narysowane, m, kurs, ge) { z.set("przyst", withContext(Dispatchers.Default) { if (kurs != null || narysowane) emptyList() else m.przystankiMapy(ge) }) }
    LaunchedEffect(z, sm.przystanek, kurs, linie.isEmpty()) { z.set("wyb", if (kurs != null || linie.isNotEmpty()) emptyList() else sm.przystanek?.let { p -> m.bo.stopsNamed(p.name).filter { m.bo.accepts(p, it) && it.lat != 0.0 }.map { Feature.fromGeometry(point(it.lat, it.lon), props("n" to it.pole)) } }.orEmpty()) }
    // linie zaznaczone na liście: mapa rusza tylko wtedy, gdy żadnej z nich nie widać (jak mapFitIfOut na stronie)
    var byly by remember(z) { mutableStateOf(sm.linie) }
    LaunchedEffect(z, ge, sm.linie) { val g = ge ?: return@LaunchedEffect; val nowe = sm.linie - byly.toSet(); byly = sm.linie; if (nowe.isEmpty() || z.pokazano != sm.pokaz && sm.pokaz > 0) return@LaunchedEffect
        val q = nowe.flatMap { g.lines[it]?.shapes.orEmpty() }; val o = z.widok(dol); if (withContext(Dispatchers.Default) { q.any { w -> (1 until w.size).any { i -> przecina(o, w.lon(i - 1), w.lat(i - 1), w.lon(i), w.lat(i)) } } }) return@LaunchedEffect
        z.pokaz(q.flatMap { w -> List(w.size) { LatLng(w.lat(it), w.lon(it)) } }, dol) }
    // wybrany wariant albo kierunek poza widokiem: mapa pokazuje go w całości
    var bylyTrasy by remember(z) { mutableStateOf(sm.trasy) }
    LaunchedEffect(z, sm.trasy) { val p = bylyTrasy; bylyTrasy = sm.trasy; val t = sm.trasy.entries.firstOrNull { p[it.key] != it.value }?.let { trasy[it.key] } ?: return@LaunchedEffect; val o = z.widok(dol)
        if (t.shapes.none { w -> (1 until w.size).any { i -> przecina(o, w.lon(i - 1), w.lat(i - 1), w.lon(i), w.lat(i)) } }) z.pokaz(t.shapes.flatMap { w -> List(w.size) { LatLng(w.lat(it), w.lon(it)) } }, dol) }
    // pojazdy włączone na schemacie: mapa pokazuje to samo miejsce
    LaunchedEffect(z, sm.okolica) { val p = sm.okolica ?: return@LaunchedEffect; sm.okolica = null; if (sm.pokazane == sm.pokaz) z.pokazano = sm.pokaz; z.pokaz(p, dol, animuj = false, maxZ = 15.0); sm.kamera = z.map.cameraPosition; sm.poSchemacie = sm.kamera }
    LaunchedEffect(z, ge, sm.pokaz) { if (sm.pokaz == 0 || z.pokazano == sm.pokaz) return@LaunchedEffect; val p = sm.doPrzystanku; sm.miejsce?.let { q -> z.pokazano = sm.pokaz; sm.miejsce = null; z.pokaz(listOf(q), dol, maxZ = 15.5); return@LaunchedEffect }
        if (p != null) { z.pokazano = sm.pokaz; val l = m.bo.stopsNamed(p.name).filter { m.bo.accepts(p, it) && it.lat != 0.0 }; z.pokaz(l.map { LatLng(it.lat, it.lon) }, dol, maxZ = 16.0) }
        else if (sm.linie.isNotEmpty()) { val g = ge ?: return@LaunchedEffect; z.pokazano = sm.pokaz; z.pokaz(sm.linie.flatMap { id -> g.lines[id]?.shapes.orEmpty().flatMap { q -> List(q.size) { LatLng(q.lat(it), q.lon(it)) } } }, dol) } }
    // pojazdy
    var poj by remember { mutableStateOf<List<Vehicle>>(emptyList()) }; val pokazPoj = s.widacPojazdy && kurs == null
    if (pokazPoj) CoCzas(if (m.live.vehiclesLive) 8000 else 5000, z, m) { withContext(Dispatchers.IO) { runCatching { m.live.vehicles() }.getOrNull() }?.let { poj = it } } else LaunchedEffect(z) { poj = emptyList() }
    LaunchedEffect(z, pokazPoj) { if (!pokazPoj) { z.polozenia.clear(); z.set("poj", emptyList()) } }
    LaunchedEffect(z, poj, linie, s.opoznieniaKolor, s.opoznieniaMin, s.brygady, pokazPoj) { if (!pokazPoj) return@LaunchedEffect; val ids = linie.map { it.id }.toHashSet(); val l = withContext(Dispatchers.Default) { poj.mapNotNull { v -> val r = m.live.routeOf(v); if (ids.isNotEmpty() && r?.id !in ids) null else Triple(v, r, r?.let { kolorHex(kolorNaMapie(it, m.pal)).toArgb() } ?: 0xFF7D858E.toInt()) } }; z.pojazdy(l, m, s.opoznieniaKolor, s.brygady, s.opoznieniaMin) }
    if (kurs != null) SledzKurs(s, m, z, kurs, dol) else LaunchedEffect(z) { z.set("kurs", emptyList()); z.set("trasa", emptyList()) }
    // dotknięcia
    DisposableEffect(z, m, kurs, poj) { val f = MapLibreMap.OnMapClickListener { ll -> val p = z.map.projection.toScreenLocation(ll); if (kurs != null) return@OnMapClickListener false
            val v = z.trafione(p, 14f, "poj", "bryg").firstOrNull()?.getStringProperty("v")?.let { id -> poj.firstOrNull { it.id == id } }
            if (v != null) { s.nav.idz(Ekran.Kurs(v.run, v)); return@OnMapClickListener true }
            val q = z.trafione(p, 16f, "symbole", "kropki", "przystL", "bloki", "wyb").mapNotNull { x -> (x.geometry() as? Point)?.let { g -> x to ll.distanceTo(LatLng(g.latitude(), g.longitude())) } }.minByOrNull { it.second }?.first?.takeIf { it.hasProperty("id") }?.getStringProperty("id")?.let { m.ix.stops[it] }
            if (q != null) { sm.linie = emptyList(); sm.przystanek = StopSel(q.name, m.kod, town = q.area.takeIf { it in StopSel.TRI3 && m.kod == "all" }); return@OnMapClickListener true }
            if (sm.przystanek != null) { sm.przystanek = null; return@OnMapClickListener true }; false }
        z.map.addOnMapClickListener(f); onDispose { z.map.removeOnMapClickListener(f) } }
}
private val PK = java.util.WeakHashMap<MapaZi, Int>(); private var MapaZi.pokazano: Int get() = PK[this] ?: 0; set(v) { PK[this] = v }
internal val WAGA = listOf("M", "R", "T", "F", "A")
/** rodzaj słupka: z linii, które na nim stają; zanim wczytają się przebiegi, wiadomo to tylko tam, gdzie wszystkie linie przystanku są jednego rodzaju – inaczej „?” (szary znak bez ikony) */
/** rodzaje pojazdów z tego słupka, od najważniejszego; przed wczytaniem przebiegów – wszystkie z przystanku */
fun Miasto.rodzajeSlupka(x: io.github.plazel.zbiorkominfo.core.Stop): List<String> { val l = bo.routesAt(x.name); val tu = (if (mapaJest) mapa else null)?.let { g -> l.filter { r -> g.lines[r.id]?.stopIds?.contains(x.id) == true } }.orEmpty().ifEmpty { l }; return tu.map(::rodzaj).distinct().sortedBy { WAGA.indexOf(it) }.ifEmpty { listOf("A") } }
fun Miasto.rodzajSlupka(x: io.github.plazel.zbiorkominfo.core.Stop): String { val l = bo.routesAt(x.name); if (!mapaJest) return l.map(::rodzaj).distinct().singleOrNull() ?: "?"; val g = mapa; val tu = g?.let { l.filter { r -> it.lines[r.id]?.stopIds?.contains(x.id) == true } }.orEmpty().ifEmpty { l }; return tu.map(::rodzaj).minByOrNull { WAGA.indexOf(it) } ?: "A" }
/** wszystkie przystanki węzła, którym przystanek [p] jest na schemacie (on pierwszy); na mapie i dla zwykłego przystanku – tylko on */
fun Miasto.wezel(sch: Schemat?, p: StopSel): List<StopSel> { val l = sch?.znak(slupki(p), p.name)?.wezel.orEmpty().mapNotNull { ix.stops[it] }.distinctBy { it.name }; return if (l.size < 2) listOf(p) else (listOf(p) + l.filter { it.name != p.name }.map { q -> StopSel(q.name, kod, town = q.area.takeIf { it in StopSel.TRI3 && kod == "all" }) }).sortedBy { rodzajePrzystanku(it.name) == listOf("R") /* stacja kolejowa po przystankach miejskich */ } }
fun Miasto.slupki(p: StopSel): Set<String> = bo.stopsNamed(p.name).filter { bo.accepts(p, it) }.map { it.id }.toHashSet()

/** rodzaje pojazdów z przystanku o tej nazwie (wszystkie słupki), od najważniejszego */
fun Miasto.rodzajePrzystanku(n: String): List<String> { val l = bo.routesAt(n); return l.filter { inCity(it, kod) }.ifEmpty { l }.map(::rodzaj).distinct().sortedBy { WAGA.indexOf(it) }.ifEmpty { listOf("A") } }

private fun Miasto.przystankiMapy(ge: MapData?): List<Feature> { val o = mapOf("R" to 1, "M" to 0, "T" to 2, "F" to 3, "A" to 4); val w = HashMap<String, String>(); ix.routes.forEach { r -> if (inCity(r, kod)) { val k = rodzaj(r); ge?.lines?.get(r.id)?.stopIds?.forEach { id -> val x = w[id]; if (x == null || o.getValue(k) < o.getValue(x)) w[id] = k } } }
    return w.entries.sortedByDescending { o[it.value] }.mapNotNull { (id, k) -> ix.stops[id]?.takeIf { it.lat != 0.0 }?.let { it to k } }.distinctBy { (x, k) -> listOf(x.name, x.lat, x.lon, k) }.map { (x, k) -> Feature.fromGeometry(point(x.lat, x.lon), props("n" to x.name, "nn" to x.zNumerem, "id" to x.id, "k" to k, "c" to "#%06x".format(KOL.getValue(k) and 0xFFFFFF))) } }
/** z bliska każdy słupek ma swój numer (stacje – nie: perony stoją w jednym punkcie) */
private val io.github.plazel.zbiorkominfo.core.Stop.zNumerem get() = if (rail || pole.isEmpty()) name else "$name $pole"

/** Napis obok koła pojazdu: numer brygady i opóźnienie w minutach („3”, „+4”, „3 · +4”); null – nic. Pełne minuty, jak w widoku kursu; pojazd punktualny albo przed czasem – bez napisu. */
internal fun obokNumeru(v: Vehicle, bryg: Boolean, min: Boolean): String? = listOfNotNull(v.brNr.takeIf { bryg && it.isNotEmpty() }, v.delay?.takeIf { min && it >= 60 }?.let { "+${it / 60}" }).joinToString(" · ").ifEmpty { null }

/**
 * Pojazdy na mapie. Między kolejnymi położeniami suną, zamiast przeskakiwać: w każdej klatce zmienia się tylko punkt, bez rysowania symboli od nowa. Źródło „poj” musi być odświeżane od razu
 * (withSynchronousUpdate): układane w tle nie nadąża za zmianami co klatkę i za ruchem mapy. [sledz] – środek widoku, do którego mapa sunie razem z pojazdem.
 * Wynik: czy było co przesuwać.
 */
internal suspend fun MapaZi.pojazdy(l: List<Triple<Vehicle, Route?, Int>>, m: Miasto, op: Boolean, bryg: Boolean, min: Boolean, sledz: LatLng? = null): Boolean { val obrot = map.cameraPosition.bearing
    val opisy = l.map { (v, r, kol0) -> val kol = if (op) kolorOp(v.delay) else kol0; val n = r?.n ?: v.line; val i = "p$n|$kol|$op"; obrazek(i) { ob.pojazd(n, kol, if (r != null && !op && (r.f || r.t == "rail")) kolorHex(m.pal.text(r)).toArgb() else -1) }; val a = "a$kol"; obrazek(a) { ob.strzalka(kol) }
        props("v" to v.id, "i" to i, "a" to a).also { p -> v.bearing?.let { p.addProperty("b", it) }
            // numer brygady i opóźnienie po przeciwnej stronie niż strzałka, gdy pojazd jedzie na ekranie w prawo
            obokNumeru(v, bryg, min)?.let { nr -> val prawo = v.bearing?.let { Math.sin(Math.toRadians(it - obrot)) < .3 } ?: true; val g = "g$nr|$kol|$prawo"; obrazek(g) { ob.brygada(nr, kol, prawo) }; p.addProperty("g", g) } } }
    val od = l.map { (v) -> polozenia[v.id]?.takeIf { LatLng(it[0], it[1]).distanceTo(LatLng(v.lat, v.lon)) in .5..1500.0 } }; val gdzie = l.map { (v) -> doubleArrayOf(v.lat, v.lon) }; polozenia.clear(); l.forEachIndexed { i, (v) -> polozenia[v.id] = od[i]?.copyOf() ?: gdzie[i] }
    fun rysuj() = set("poj", l.mapIndexed { i, (v) -> val q = polozenia[v.id]!!; Feature.fromGeometry(point(q[0], q[1]), opisy[i]) })
    val ruch = od.count { it != null }; val skala = kotlin.coroutines.coroutineContext[androidx.compose.ui.MotionDurationScale]?.scaleFactor ?: 1f
    if (ruch > 0 && skala > 0f) { val k0 = map.cameraPosition.target; val t0 = withFrameNanos { it }; val krok = if (ruch > 120) 66_000_000L else if (ruch > 30) 32_000_000L else 0L; var ost = 0L; var f = 0f
        while (f < 1f) { val t = withFrameNanos { it }; f = ((t - t0) / 1.4e9f).coerceAtMost(1f); if (t - ost < krok && f < 1f) continue; ost = t; val e = f * f * (3 - 2 * f); l.forEachIndexed { i, (v) -> od[i]?.let { o -> val q = polozenia[v.id]!!; q[0] = o[0] + (gdzie[i][0] - o[0]) * e; q[1] = o[1] + (gdzie[i][1] - o[1]) * e } }; rysuj(); if (sledz != null && k0 != null) map.moveCamera(CameraUpdateFactory.newLatLng(LatLng(k0.latitude + (sledz.latitude - k0.latitude) * e, k0.longitude + (sledz.longitude - k0.longitude) * e))) }; return true }
    l.forEachIndexed { i, (v) -> polozenia[v.id] = gdzie[i] }; rysuj(); return false }

/** Śledzony kurs: przebieg, przystanki i pojazd; mapa jedzie razem z nim, dopóki nikt jej nie przesunie. */
class StanKursu { /** dzień, od którego północy liczone są minuty kursu */ var dz: Int? = null; var run by mutableStateOf<Run?>(null); var t by mutableStateOf<Live.Track?>(null); var brak by mutableStateOf(false); var sledz by mutableStateOf(true); var veh by mutableStateOf<Vehicle?>(null) }
private val KURSY = java.util.WeakHashMap<Ekran.Kurs, StanKursu>(); fun Ekran.Kurs.stan() = KURSY.getOrPut(this) { StanKursu().also { it.run = run; it.veh = veh; it.dz = dzien } }
/** kurs z rozkładu brygad, który teraz nie jedzie (inna godzina albo dzień): sama trasa i godziny, bez pojazdu */
fun Ekran.Kurs.bezPojazdu(m: Miasto): Boolean { val q = stan(); val r = q.run ?: return false; if (dzien == null || q.t != null) return false; val n = m.clock.nowM() + (m.clock.today() - (q.dz ?: dzien)) * 1440; return n < r.t0 - 3 || n > r.t0 + r.off.last() + 5 }

/** Dane śledzonego kursu: kurs pojazdu, godziny na przystankach, położenie – także zanim wczyta się mapa. */
@Composable
private fun DaneKursu(m: Miasto, e: Ekran.Kurs) { val q = e.stan(); val run = q.run
    LaunchedEffect(e) { if (q.run == null && e.veh != null) { val r = withContext(Dispatchers.IO) { runCatching { m.live.runOf(e.veh) }.getOrNull() }; if (r != null) q.run = r else q.brak = true } }
    CoCzas(5000, e, run) { val v0 = q.veh; val dzis = m.clock.today(); val dz = q.dz ?: dzis; q.dz = dzis; if (dz != dzis && run != null) { q.run = run.przesun(dz - dzis); return@CoCzas }; if (e.bezPojazdu(m)) return@CoCzas
        if (run == null) { if (v0 != null) withContext(Dispatchers.IO) { runCatching { m.live.vehicles() }.getOrNull() }?.firstOrNull { it.id == v0.id }?.let { q.veh = it }; return@CoCzas }
        withContext(Dispatchers.IO) { runCatching { m.live.track(run, v0?.id ?: q.t?.veh?.id, if (m.live.vehiclesLive) m.live.vehicles() else null) }.getOrNull() }?.let { q.t = it } } }

@Composable
private fun SledzKurs(s: Stan, m: Miasto, z: MapaZi, e: Ekran.Kurs, dol: Int) { val q = e.stan(); var pierwszy by remember(e, z) { mutableStateOf(true) }; val run = q.run; val t = q.t; val v = q.veh; val dark = Zi.k.dark; val dolT by rememberUpdatedState(dol)
    LaunchedEffect(z, run) { if (run == null) { z.set("kurs", emptyList()); return@LaunchedEffect }; val (l, p) = withContext(Dispatchers.Default) { val c = Course.of(run, m.ix, m.przebiegi(run.r.id)); val kol = kolorNaMapie(run.r, m.pal); listOf(Feature.fromGeometry(LineString.fromLngLats(List(c.lat.size) { Point.fromLngLat(c.lon[it], c.lat[it]) }), props("c" to kol))) to run.ps.indices.mapNotNull { j -> m.ix.stops[m.tt.stopOf(run.d, run.pi, j)]?.let { Feature.fromGeometry(point(it.lat, it.lon), props("n" to it.name, "id" to it.id, "i" to nazwaKropki(kol, false, false))) } } }; val kk = kolorNaMapie(run.r, m.pal); z.obrazek(nazwaKropki(kk, false, false)) { ZnakiLinii(z.view.context, z.view.resources.displayMetrics.density, dark, m.pal).znak(kk, false, false) }; z.set("kurs", l); z.set("przystL", p)
        if (pierwszy && e.bezPojazdu(m)) { pierwszy = false; q.sledz = false; z.pokaz(run.ps.indices.mapNotNull { j -> m.ix.stops[m.tt.stopOf(run.d, run.pi, j)]?.let { LatLng(it.lat, it.lon) } }, dol) } }
    LaunchedEffect(z, t, v, run, q.sledz, s.brygady, s.opoznieniaMin) { val r = run?.r ?: v?.let { m.live.routeOf(it) }; val x = if (run != null) t?.takeIf { it.lat != 0.0 }?.let { Vehicle("s", "", run.r.n, "", it.lat, it.lon, it.bearing, 0, it.delay, brigade = (it.veh ?: v)?.brigade ?: "", route = run.r) } else v; if (x == null) return@LaunchedEffect
        // pojazd i mapa ruszają w tej samej klatce, tym samym ruchem – śledzony pojazd stoi na środku, a mapa sunie pod nim
        val gdzie = LatLng(x.lat, x.lon); val razem = if (q.sledz && !pierwszy) z.srodek(gdzie, z.map.cameraPosition.zoom, dolT) else null
        if (z.pojazdy(listOf(Triple(x, r, r?.let { kolorHex(kolorNaMapie(it, m.pal)).toArgb() } ?: 0xFF7D858E.toInt())), m, false, s.brygady, s.opoznieniaMin, razem) && razem != null) return@LaunchedEffect
        if (pierwszy || q.sledz) { z.najedz(gdzie, if (pierwszy) maxOf(z.map.cameraPosition.zoom, 14.2) else z.map.cameraPosition.zoom, dolT, if (pierwszy) 700 else 1200); pierwszy = false } }
    DisposableEffect(z, e) { val l = MapLibreMap.OnCameraMoveStartedListener { r -> if (r == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) q.sledz = false }; z.map.addOnCameraMoveStartedListener(l); onDispose { z.map.removeOnCameraMoveStartedListener(l); z.set("poj", emptyList()) } } }

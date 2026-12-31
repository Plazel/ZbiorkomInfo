package io.github.plazel.zbiorkominfo

import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** Szukane połączenie i wyniki; zostają po przejściu do innej sekcji. */
class StanPolaczen { var a by mutableStateOf<Place?>(null); var b by mutableStateOf<Place?>(null); var ta by mutableStateOf(TextFieldValue("")); var tb by mutableStateOf(TextFieldValue("")); var czas by mutableStateOf<Pair<Int, Int>?>(null); var przyjazd by mutableStateOf(false); var opcje by mutableStateOf(PlanOpts()); var wynik by mutableStateOf<PlanResult?>(null); var dzien by mutableIntStateOf(0); var on by mutableIntStateOf(-1); var trwa by mutableStateOf(false); var kom by mutableStateOf<String?>(null); var praca: Job? = null; var miasto: String? = null; var kamera: CameraPosition? = null; val panel = StanPanelu(1)
    /** punkt z położenia telefonu – po otwarciu sekcji to on jest początkiem podróży */ var moje by mutableStateOf<Place?>(null); /** początek czeka na położenie telefonu */ var czeka by mutableStateOf(false)
    /** wyniki i trasa na mapie należą do obu punktów – znikają razem ze zmienionym albo skasowanym */
    fun bezWyniku() { praca?.cancel(); trwa = false; wynik = null; on = -1; kom = null }
    /** tekst wpisany w polu: inny niż nazwa wybranego punktu kasuje ten punkt */
    fun tekst(i: Int, v: TextFieldValue) { if (i == 0) { if (v.text != ta.text) czeka = false; ta = v; if (a != null && a?.label != v.text) { a = null; bezWyniku() } } else { tb = v; if (b != null && b?.label != v.text) { b = null; bezWyniku() } } }
    /** położenie telefonu: ustawia czekający początek albo poprawia już ustawiony; samego pola się wtedy nie dotyka */
    fun polozenie(la: Double, lo: Double): Boolean { val x = Place(MOJE, la, lo); val nowy = czeka && a == null; if (nowy) { czeka = false; miejsce(0, x) } else if (a != null && a === moje) a = x else if (b != null && b === moje) b = x else return false; moje = x; return nowy }
    fun miejsce(i: Int, p: Place?) { if (i == 0) czeka = false; bezWyniku(); if (i == 0) { a = p; ta = TextFieldValue(p?.label ?: "", TextRange(p?.label?.length ?: 0)) } else { b = p; tb = TextFieldValue(p?.label ?: "", TextRange(p?.label?.length ?: 0)) } } }
private const val MOJE = "Moje położenie"
private val POL = java.util.WeakHashMap<Stan, StanPolaczen>(); val Stan.pol: StanPolaczen get() = POL.getOrPut(this) { StanPolaczen() }

fun Miasto.miejscePrzystanku(n: String): Place { val l = bo.stopsNamed(n).filter { bo.accepts(StopSel(n, kod), it) && it.lat != 0.0 }.ifEmpty { bo.stopsNamed(n) }; return Place(n, l.sumOf { it.lat } / l.size, l.sumOf { it.lon } / l.size, n) }
private fun dlugosc(m: Int) = if (m < 60) "$m min" else "${m / 60} godz." + (if (m % 60 > 0) " ${m % 60} min" else "")
fun liczba(n: Int, a: String, b: String, c: String) = "$n " + if (n == 1) a else if (n % 10 in 2..4 && n % 100 !in 12..14) b else c

/** Adresy z OpenStreetMap (Nominatim) – tylko na żądanie, bez podpowiadania w trakcie pisania. */
private suspend fun adresy(m: Miasto, q: String): List<Place>? = withContext(Dispatchers.IO) { val z = m.zasieg; if (z.size < 2) return@withContext null; val e = java.net.URLEncoder.encode(q, "UTF-8"); val vb = listOf(z[0].longitude - .1, z[1].latitude + .07, z[1].longitude + .1, z[0].latitude - .07).joinToString(",") { "%.4f".format(java.util.Locale.US, it) }
    val r = Http.get("https://nominatim.openstreetmap.org/search?format=jsonv2&addressdetails=1&limit=10&accept-language=pl&bounded=1&viewbox=$vb&q=$e", 7000)?.takeIf { it.ok } ?: return@withContext null
    runCatching { com.google.gson.JsonParser.parseString(String(r.body)).asJsonArray.map { it.asJsonObject }.map { o -> val a = o.getAsJsonObject("address")
        fun g(vararg k: String) = k.firstNotNullOfOrNull { a?.get(it)?.asString }
        val u = g("road", "pedestrian", "square") ?: o.get("name")?.asString?.ifEmpty { null } ?: o.get("display_name").asString.substringBefore(','); val t = g("city", "town", "village", "municipality"); Place((listOfNotNull(u, g("house_number")).joinToString(" ")) + (t?.let { ", $it" } ?: ""), o.get("lat").asDouble, o.get("lon").asDouble) }.distinctBy { it.label }.take(6) }.getOrNull() }
private suspend fun adresPunktu(la: Double, lo: Double): String? = withContext(Dispatchers.IO) { runCatching { val r = Http.get("https://nominatim.openstreetmap.org/reverse?format=jsonv2&zoom=18&addressdetails=1&accept-language=pl&lat=%.5f&lon=%.5f".format(java.util.Locale.US, la, lo), 6000)?.takeIf { it.ok } ?: return@runCatching null; val a = com.google.gson.JsonParser.parseString(String(r.body)).asJsonObject.getAsJsonObject("address"); listOf("road", "pedestrian", "footway", "square", "neighbourhood").firstNotNullOfOrNull { a.get(it)?.asString }?.let { it + (a.get("house_number")?.asString?.let { n -> " $n" } ?: "") } }.getOrNull() }

fun Stan.szukajPolaczen(m: Miasto) { val p = pol; val a = p.a ?: return; val b = p.b ?: return; p.praca?.cancel(); p.trwa = true; p.kom = null; p.on = -1; p.panel.ustaw(1)
    p.praca = zakres.launch { val dzis = m.clock.today(); val (d, t) = p.czas?.let { dzis + it.first to it.second } ?: (dzis to m.clock.nowM().toInt()); val arr = p.przyjazd && p.czas != null
        val w = withContext(Dispatchers.Default) { runCatching { var r = m.planner.search(a, b, d, t, arr, p.opcje); var dd = d; if (r.journeys.isEmpty()) for (i in 1..3) { r = m.planner.search(a, b, d + i, if (arr) 1439 else 0, arr, p.opcje); dd = d + i; if (r.journeys.isNotEmpty()) break }; r to dd } }
        p.trwa = false; w.onSuccess { (r, dd) -> p.wynik = r; p.dzien = dd; p.on = if (r.journeys.isEmpty()) -1 else maxOf(0, r.journeys.indexOfFirst { it.best }); p.kom = if (r.journeys.isEmpty()) "Nie znaleziono połączenia w najbliższych dniach." else if (dd != d) "Najbliższe możliwe połączenie: ${dayNameDm(dd)}" else null }.onFailure { p.kom = "Brak połączenia z internetem – rozkłady tego miasta nie są jeszcze w telefonie." } } }

@Composable
fun Polaczenia(s: Stan, m: Miasto) { val p = s.pol; if (p.miasto != m.kod) { p.miasto = m.kod; p.moje = null; p.miejsce(0, null); p.miejsce(1, null); p.kamera = null }; val k = Zi.k; PoczatekTutaj(s, m)
    // cofnięcie z wyników i z samej mapy wraca do wyboru punktów, a dopiero następne – do poprzedniej sekcji
    BackHandler(s.nav.sekcja == Sekcja.POLACZENIA && s.nav.okno == null && !s.wiecej && !s.szukanie.otwarte && (p.wynik != null || p.trwa || p.panel.stopien == 0)) { p.bezWyniku(); p.panel.ustaw(1) }
    BoxWithConstraints(Modifier.fillMaxSize()) { val szer = maxWidth >= 760.dp; val h = maxHeight
        if (szer) Row(Modifier.fillMaxSize()) { Box(Modifier.width(400.dp).fillMaxHeight()) { Formularz(s, m) }; Box(Modifier.weight(1f).fillMaxHeight()) { MapaPolaczen(s, m) } }
        else { var panelH by remember { mutableStateOf(h * SREDNIO) }; MapaPolaczen(s, m, minOf(panelH, h * SREDNIO), panelH); Panel(h, m.kod, SREDNIO, 51.dp, wysokosc = { panelH = it }, stan = p.panel, naglowek = { NaglowekPolaczen(s, m, Modifier.padding(start = 16.dp, end = 6.dp)) }) { Formularz(s, m, false) } } } }
/** Początek podróży to domyślnie położenie telefonu: ustawiane po otwarciu sekcji, gdy pole jest puste, i poprawiane, dopóki nie ma wyników. Bez zgody na położenie i daleko od przystanków miasta pole zostaje puste. */
@Composable
private fun PoczatekTutaj(s: Stan, m: Miasto) { val p = s.pol; val c = LocalContext.current; val o = LocalLifecycleOwner.current
    LaunchedEffect(m) { if (!maZgode(c) || !wlaczoneGps(c)) return@LaunchedEffect; if (p.a == null && p.ta.text.isEmpty() && (p.b == null || p.b !== p.moje)) p.czeka = true; val bezB = p.b == null
        launch { delay(15000); p.czeka = false }
        o.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { val t0 = System.currentTimeMillis(); polozenia(c, 4000).collect { x -> if (x.dokl > 300 && System.currentTimeMillis() - t0 < 6000 || x.dokl > 3000) return@collect
            val q = p.moje; if (p.czeka) { if (withContext(Dispatchers.Default) { m.search.near(x.lat, x.lon, 5000.0, 1) }.isEmpty()) p.czeka = false else if (p.polozenie(x.lat, x.lon) && bezB && p.b != null) s.szukajPolaczen(m) }
            else if (q != null && p.wynik == null && !p.trwa && LatLng(q.lat, q.lon).distanceTo(LatLng(x.lat, x.lon)) > 30) p.polozenie(x.lat, x.lon) } } } }
/** wysokość panelu z formularzem i wynikami – mieści cały formularz */ private const val SREDNIO = .6f

@Composable
private fun NaglowekPolaczen(s: Stan, m: Miasto, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { val p = s.pol; T("Wyszukaj połączenie", Modifier.weight(1f).semantics { heading() }, 18.sp, FontWeight.Bold); Przycisk("zamien", "Zamień miejscami", size = 40.dp) { val a = p.a; val b = p.b; p.miejsce(0, b); p.miejsce(1, a); if (a != null && b != null) s.szukajPolaczen(m) } }

@Composable
private fun Punkt(l: String, kol: Long, r: Int = 20) = Box(Modifier.size(r.dp).rog(r.dp * Obrazki.ROG).background(Color(kol)), Alignment.Center) { T(l, size = (r * .56f).sp, w = FontWeight.Bold, color = Color.White) }

@Composable
private fun Formularz(s: Stan, m: Miasto, tytul: Boolean = true) { val p = s.pol; val k = Zi.k; val fm = LocalFocusManager.current; val z = rememberCoroutineScope(); val c = LocalContext.current; var pole by remember { mutableIntStateOf(-1) }; var okno by remember { mutableIntStateOf(0) }; var adr by remember { mutableStateOf<List<Place>?>(null) }; var szukaA by remember { mutableStateOf(false) }; var bladA by remember { mutableStateOf<String?>(null) }
    val q = if (pole == 0) p.ta.text else if (pole == 1) p.tb.text else ""; val wyb = if (pole == 0) p.a else p.b; val pokaz = pole >= 0 && q.trim().length >= 2 && wyb?.label != q
    val przy by produceState<List<Hit>>(emptyList(), q, m, pokaz) { value = if (!pokaz) emptyList() else withContext(Dispatchers.Default) { m.search.find(q, true, 8).distinctBy { it.stop } } }; LaunchedEffect(q) { adr = null; bladA = null }
    val gotowe = { i: Int, x: Place -> p.miejsce(i, x); fm.clearFocus(); pole = -1; if (p.a != null && p.b != null) s.szukajPolaczen(m) }
    val szukajAdresu = { szukaA = true; bladA = null; val q0 = q; z.launch { val l = adresy(m, q0); szukaA = false; adr = l; bladA = if (l == null) "Wyszukiwanie adresów jest teraz niedostępne" else if (l.isEmpty()) "Nie znaleziono adresu" else null } }
    val gdzie = zgodaNaPolozenie { ok -> if (ok) z.launch { val x = kotlinx.coroutines.withTimeoutOrNull(10000) { var o: Polozenie? = null; polozenia(c).collectUntil { o = it; it.dokl < 300 }; o }; if (x != null) { val q = Place(MOJE, x.lat, x.lon); p.moje = q; gotowe(0, q) } else p.kom = "Nie udało się ustalić położenia." } }
    val lista = rememberLazyListState(); val odw = odwolaneKursy(s, m, p.wynik?.takeIf { p.dzien == m.clock.today() }?.journeys.orEmpty().flatMap { j -> j.rides.map { it.run.r } })
    if (!tytul) { // telefon: pole z klawiaturą potrzebuje całej wysokości, a po wyszukaniu od razu widać wyniki (formularz jest nad nimi)
        var bylo by remember { mutableStateOf(false) }; LaunchedEffect(pole >= 0) { if (pole >= 0) { bylo = true; p.panel.ustaw(2) } else if (bylo) { bylo = false; p.panel.ustaw(1) } }
        LaunchedEffect(p.wynik, p.trwa) { if (p.wynik == null && !p.trwa) lista.scrollToItem(0) else if (p.wynik?.journeys?.isNotEmpty() == true) lista.animateScrollToItem(1, 12) } }
    LazyColumn(Modifier.fillMaxSize(), lista, PaddingValues(16.dp, if (tytul) 12.dp else 4.dp, 16.dp, 28.dp)) {
        item("form") { Column(verticalArrangement = Arrangement.spacedBy(9.dp)) { if (tytul) NaglowekPolaczen(s, m)
            Pole(p.ta, { p.tekst(0, it) }, "Skąd? Przystanek lub adres", przod = { Punkt("A", 0xFF1D8A3E) }, tyl = if (p.czeka) ({ Box(Modifier.size(38.dp), Alignment.Center) { Kolko(18.dp) } }) else if (p.ta.text.isEmpty()) ({ Przycisk("namierz", "Moje położenie", size = 38.dp, ic = 19.dp) { gdzie() } }) else null, onFokus = { /* gotowe „Moje położenie” zaznaczone – pisanie od razu je zastępuje */ if (it && pole != 0 && p.a != null && p.a === p.moje) z.launch { delay(60); p.ta = p.ta.copy(selection = TextRange(0, p.ta.text.length)) }; if (it) pole = 0 else if (pole == 0) pole = -1 }) { przy.firstOrNull()?.let { gotowe(0, m.miejscePrzystanku(it.stop!!)) } ?: szukajAdresu() }
            Pole(p.tb, { p.tekst(1, it) }, "Dokąd? Przystanek lub adres", przod = { Punkt("B", 0xFFD71920) }, onFokus = { if (it) pole = 1 else if (pole == 1) pole = -1 }) { przy.firstOrNull()?.let { gotowe(1, m.miejscePrzystanku(it.stop!!)) } ?: szukajAdresu() }
            if (pokaz) Column(Modifier.fillMaxWidth().rog().ramka(k.line)) { przy.forEach { h -> Podpowiedz("slupek", h.stop!!) { gotowe(pole, m.miejscePrzystanku(h.stop!!)) } }; adr?.forEach { a -> Podpowiedz("pinezka", a.label) { gotowe(pole, a) } }; if (szukaA) Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Kolko(20.dp) } else if (adr == null && bladA == null) Podpowiedz("szukaj", "Szukaj adresu „${q.trim()}”") { szukajAdresu() }; bladA?.let { T(it, Modifier.padding(12.dp), 14.sp, color = k.muted) } }
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { Opcja("kalendarz", p.czas?.let { (d, t) -> (if (p.przyjazd) "Przyjazd " else "Odjazd ") + (if (d == 0) "" else if (d == 1) "jutro " else dayNameDm(m.clock.today() + d) + " ") + BoardTime.clock(t.toDouble()) } ?: "Teraz", Modifier.weight(1f)) { okno = 1 }
                Opcja("blyskawica", PREF.first { it.first == p.opcje.pref }.second, Modifier.weight(1f)) { okno = 2 }; Opcja("bus", if (p.opcje.modes.size == 4) "Wszystkie środki transportu" else SR.filter { it.first in p.opcje.modes }.joinToString(", ") { it.second }, Modifier.weight(1f)) { okno = 3 } }
            PrzyciskT("Wyszukaj połączenie", Modifier.fillMaxWidth(), enabled = p.a != null && p.b != null && !p.trwa) { fm.clearFocus(); s.szukajPolaczen(m) } } }
        if (p.trwa) item { Row(Modifier.padding(top = 22.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Kolko(26.dp); T("Trwa wyszukiwanie połączeń…", color = k.muted) } } else p.kom?.let { item { T(it, Modifier.padding(top = 16.dp), color = k.muted) } }
        val w = p.wynik; if (w != null && !p.trwa) { w.walkOnly?.takeIf { it.second <= 25 }?.let { (mt, mn) -> item { Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ikona("pieszo", 18.dp, k.muted); T("Pieszo: około $mn min (${"%.1f".format(java.util.Locale("pl"), mt / 1000.0)} km)", size = 14.5.sp, color = k.muted) } } }
            itemsIndexed(w.journeys, { i, j -> j.sig }) { i, j -> Wynik(s, m, j, i == p.on, odw) { p.on = if (p.on == i) -1 else i } } } }
    if (okno == 1) OknoCzasu(m, p) { okno = 0; if (it && p.a != null && p.b != null) s.szukajPolaczen(m) }
    if (okno == 2) Okno({ okno = 0 }) { PREF.forEach { (x, n) -> Row(Modifier.fillMaxWidth().dotyk { p.opcje = PlanOpts(x, p.opcje.risky, p.opcje.modes); okno = 0; if (p.wynik != null) s.szukajPolaczen(m) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { T(n, Modifier.weight(1f), 16.sp, if (p.opcje.pref == x) FontWeight.Medium else FontWeight.Normal); if (p.opcje.pref == x) Ikona("zaznacz", 17.dp) } }; Kreska(); Przelacznik("Dopuszczaj krótkie przesiadki", p.opcje.risky) { p.opcje = PlanOpts(p.opcje.pref, it, p.opcje.modes) }; PrzyciskT("Gotowe", Modifier.align(Alignment.End)) { okno = 0; if (p.wynik != null) s.szukajPolaczen(m) } }
    if (okno == 3) Okno({ okno = 0 }) { SR.forEach { (x, n) -> Przelacznik(n, x in p.opcje.modes) { on -> val l = if (on) p.opcje.modes + x else p.opcje.modes - x; if (l.isNotEmpty()) p.opcje = PlanOpts(p.opcje.pref, p.opcje.risky, l) } }; PrzyciskT("Gotowe", Modifier.align(Alignment.End)) { okno = 0; if (p.wynik != null) s.szukajPolaczen(m) } }
}
private val PREF = listOf("fast" to "Najszybsze połączenie", "few" to "Najmniej przesiadek", "walk" to "Najmniej chodzenia"); private val SR = listOf("tram" to "Tramwaj", "trol" to "Trolejbus", "bus" to "Autobus", "rail" to "Pociąg i metro")
@Composable private fun Podpowiedz(ik: String, t: String, f: () -> Unit) = Row(Modifier.fillMaxWidth().dotyk(onClick = f).padding(12.dp, 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(20.dp), Alignment.Center) { Ikona(ik, 17.dp, Zi.k.muted) }; T(t, max = 2) }
@Composable private fun Opcja(ik: String, t: String, modifier: Modifier, f: () -> Unit) = Column(modifier.fillMaxHeight().heightIn(min = 64.dp).rog().ramka(Zi.k.line).dotyk(onClick = f).padding(6.dp, 9.dp), Arrangement.spacedBy(5.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Ikona(ik, 18.dp); T(t, size = 12.8.sp, w = FontWeight.Medium, align = TextAlign.Center, max = 3, lh = 1.2f) }

@Composable
private fun OknoCzasu(m: Miasto, p: StanPolaczen, koniec: (Boolean) -> Unit) { val teraz = m.clock.nowM().toInt(); var d by remember { mutableIntStateOf(p.czas?.first ?: 0) }; var t by remember { mutableIntStateOf(p.czas?.second ?: (teraz / 5 * 5 + 5) % 1440) }; var arr by remember { mutableStateOf(p.przyjazd) }; val dz = m.clock.today(); fun n(i: Int) = when (i) { 0 -> "Dzisiaj"; 1 -> "Jutro"; else -> dayNameDm(dz + i) }
    Okno({ koniec(false) }) { Wybor(listOf(false to "Odjazd", true to "Przyjazd"), arr) { arr = it }; Lista((0..13).map(::n), n(d), Modifier.fillMaxWidth(), "Dzień") { x -> d = (0..13).first { n(it) == x } }
        Row(Modifier.fillMaxWidth(), Arrangement.Center, Alignment.CenterVertically) { Krok(t / 60, "godzina") { t = Math.floorMod(t + it * 60, 1440) }; T(":", Modifier.padding(horizontal = 10.dp), 28.sp, FontWeight.Medium); Krok(t % 60, "minuty") { t = Math.floorMod(t / 5 * 5 + it * 5, 1440) } }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) { PrzyciskT("Teraz", glowny = false) { p.czas = null; p.przyjazd = false; koniec(true) }; PrzyciskT("Gotowe") { p.czas = d to t; p.przyjazd = arr; koniec(true) } } } }
@Composable private fun Krok(v: Int, op: String, f: (Int) -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) { Przycisk("gora", "$op – więcej", size = 52.dp) { f(1) }; T("%02d".format(v), size = 28.sp, w = FontWeight.Medium); Przycisk("dol", "$op – mniej", size = 52.dp) { f(-1) } }

@Composable
private fun Wynik(s: Stan, m: Miasto, j: Journey, on: Boolean, odw: Map<String, Map<Int, Set<Pair<Int, Int>>>>?, f: () -> Unit) { val k = Zi.k; val odwolany = { r: Ride -> odw?.get(r.run.r.id)?.get(r.run.di)?.contains(r.run.pi to r.run.t0) == true }; val cx = odw != null && j.rides.any(odwolany)
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().rog().ramka(if (on) k.fg else k.line)) { Column(Modifier.fillMaxWidth().dotyk(onClick = f).padding(14.dp, 12.dp), Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { T("${BoardTime.clock(j.dep.toDouble())} – ${BoardTime.clock(j.arr.toDouble())}", size = 17.sp, w = FontWeight.Bold, color = if (cx) k.muted else k.fg, skresl = cx); if (cx) Odwolany(Modifier.padding(start = 10.dp)) else if (j.best) Box(Modifier.padding(start = 10.dp).rog(Rog.maly).background(k.fg).padding(7.dp, 2.dp)) { T("Polecane", size = 12.sp, w = FontWeight.Medium, color = k.bg) }; Spacer(Modifier.weight(1f)); T(dlugosc(j.arr - j.dep), w = FontWeight.Medium) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { j.legs.forEachIndexed { i, l -> Row(Modifier.height(30.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) { if (i > 0) Ikona("prawo", 11.dp, k.muted); val r = l.ride; if (r != null) Znak(r.run.r, m.pal, 30.dp) else { Row(verticalAlignment = Alignment.CenterVertically) { Ikona("pieszo", 18.dp, k.muted); T("${l.walk}", size = 13.sp, color = k.muted) } } } } }
            T((if (j.rides.size == 1) "bez przesiadek" else liczba(j.rides.size - 1, "przesiadka", "przesiadki", "przesiadek")) + (if (j.walk > 0) " · ${j.walk} min pieszo" else ""), size = 13.5.sp, color = k.muted) }
        if (on) { Kreska(); Kroki(s, m, j, odwolany) } } }
/** kurs odwołany według komunikatu przewoźnika */
@Composable private fun Odwolany(modifier: Modifier = Modifier) = Row(modifier.rog(Rog.maly).background(Zi.k.alert).padding(7.dp, 2.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) { val na = naTle(Zi.k.alert); T("Kurs odwołany", size = 12.sp, w = FontWeight.Medium, color = na, max = 1); Beta(na, 9.sp) }

/** Przebieg podróży: pionowa oś z symbolami, przejazd w kolorze linii, dojście kreskowane. */
@Composable
private fun Kroki(s: Stan, m: Miasto, j: Journey, cx: (Ride) -> Boolean) { val k = Zi.k; val p = s.pol; val szara = k.line; fun c(t: Int) = BoardTime.clock(t.toDouble())
    // kolor kreski nad i pod symbolem; null – brak, „przerywana” – pieszo
    @Composable fun krok(g: String?, symbol: (@Composable () -> Unit)?, u: Color?, d: Color?, przer: Boolean = false, modifier: Modifier = Modifier, tresc: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth().heightIn(min = 38.dp).drawBehind { val x = 72.dp.toPx(); val y = size.height / 2; val w = (if (przer) 2.5f else 4f).dp.toPx(); val pe = if (przer) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) else null; val o = if (przer) 11.dp.toPx() else 0f; if (u != null) drawLine(u, Offset(x, 0f), Offset(x, y - o), w, pathEffect = pe); if (d != null) drawLine(d, Offset(x, y + o), Offset(x, size.height), w, pathEffect = pe) }.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        T(g ?: "", Modifier.width(58.dp).padding(start = 14.dp), 14.sp, FontWeight.Medium); Box(Modifier.width(28.dp), Alignment.Center) { symbol?.invoke() }; Spacer(Modifier.width(12.dp)); tresc() }
    Column(Modifier.padding(vertical = 8.dp)) { krok(c(j.dep), { Punkt("A", 0xFF1D8A3E) }, null, if (j.legs.first().ride == null) null else szara) { T(p.a?.label ?: "", size = 14.8.sp) }
        j.legs.forEachIndexed { i, l -> val r = l.ride
            if (r == null) { val czeka = if (i > 0 && i < j.legs.size - 1) (j.legs[i + 1].ride?.dep ?: 0) - (j.legs[i - 1].ride?.arr ?: 0) - l.walk else 0; krok(null, { Ikona("pieszo", 18.dp, k.muted) }, k.muted, k.muted, true) { T("${l.walk} min pieszo" + (if (czeka > 0) " i $czeka min oczekiwania" else ""), size = 14.sp, color = k.muted) } }
            else { val lc = kolorLinii(r.run.r, m.pal, k); val x = r.run; var open by remember(j) { mutableStateOf(false) }; 
                fun st(q: Int) = m.ix.stops[m.tt.stopOf(x.d, x.pi, q)] ?: m.tt.stop(x.d, x.ps[q])
                val pop = j.legs.getOrNull(i - 1)?.ride
                krok(c(r.dep), { Box(Modifier.size(24.dp).background(k.bg), Alignment.Center) { Box(Modifier.size(22.dp).rog(22.dp * Obrazki.ROG).background(lc), Alignment.Center) { Ikona(when { x.r.cat == "metro" -> "metro"; x.r.t == "rail" -> "rail"; x.r.t == "tram" || x.r.nt -> "tram"; x.r.t == "trol" -> "trol"; x.r.cat == "ferry" -> "ferry"; else -> "bus" }, 16.dp, Color.White, bg = lc) } } }, if (pop != null || i == 0) szara else null, lc) { T(st(r.from).name, Modifier.weight(1f), 14.8.sp, FontWeight.Medium); Slupek(st(r.from).pole, x.r.t == "rail", size = 13f) }
                krok(null, null, lc, lc, modifier = Modifier.dotyk { open = !open }) { Znak(x.r, m.pal, 28.dp) { s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(x, null)) }; Spacer(Modifier.width(10.dp)); Column(Modifier.weight(1f).padding(vertical = 6.dp)) { T(m.tt.name(x.d, x.ps.last()), size = 14.5.sp, max = 2); if (cx(r)) Odwolany(Modifier.padding(vertical = 3.dp)); T("${liczba(r.to - r.from, "przystanek", "przystanki", "przystanków")}, ${dlugosc(r.arr - r.dep)}", size = 13.sp, color = k.muted) }; if (r.to - r.from > 1) Ikona(if (open) "gora" else "dol", 14.dp, k.muted) }
                if (open) for (q in r.from + 1 until r.to) krok(c(x.t0 + x.off[q]), { Box(Modifier.size(9.dp).background(lc, androidx.compose.foundation.shape.CircleShape).padding(2.dp).background(k.bg, androidx.compose.foundation.shape.CircleShape)) }, lc, lc) { T(st(q).name, Modifier.weight(1f), 14.sp, color = k.muted); Slupek(st(q).pole, x.r.t == "rail", size = 12.5f) }
                krok(c(r.arr), { Box(Modifier.size(13.dp).background(lc, androidx.compose.foundation.shape.CircleShape).padding(3.dp).background(k.bg, androidx.compose.foundation.shape.CircleShape)) }, lc, if (j.legs.getOrNull(i + 1)?.let { it.ride != null } ?: true) szara else null) { T(st(r.to).name, Modifier.weight(1f), 14.8.sp, FontWeight.Medium); Slupek(st(r.to).pole, x.r.t == "rail", size = 13f) } } }
        krok(c(j.arr), { Punkt("B", 0xFFD71920) }, if (j.legs.last().ride == null) null else szara, null) { T(p.b?.label ?: "", size = 14.8.sp) } } }

/** Mapa planera: punkty A i B, wybrane połączenie; dotknięcie wybiera miejsce. */
@Composable
private fun BoxScope.MapaPolaczen(s: Stan, m: Miasto, zakryte: Dp = 0.dp, zrodla: Dp = 0.dp) { val dol = with(LocalDensity.current) { zakryte.roundToPx() }; val p = s.pol; var mz by remember { mutableStateOf<MapaZi?>(null) }; val z = rememberCoroutineScope(); val c0 = m.srodek; var byly by remember { mutableStateOf<List<String>>(emptyList()) }
    WidokMapy(Modifier.fillMaxSize(), p.kamera ?: CameraPosition.Builder().target(LatLng(c0[0], c0[1])).zoom(10.3).build()) { mz = it }; val q = mz
    if (q != null) { LaunchedEffect(q) { if (p.kamera == null && p.a == null && p.b == null) q.najedz(LatLng(c0[0], c0[1]), 10.3, dol, 0) }; val j = p.wynik?.journeys?.getOrNull(p.on)
        LaunchedEffect(q, p.a, p.b) { q.set("punkty", listOfNotNull(p.a?.let { Feature.fromGeometry(point(it.lat, it.lon), props("t" to "A", "c" to "#1d8a3e", "r" to 10)) }, p.b?.let { Feature.fromGeometry(point(it.lat, it.lon), props("t" to "B", "c" to "#d71920", "r" to 10)) })); val gdzie = listOfNotNull(p.a, p.b); /* samo poprawione położenie telefonu nie rusza mapą */ val te = gdzie.map { it.label }; val ruch = te != byly; byly = te; if (j == null && ruch) gdzie.takeIf { it.isNotEmpty() }?.let { l -> q.pokaz(l.map { LatLng(it.lat, it.lon) }, dol, maxZ = 14.0) } }
        LaunchedEffect(q, j) { val (l, pts) = withContext(Dispatchers.Default) { val pts = ArrayList<LatLng>(); (j?.legs.orEmpty().mapNotNull { l -> val r = l.ride; if (r == null) { val a = l.a; val b = l.b; if (a == null || b == null) null else { val g = l.droga ?: listOf(a, b); g.forEach { pts.add(LatLng(it[0], it[1])) }; Feature.fromGeometry(LineString.fromLngLats(g.map { Point.fromLngLat(it[1], it[0]) }), props("p" to 1, "c" to "#888888")) } } else odcinek(m, r).takeIf { it.size > 1 }?.let { g -> pts.addAll(g.map { LatLng(it.latitude(), it.longitude()) }); Feature.fromGeometry(LineString.fromLngLats(g), props("p" to 0, "c" to kolorNaMapie(r.run.r, m.pal))) } }) to pts }; q.set("trasa", l); if (pts.isNotEmpty()) q.pokaz(pts, dol) }
        DisposableEffect(q, m) { val f = MapLibreMap.OnMapClickListener { ll -> val i = if (p.a == null && !p.czeka) 0 else if (p.b == null) 1 else if (p.a == null) 0 else -1; if (i < 0) return@OnMapClickListener false; val n = m.search.near(ll.latitude, ll.longitude, 80.0, 1).firstOrNull(); val x = Place(n?.first?.name ?: "Wybrany punkt", ll.latitude, ll.longitude, n?.first?.name); p.miejsce(i, x); if (p.a != null && p.b != null) s.szukajPolaczen(m)
                if (n == null) z.launch { adresPunktu(x.lat, x.lon)?.let { t -> val y = Place(t, x.lat, x.lon); if (p.a === x) { p.a = y; p.ta = TextFieldValue(t) } else if (p.b === x) { p.b = y; p.tb = TextFieldValue(t) } } }; true }
            val l = MapLibreMap.OnCameraIdleListener { p.kamera = q.map.cameraPosition }; q.map.addOnCameraIdleListener(l); q.map.addOnMapClickListener(f); onDispose { q.map.removeOnMapClickListener(f); q.map.removeOnCameraIdleListener(l) } } }
    ZrodlaMapy(zrodla) }

/** przebieg jednego przejazdu: część trasy kursu między przystankiem wsiadania i wysiadania */
private fun odcinek(m: Miasto, r: Ride): List<Point> { val c = Course.of(r.run, m.ix, m.przebiegi(r.run.r.id)); val s = c.stops; if (s == null) return (r.from..r.to).mapNotNull { q -> m.ix.stops[m.tt.stopOf(r.run.d, r.run.pi, q)]?.let { point(it.lat, it.lon) } }
    val a = c.at(r.from, 0.0); val b = c.at(r.to - 1, 1.0); val o = ArrayList<Point>(); a?.let { o.add(point(it[0], it[1])) }; c.between(s[r.from], s[r.to]).forEach { o.add(point(c.lat[it], c.lon[it])) }; b?.let { o.add(point(it[0], it[1])) }; return o }

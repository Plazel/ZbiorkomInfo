package io.github.plazel.zbiorkominfo

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin

/** Słupek na mapce okolicy. */
class SlupekMapy(val st: StopSel, val id: String, val lat: Double, val lon: Double, val rodzaj: String)
/** Gotowy obraz podkładu: środek, powiększenie, wielkość w dp. */
class Migawka(val b: Bitmap?, val lat: Double, val lon: Double, val z: Double, val w: Float, val h: Float, val dark: Boolean) {
    private val swiat = 512 * 2.0.pow(z); private val x0 = mx(lon); private val y0 = my(lat)
    fun x(lo: Double) = ((mx(lo) - x0) * swiat).toFloat() + w / 2; fun y(la: Double) = ((my(la) - y0) * swiat).toFloat() + h / 2
    /** ten sam obraz w ramce o innej wielkości – do czasu narysowania nowego */ fun wRamce(w: Float, h: Float) = if (w == this.w && h == this.h) this else Migawka(b, lat, lon, z, w, h, dark)
    companion object { private fun mx(lo: Double) = (lo + 180) / 360; private fun my(la: Double) = sin(la * PI / 180).let { .5 - ln((1 + it) / (1 - it)) / (4 * PI) } } }

/** Okolica: położenie i najbliższe przystanki. Zostaje w pamięci, więc powrót na Home niczego nie szuka od nowa. */
class Okolica { private var kod: String? = null; var p by mutableStateOf<Polozenie?>(null); /** przystanki od najbliższego, z odległością; null – jeszcze nieznane */ var l by mutableStateOf<List<Pair<StopSel, Int>>?>(null); var slupki by mutableStateOf<List<SlupekMapy>>(emptyList())
    /** przystanek dotknięty na mapce – zamiast najbliższego */ var wybrany by mutableStateOf<StopSel?>(null); var inne by mutableStateOf<String?>(null); var blad by mutableStateOf<String?>(null); var mig by mutableStateOf<Migawka?>(null)
    fun dla(k: String) { if (kod != k) { kod = k; l = null; slupki = emptyList(); wybrany = null; inne = null; p = null; mig = null; blad = null } }
    suspend fun ustaw(m: Miasto, q: Polozenie) { val o = p; if (o != null && l != null && distM(o.lat, o.lon, q.lat, q.lon) < 25) { if (q.dokl < o.dokl) p = q; return }
        val n = withContext(Dispatchers.Default) { m.search.near(q.lat, q.lon, 3000.0, 40) }; val s = withContext(Dispatchers.Default) { slupki(m, n) }
        val gdzie = if (n.isEmpty() && q.dokl < 1500) withContext(Dispatchers.IO) { m.z.file("miasta.json")?.let { b -> runCatching { Search.cityAt(b, q.lat, q.lon) }.getOrNull() }?.takeIf { it.second < 3000 && it.first != m.kod }?.first } else null
        if (kod != m.kod) return; p = q; l = n; slupki = s; inne = gdzie; blad = null }
    /** po wczytaniu przebiegów linii rodzaj każdego słupka jest znany dokładnie (tramwaj i autobus pod jedną nazwą) */
    suspend fun dokladnie(m: Miasto) { withContext(Dispatchers.IO) { m.mapa }; val n = l ?: return; val s = withContext(Dispatchers.Default) { slupki(m, n) }; if (kod == m.kod && l === n) slupki = s }
    private fun slupki(m: Miasto, n: List<Pair<StopSel, Int>>) = n.flatMap { (st, _) -> m.bo.stopsNamed(st.name).filter { m.bo.accepts(st, it) && it.lat != 0.0 }.distinctBy { it.lat to it.lon }.map { SlupekMapy(st, it.id, it.lat, it.lon, m.rodzajSlupka(it)) } } }

/** Położenie, dopóki ekran jest widoczny: najpierw szybko i dokładnie, potem co kilkanaście sekund. */
@Composable
private fun SledzOkolice(q: Okolica, m: Miasto) { val c = LocalContext.current; val o = LocalLifecycleOwner.current
    LaunchedEffect(m) { o.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { if (!wlaczoneGps(c)) { if (q.l == null) q.blad = "Lokalizacja w telefonie jest wyłączona"; return@repeatOnLifecycle }; q.blad = null
        withTimeoutOrNull(20000) { polozenia(c, 1000).transformWhile { emit(it); it.dokl > 25 }.collect { q.ustaw(m, it) } }; if (q.l == null) q.blad = "Nie udało się ustalić położenia"
        polozenia(c, 15000).collect { q.ustaw(m, it) } } }
    LaunchedEffect(m, q.l == null) { if (q.l != null) q.dokladnie(m) } }

/** Home: odjazdy z najbliższego przystanku, mapka okolicy, ulubione rozkłady i przystanki. */
@Composable
fun Home(s: Stan, m: Miasto) = BoxWithConstraints(Modifier.fillMaxSize().semantics { paneTitle = "Home" }) { val c = LocalContext.current; val q = s.okolica; remember(m.kod) { q.dla(m.kod) }; var zgoda by remember { mutableStateOf(maZgode(c)) }; if (zgoda) SledzOkolice(q, m)
    val prosba = zgodaNaPolozenie { zgoda = it; q.blad = if (it) null else "Aplikacja nie ma dostępu do położenia" }; val st = q.wybrany ?: q.l?.firstOrNull()?.first; val al = s.alerty.filter { !it.info }; val sz = maxWidth; val wys = maxHeight; val ulub = s.lubianeRozklady.isNotEmpty() || s.lubianePrzystanki.isNotEmpty()
    val gora = @Composable { q.inne?.takeIf { it !in s.nieTo }?.let { InneMiasto(s, it) }; Box(Modifier.padding(horizontal = 16.dp)) { PasekUtrudnien(s, m, al) } }
    val brak: @Composable () -> Unit = { val bl = q.blad
        if (zgoda && bl == null && q.l == null) Column(Modifier.fillMaxWidth().padding(vertical = 56.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) { Kolko(46.dp); T("Trwa wyszukiwanie najbliższego przystanku", w = FontWeight.Medium) }
        else Pusto(if (q.l != null) "Brak przystanków w pobliżu" else bl ?: "Odjazdy z najbliższego przystanku", ikona = if (q.l != null || bl != null) "uwaga" else "namierz") { if (q.l == null) PrzyciskT(if (zgoda) "Spróbuj ponownie" else "Włącz położenie") { if (zgoda && !wlaczoneGps(c)) runCatching { c.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } else { if (zgoda) { zgoda = false }; prosba() } } } }
    if (sz >= SZEROKO) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1.1f).fillMaxHeight()) { gora(); if (st == null) brak() else Tablica(s, m, st, null, Modifier.weight(1f)) }
        if (st != null || ulub) Column(Modifier.weight(1f).fillMaxHeight().padding(top = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(14.dp)) { if (st != null) Mapka(s, m, Modifier.weight(1f).fillMaxWidth()); if (ulub) Column(Modifier.heightIn(max = wys * (if (st != null) .46f else 1f)).verticalScroll(rememberScrollState())) { Ulubione(s, m) } } }
    else if (st != null && !ulub && wys >= 480.dp) Column(Modifier.fillMaxSize()) { gora(); Tablica(s, m, st, if (wys < 560.dp) 4 else if (wys < 700.dp) 5 else 6, Modifier); Mapka(s, m, Modifier.padding(top = 14.dp).weight(1f).fillMaxWidth()) }
    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { gora()
        if (st == null) brak() else { Tablica(s, m, st, if (wys < 560.dp) 4 else if (wys < 700.dp) 5 else 6, Modifier); Mapka(s, m, Modifier.padding(16.dp, 14.dp, 16.dp, 4.dp).fillMaxWidth().height((wys * .3f).coerceIn(180.dp, 280.dp))) }
        if (ulub) Column(Modifier.padding(horizontal = 16.dp)) { Ulubione(s, m) } } }

/** Tablica przystanku: [ile] wierszy albo (null) lista na całą wysokość. */
@Composable
private fun Tablica(s: Stan, m: Miasto, st: StopSel, ile: Int?, modifier: Modifier) { val k = Zi.k; val q = s.okolica; val t = tablica(m, st); val l = t.l?.let { t.nastepne() }
    Column(modifier) { Row(Modifier.fillMaxWidth().padding(end = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).dotyk("Wszystkie odjazdy z przystanku") { s.nav.idz(Ekran.Przystanek(st)) }.padding(16.dp, 9.dp, 4.dp, 9.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(st.name + (st.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f, false).semantics { heading() }, 20.sp, FontWeight.Bold, max = 2); q.l?.firstOrNull { it.first == st }?.let { T("${it.second} m", size = 13.5.sp, color = k.muted, max = 1) } }
            if (q.wybrany != null) Przycisk("namierz", "Najbliższy przystanek") { q.wybrany = null }; Gwiazda(s.lubi(st)) { s.przelacz(st) } }
        @Composable fun stany(): Boolean { if (l == null && t.brak) BrakPolaczenia { s.wczytaj(m.kod) } else if (l == null) Box(Modifier.fillMaxWidth().height((46 * (ile ?: 6)).dp), Alignment.Center) { Kolko() } else if (l.isEmpty()) Pusto("Brak odjazdów", ikona = "nav_dep") else return false; return true }
        if (!stany()) { if (ile != null) l!!.take(ile).forEachIndexed { i, b -> WierszOdjazdu(b, m, t.teraz, i % 2 == 0) { s.otworzKurs(b) } } else Powieksz(Modifier.weight(1f)) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) { itemsIndexed(l!!.take(60)) { i, b -> WierszOdjazdu(b, m, t.teraz, i % 2 == 0) { s.otworzKurs(b) } } } } } } }

/** Mapka okolicy: gotowy obraz (przewija się razem z ekranem i nie trzyma w pamięci drugiej mapy), a na nim słupki. Dotknięty przystanek trafia na tablicę, dotknięcie obok otwiera mapę. */
@Composable
private fun Mapka(s: Stan, m: Miasto, modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds().background(if (Zi.k.dark) Color(0xFF1A1E23) else Color(0xFFE9ECEF))) { val q = s.okolica; val p = q.p ?: return@BoxWithConstraints; val c = LocalContext.current; val k = Zi.k; val dn = LocalDensity.current.density; val w = maxWidth.value; val h = maxHeight.value; val ob = remember(dn) { Obrazki(c, dn) }
    val g0 = q.mig; val stary = g0 == null || g0.w != w || g0.h != h || g0.dark != k.dark || distM(g0.lat, g0.lon, p.lat, p.lon) > 60
    if (stary) LaunchedEffect(m, w, h, k.dark, (p.lat * 2000).toInt(), (p.lon * 2000).toInt()) { val z = powiekszenie(q.slupki, p, w, h); if (g0 == null) q.mig = Migawka(null, p.lat, p.lon, z, w, h, k.dark); val b = podklad(c, k.dark, p.lat, p.lon, z, w, h, dn); q.mig = Migawka(b, p.lat, p.lon, z, w, h, k.dark) }
    // bez połączenia podkładu może nie być: słupki są od razu, a obraz dochodzi, gdy sieć wróci
    else if (g0.b == null && !BEZ_MAPY) CoCzas(20000, g0) { podklad(c, k.dark, g0.lat, g0.lon, g0.z, w, h, dn)?.let { q.mig = Migawka(it, g0.lat, g0.lon, g0.z, w, h, k.dark) } }
    val g1 = q.mig ?: return@BoxWithConstraints; val g = remember(g1, w, h) { g1.wRamce(w, h) }; val st = q.wybrany ?: q.l?.firstOrNull()?.first; val otworz = { s.mapaMiejsca(p.lat, p.lon) }
    if (g.b != null) Image(remember(g) { g.b.asImageBitmap() }, null, Modifier.fillMaxSize(), contentScale = ContentScale.None)
    Spacer(Modifier.fillMaxSize().semantics { contentDescription = "Mapa okolicy"; onClick("Otwórz mapę") { otworz(); true } }
        .pointerInput(g, q.slupki) { detectTapGestures { a -> val x = q.slupki.map { it to (Offset(g.x(it.lon) * dn, g.y(it.lat) * dn) - a).getDistance() / dn }.minByOrNull { it.second }?.takeIf { it.second < 26 }?.first; if (x == null) otworz() else q.wybrany = x.st.takeIf { it != q.l?.firstOrNull()?.first } } }
        .drawWithCache { val r = 17f; val wid = q.slupki.map { Triple(it, g.x(it.lon), g.y(it.lat)) }.filter { it.second in -r..g.w + r && it.third in -r..g.h + r }; val napis = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(c, R.font.roboto_500); textSize = 12f * dn }; val obwodka = Paint(napis).apply { style = Paint.Style.STROKE; strokeWidth = 3.4f * dn; strokeJoin = Paint.Join.ROUND; color = k.bg.toArgb() }; napis.color = k.fg.toArgb()
            val nazwy = podpisy(wid, g, st, r, dn, napis)
            onDrawBehind { val cv = drawContext.canvas.nativeCanvas; val x0 = g.x(p.lon) * dn; val y0 = g.y(p.lat) * dn
                drawCircle(Color(0xFF1A73E8).copy(alpha = .16f), (p.dokl.coerceAtMost(400f) / (40075016.7 * cos(p.lat * PI / 180) / (512 * 2.0.pow(g.z)))).toFloat().coerceAtLeast(12f) * dn, Offset(x0, y0))
                val wyb = wid.filter { it.first.st == st }; listOf(4.2f to k.fg, 3f to k.mark).forEach { (o0, kol) -> val o = (r / 2 + o0) * dn; wyb.forEach { (_, x, y) -> drawRect(kol, Offset(x * dn - o, y * dn - o), Size(2 * o, 2 * o)) } }
                (wid.filter { it.first.st != st }.asReversed() + wyb).forEach { (e, x, y) -> val b = ob.przystanek(e.rodzaj, r); cv.drawBitmap(b, x * dn - b.width / 2f, y * dn - b.height / 2f, null) }
                nazwy.forEach { (t, x, y) -> cv.drawText(t, x, y, obwodka) }; nazwy.forEach { (t, x, y) -> cv.drawText(t, x, y, napis) }
                drawCircle(Color.White, 8 * dn, Offset(x0, y0)); drawCircle(Color(0xFF1A73E8), 5.8f * dn, Offset(x0, y0)) } })
    ZrodlaMapy(0.dp) }

/** nazwy przystanków bez nakładania: na symbole, na siebie i poza brzeg; najpierw wybrany i najbliższe */
private fun podpisy(wid: List<Triple<SlupekMapy, Float, Float>>, g: Migawka, st: StopSel?, r: Float, d: Float, p: Paint): List<Triple<String, Float, Float>> { val zaj = ArrayList<FloatArray>(); wid.forEach { (e, x, y) -> val q = r / 2 + (if (e.st == st) 4 else 0); zaj.add(floatArrayOf(x - q, y - q, x + q, y + q)) }; zaj.add(floatArrayOf(g.w - 42, g.h - 42, g.w, g.h)); zaj.add(floatArrayOf(g.w / 2 - 9, g.h / 2 - 9, g.w / 2 + 9, g.h / 2 + 9)); val out = ArrayList<Triple<String, Float, Float>>()
    wid.groupBy { it.first.st }.entries.sortedBy { if (it.key == st) 0 else 1 }.forEach { (n, l) -> val tw = p.measureText(n.name) / d; val th = 13f
        for ((_, x, y) in l) { val o = r / 2 + (if (n == st) 7 else 4); val gdzie = listOf(x + o to y - th / 2, x - o - tw to y - th / 2, x - tw / 2 to y - o - th, x - tw / 2 to y + o).firstOrNull { (a, b) -> a > 3 && b > 3 && a + tw < g.w - 3 && b + th < g.h - 3 && zaj.none { a < it[2] && a + tw > it[0] && b < it[3] && b + th > it[1] } } ?: continue
            zaj.add(floatArrayOf(gdzie.first - 2, gdzie.second - 1, gdzie.first + tw + 2, gdzie.second + th + 1)); out.add(Triple(n.name, gdzie.first * d, (gdzie.second + 11f) * d)); break } }; return out }

/** tak blisko, jak się da, żeby w kadrze było kilka najbliższych przystanków */
private fun powiekszenie(l: List<SlupekMapy>, p: Polozenie, w: Float, h: Float): Double { val n = l.map { it.st }.distinct().size.coerceAtMost(5); var z = 16.2
    while (z > 13.6) { val g = Migawka(null, p.lat, p.lon, z, w, h, false); if (l.filter { g.x(it.lon) in 16f..w - 16 && g.y(it.lat) in 16f..h - 16 }.map { it.st }.distinct().size >= n) break; z -= .2 }; return z }

/** obraz podkładu rysowany raz, poza ekranem */
private suspend fun podklad(c: Context, dark: Boolean, la: Double, lo: Double, z: Double, w: Float, h: Float, d: Float): Bitmap? { if (BEZ_MAPY || w < 1 || h < 1) return null; val json = withContext(Dispatchers.IO) { stylMapy(c, dark) }
    return withTimeoutOrNull(30000) { suspendCancellableCoroutine { k -> MapLibre.getInstance(c); val sn = MapSnapshotter(c, MapSnapshotter.Options(w.toInt(), h.toInt()).withPixelRatio(d).withLogo(false).withAttribution(false).withCameraPosition(CameraPosition.Builder().target(LatLng(la, lo)).zoom(z).build()).withStyleBuilder(Style.Builder().fromJson(json)))
        k.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { sn.cancel() } }; sn.start({ x -> if (k.isActive) k.resume(x.bitmap) }, { if (k.isActive) k.resume(null) }) } } }

/** Ulubione rozkłady (z najbliższymi godzinami) i przystanki. */
@Composable
private fun Ulubione(s: Stan, m: Miasto) { val k = Zi.k; val minuta by produceState(0) { while (true) { kotlinx.coroutines.delay(20000); value += 1 } }
    Podtytul("Ulubione", Modifier.padding(top = 12.dp, bottom = 6.dp))
    s.lubianeRozklady.forEach { (u, r) -> key(u.id, u.di, u.si) { UlubionyRozklad(s, m, u, r, minuta) } }
    s.lubianePrzystanki.forEach { p -> Kreska(); Row(Modifier.fillMaxWidth().dotyk { s.nav.idz(Ekran.Przystanek(p)) }.heightIn(min = 48.dp).padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(40.dp), Alignment.Center) { Ikona("slupek", 19.dp, k.muted) }; T(p.name + (p.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f), 15.5.sp, max = 2); Ikona("prawo", 15.dp, k.muted) } } }

@Composable
private fun UlubionyRozklad(s: Stan, m: Miasto, u: Ulubiony, r: Route, minuta: Int) { val k = Zi.k; val w by liczone(m, u, minuta) { m.skrot(u, r) }; var ost by remember { mutableStateOf<Skrot?>(null) }; w?.getOrNull()?.let { ost = it }; val x = ost; if (w?.isSuccess == true && w?.getOrNull() == null) return
    Kreska(); Row(Modifier.fillMaxWidth().dotyk { s.nav.idz(Ekran.Rozklad(r.id, u.di, x?.si ?: u.si)) }.heightIn(min = 54.dp).padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.widthIn(min = 40.dp)) { Znak(r, m.pal, 31.dp) }
        Column(Modifier.weight(1f)) { T(x?.stop ?: u.n, size = 15.5.sp, w = FontWeight.Medium, max = 1); T(x?.head ?: "", size = 13.5.sp, color = k.muted, max = 1) }; x?.godz?.let { T(it.joinToString("   "), size = 14.5.sp, align = TextAlign.End, max = 1) } } }

class Skrot(val si: Int, val stop: String, val head: String, val godz: List<String>)
/** najbliższe odjazdy ulubionego rozkładu; null – linia nie staje już na tym przystanku */
private fun Miasto.skrot(u: Ulubiony, r: Route): Skrot? { val d = z.line(r).dirs.getOrNull(u.di) ?: return null
    // numer wiersza zmienia się razem z rozkładem – pewna jest nazwa przystanku
    val si = u.si.takeIf { it in d.stops.indices && (u.n.isEmpty() || tt.name(d, it) == u.n) } ?: d.stops.indices.firstOrNull { tt.name(d, it) == u.n } ?: return null; val teraz = Math.floor(clock.nowM()); val dzis = clock.today()
    val t = (-1..1).flatMap { i -> tt.depsTw(d, si, d.planOn(dzis + i)).map { it.t + i * 1440 } }.filter { it >= teraz }.sorted().take(3); return Skrot(si, tt.name(d, si), d.head, t.map { "%d:%02d".format(it / 60 % 24, it % 60) }) }

package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.Alert
import io.github.plazel.zbiorkominfo.core.MapData
import io.github.plazel.zbiorkominfo.core.Objazd
import io.github.plazel.zbiorkominfo.core.Route
import io.github.plazel.zbiorkominfo.core.RysunekObjazdu
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.maplibre.geojson.Feature
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/** wynik odczytany z komunikatów miasta – tylko przy włączonej opcji „Pokazuj objazdy” (BETA), liczony poza wątkiem ekranu */
@Composable
private fun <T : Any> zKomunikatow(s: Stan, m: Miasto, klucz: Any?, f: (List<Alert>) -> T?): T? { var w by remember(m, klucz) { mutableStateOf<T?>(null) }; val wl = s.objazdy; val k = s.alerty
    LaunchedEffect(m, klucz, wl, k) { w = if (!wl || klucz == null || k.isEmpty()) null else withContext(Dispatchers.IO) { runCatching { f(k) }.getOrNull() } }; return w }

/** zmiany trasy linii teraz: kierunek → zmiana */
@Composable
fun objazdyLinii(s: Stan, m: Miasto, r: Route?): Map<Int, Objazd>? = zKomunikatow(s, m, r?.id) { k -> r?.let { m.objazdy.dla(it, m.z.line(it), m.komunikatyOd, k, m.clock.ms()) } }

/** dzisiejsze kursy odwołane: linia → kierunek → (numer profilu, minuta początku) */
@Composable
fun odwolaneKursy(s: Stan, m: Miasto, l: List<Route>): Map<String, Map<Int, Set<Pair<Int, Int>>>>? = zKomunikatow(s, m, l.map { it.id }.distinct().ifEmpty { null }) { k -> l.distinctBy { it.id }.mapNotNull { r -> m.objazdy.odwolane(r, m.z.line(r), m.komunikatyOd, k, m.clock.ms(), m.clock.today())?.let { r.id to it } }.toMap().ifEmpty { null } }

/** po którym z pokazanych wierszy stoją przystanki objazdu */
fun Objazd.kotwica(si: List<Int>): Int? = if (dodane.isEmpty()) null else si.filter { it <= poSi }.maxOrNull()

/** funkcja próbna */
@Composable
fun Beta(kolor: Color, size: TextUnit = 10.sp) = T("BETA", Modifier.rog(Rog.maly).ramka(kolor).padding(4.dp, 1.dp), size, FontWeight.Bold, kolor, max = 1, lh = 1.2f)

@Composable
fun ZnakObjazdu(modifier: Modifier = Modifier) { val na = naTle(Zi.k.alert); Row(modifier.rog(Rog.maly).background(Zi.k.alert).padding(8.dp, 4.dp).semantics(true) { contentDescription = "Tymczasowa zmiana trasy, funkcja próbna" }, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Ikona("objazd", 15.dp, na, bg = Zi.k.alert); T("Trasa zmieniona", size = 13.sp, w = FontWeight.Bold, color = na, max = 1); Beta(na) } }

/** Przystanki obsługiwane tylko na objeździe (bez godzin – nie ma ich w rozkładzie). [x] – odległość linii trasy od brzegu, [tekst] – miejsce nazwy. */
@Composable
fun PrzystankiObjazdu(m: Miasto, o: Objazd, lc: Color, x: Int = 20, tekst: Int = 40, szer: Float = 2f) = Column { val k = Zi.k; val tlo = k.alert.copy(alpha = .13f).compositeOver(k.bg)
    o.dodane.forEach { a -> val st = m.ix.stops[a.id] ?: return@forEach
        Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).background(tlo).drawBehind { val px = x.dp.toPx(); val y = size.height / 2; drawLine(lc, Offset(px, -.5f), Offset(px, size.height + .5f), szer.dp.toPx()); drawCircle(tlo, 5.dp.toPx(), Offset(px, y)); drawCircle(k.alert, 5.dp.toPx(), Offset(px, y), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))) }.padding(start = tekst.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(st.name, size = 15.5.sp, w = FontWeight.Medium, color = k.alert, styl = if (a.bez) FontStyle.Italic else null); if (a.bez) T("bez zatrzymania", size = 13.sp, color = k.alert) }; Slupek(st.pole, st.rail, size = 13f) } } }

/** przystanek pominięty: w miejscu tabeli odjazdów */
@Composable
fun NieobslugiwanyObjazd() = Column(Modifier.fillMaxWidth().padding(vertical = 26.dp, horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) { Ikona("uwaga", 46.dp, Zi.k.alert); T("Przystanek nieobsługiwany w związku z objazdem", size = 17.sp, w = FontWeight.Medium, align = androidx.compose.ui.text.style.TextAlign.Center) }

/** Objazdy zaznaczonych linii (najwyżej czterech) albo śledzonego kursu: droga objazdu w kolorze linii z czerwoną obwódką, odcinek bez kursów szary, pominięte przystanki przekreślone. */
@Composable
fun ObjazdNaMapie(s: Stan, m: Miasto, z: MapaZi, ge: MapData?, linie: List<Route>, /** wybrany kierunek linii (bez wpisu – oba) */ di: Map<String, Int?>) { val ok = s.objazdy && ge != null && linie.size in 1..4; val k = s.alerty; val dark = Zi.k.dark
    LaunchedEffect(z, ge, linie.map { it.id }, di, k, ok) { val l = ArrayList<Feature>(); val x = ArrayList<Feature>(); fun p(q: DoubleArray) = Point.fromLngLat(RysunekObjazdu.lon(q), RysunekObjazdu.lat(q))
        if (ok) withContext(Dispatchers.IO) { linie.forEach { r -> runCatching { val q = m.z.line(r); m.objazdy.dla(r, q, m.komunikatyOd, k, m.clock.ms())?.values?.forEach { o -> if (di[r.id] != null && o.di != di[r.id]) return@forEach; val g = m.rysunekObjazdu(r, q, o) ?: return@forEach
            if (g.poza.size > 1) l.add(Feature.fromGeometry(LineString.fromLngLats(g.poza.map(::p)), props("t" to 0))); g.objazd.forEach { c -> l.add(Feature.fromGeometry(LineString.fromLngLats(c.map(::p)), props("t" to 1, "c" to kolorTrasy(r, m.pal, dark)))) }
            g.pominiete.forEach { id -> m.ix.stops[id]?.let { x.add(Feature.fromGeometry(Point.fromLngLat(it.lon, it.lat), props("id" to id))) } } } } } }
        z.set("objazd", l); z.set("objazdX", x) } }

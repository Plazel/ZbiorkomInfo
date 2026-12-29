package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Wynik liczony poza głównym wątkiem; null – jeszcze liczony, błąd – brak połączenia. */
@Composable
fun <V> liczone(vararg klucze: Any?, f: suspend () -> V): State<Result<V>?> = produceState<Result<V>?>(null, *klucze) { value = withContext(Dispatchers.IO) { runCatching { f() } } }

@Composable
fun BrakPolaczenia(ponow: () -> Unit) { PoPowrocieSieci(ponow); Pusto("Brak połączenia z internetem", "Tego rozkładu nie ma jeszcze w telefonie.", "uwaga") { PrzyciskT("Spróbuj ponownie", onClick = ponow) } }

/** szacowana szerokość znaku linii w jednostkach dp – do układania w wiersze */
private fun szer(r: Route) = if (okragly(r) || r.n.length <= 3 && r.t != "rail" || r.t == "rail" && r.n.length <= 2) 42f else maxOf(42f, 14f + r.n.length * 8.6f)
fun wiersze(l: List<Route>, w: Float, gap: Float = 9f): List<List<Route>> { val out = ArrayList<List<Route>>(); var c = ArrayList<Route>(); var x = 0f; l.forEach { val s = szer(it); if (c.isNotEmpty() && x + s > w + .5f) { out.add(c); c = ArrayList(); x = 0f }; c.add(it); x += s + gap }; if (c.isNotEmpty()) out.add(c); return out }

@Composable
fun ListaLinii(s: Stan, m: Miasto) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = maxWidth.value - 32; val rows = remember(m, w) { m.sekcje.map { it to wiersze(it.lines, w) } }; val otworz = { r: Route -> s.nav.idz(Ekran.Linia(r.id)) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
        item("al") { PasekUtrudnien(s, m, Alerts.traffic(s.alerty), modifier = Modifier.pelnaSzerokosc()) }
        rows.forEachIndexed { i, (sec, rs) -> item("n$i") { Column(Modifier.padding(top = 16.dp)) { Naglowek(sec.icon, sec.name) } }; itemsIndexed(rs, key = { j, _ -> "$i-$j" }) { _, r -> Wiersz(r, m, otworz) }; if (i < rows.size - 1) item("k$i") { Kreska(Modifier.padding(top = 5.dp)) } }
    }
}
@Composable private fun Naglowek(ik: String, t: String) = Row(Modifier.padding(bottom = 12.dp).semantics(true) { heading() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ikona(ik, 32.dp); T(t, size = 16.sp, w = FontWeight.Medium) }
@Composable fun Wiersz(l: List<Route>, m: Miasto, f: (Route) -> Unit) = Row(Modifier.padding(bottom = 9.dp), Arrangement.spacedBy(9.dp)) { l.forEach { r -> Znak(r, m.pal) { f(r) } } }

/** Nagłówek linii: symbol pojazdu, znak linii, skąd i dokąd. */
@Composable
fun NaglowekLinii(m: Miasto, r: Route, od: String, dokad: String) = Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { val k = Zi.k
    Ikona(Sections.icon(r, m.kod), 40.dp); Znak(r, m.pal, 52.dp)
    Column(Modifier.weight(1f).drawBehind { val x = 6.dp.toPx(); val a = 12.dp.toPx(); val b = size.height - 13.dp.toPx(); drawCircle(k.muted, 4.2.dp.toPx(), Offset(x, a), style = Stroke(1.8.dp.toPx())); var y = a + 9.dp.toPx(); while (y < b - 8.dp.toPx()) { drawCircle(k.fg, .9.dp.toPx(), Offset(x, y)); y += 4.dp.toPx() }; drawCircle(k.fg, 5.8.dp.toPx(), Offset(x, b)) }.padding(start = 22.dp), Arrangement.spacedBy(3.dp)) {
        T(od, size = 15.5.sp, color = k.muted, max = 2); T(dokad, size = 18.sp, w = FontWeight.Medium, max = 3, modifier = Modifier.semantics { heading() }) } }

@Composable
fun Tygodnie(span: Span?, ustaw: (Int) -> Unit) { if (span == null) return
    Row(verticalAlignment = Alignment.CenterVertically) { Przycisk("lewo", "Poprzedni tydzień", enabled = span.i > 0, size = 38.dp, ic = 18.dp) { ustaw(span.i - 1) }; T("${maxOf(span.monday, span.a).dm} – ${(span.monday + 6).dm}", size = 14.5.sp, max = 1); Przycisk("prawo", "Następny tydzień", enabled = span.i < span.mondays.size - 1, size = 38.dp, ic = 18.dp) { ustaw(span.i + 1) } } }

/** Zakładki na ciemnym pasku (dni, kierunki). */
@Composable
fun Zakladki(t: List<Triple<String, String?, Boolean>>, on: Int, wybierz: (Int) -> Unit) = Row(Modifier.fillMaxWidth().background(Zi.k.head).then(if (t.size > 3) Modifier.horizontalScroll(rememberScrollState()) else Modifier).height(IntrinsicSize.Min)) { val k = Zi.k
    t.forEachIndexed { i, (a, b, szczeg) -> val z = i == on
        Column((if (t.size > 3) Modifier.widthIn(min = 104.dp) else Modifier.weight(1f)).fillMaxHeight().drawBehind { if (z && t.size > 1) drawRect(if (szczeg) k.mark else k.headFg, Offset(0f, size.height - 3.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx())) }.dotyk(enabled = t.size > 1, tlo = Color.White.copy(alpha = .12f)) { wybierz(i) }.padding(8.dp, 11.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            T(a, size = 14.sp, w = FontWeight.Medium, color = if (szczeg) Color(0xFFFFE27A) else if (z) k.headFg else k.headFg.copy(alpha = .68f), align = TextAlign.Center); if (!b.isNullOrEmpty()) T(b, size = 12.sp, color = k.headFg.copy(alpha = .75f), align = TextAlign.Center) } } }

@Composable
fun StronaLinii(s: Stan, m: Miasto, e: Ekran.Linia) {
    val r = m.ix.byId[e.id] ?: run { Pusto("Nie znaleziono linii"); return }; var wk by rememberSaveable(e.id) { mutableIntStateOf(0) }; var kier by rememberSaveable(e.id) { mutableIntStateOf(0) }; var pon by remember { mutableIntStateOf(0) }
    val v by liczone(m, e.id, wk, s.bezWariantow, s.bezZajezdni, pon) { m.views.line(m.z.line(r), wk, s.bezWariantow, s.bezZajezdni) }
    val w = v?.getOrNull(); if (v != null && w == null) { BrakPolaczenia { pon++ }; return }
    if (w == null) { Column(Modifier.padding(horizontal = 16.dp)) { NaglowekLinii(m, r, r.ends.firstOrNull() ?: "", r.ends.lastOrNull() ?: ""); Wczytywanie() }; return }
    val k = Zi.k; val lc = kolorLinii(r, m.pal, k).let { if (r.t == "night" && k.dark) k.grey else it }; val dir = w.dirs.getOrNull(kier) ?: w.dirs.firstOrNull(); var fan by rememberSaveable(e.id) { mutableStateOf<String?>(null) }
    @Composable fun wiersz(d: LineDir, i: Int, x: LineRow) = Column { WierszTrasy(x.name, x.pole, x.rail, lc, i == 0, i == d.rows.size - 1, x.end, x.variant, x.onRequest, i % 2 == 0, on = x.enabled) { s.nav.idz(Ekran.Rozklad(r.id, d.di, x.si)) }; x.breakAfter?.let { T(it, Modifier.padding(40.dp, 8.dp), 13.5.sp, color = k.muted) } }
    BoxWithConstraints { val obok = maxWidth >= SZEROKO && w.dirs.size > 1 && w.fan == null
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 28.dp)) {
        item { NaglowekLinii(m, r, if (kier == 1 && w.dirs.size > 1) w.to else w.from, if (kier == 1 && w.dirs.size > 1) w.dirs[1].head else w.to); PasekUtrudnien(s, m, Alerts.forLine(r, s.alerty), true, Modifier.pelnaSzerokosc())
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) { Tygodnie(w.span) { wk = it }; Przycisk("nav_map", "Pokaż linię na mapie") { s.mapaLinii(listOf(r.id)) } } }
        val f = w.fan
        if (f != null) { item { Zakladki(listOf(Triple(w.to, null, false)), 0) {} }; f.forEachIndexed { gi, g -> item("f$gi") { Column { Row(Modifier.fillMaxWidth().background(if (gi % 2 == 0) k.stripe else k.bg).dotyk { fan = if (fan == g.name) null else g.name }.padding(12.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { T(g.name, Modifier.weight(1f), w = FontWeight.Medium); Ikona(if (fan == g.name) "gora" else "dol", 16.dp, k.muted) }
                if (fan == g.name) { val d = w.line.dirs[0]; val p = d.pats[g.pats[0]]; p.forEachIndexed { j, si -> val st = m.tt.stop(d, si); WierszTrasy(st.name, st.pole, st.rail, lc, j == 0, j == p.size - 1, j == 0 || j == p.size - 1, false, d.stops[si].onRequest, j % 2 == 0, on = j < p.size - 1) { s.nav.idz(Ekran.Rozklad(r.id, 0, si)) } } } } } } }
        else if (obok) item { Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { w.dirs.forEach { d -> Column(Modifier.weight(1f)) { Zakladki(listOf(Triple(d.head, null, false)), 0) {}; d.rows.forEachIndexed { i, x -> wiersz(d, i, x) } } } } }
        else if (dir != null) { item { if (w.dirs.size > 1) Zakladki(w.dirs.map { Triple(it.head, null, false) }, w.dirs.indexOf(dir)) { kier = it } }
            itemsIndexed(dir.rows, key = { _, x -> "${dir.di}-${x.si}" }) { i, x -> wiersz(dir, i, x) } }
        item { Zrodlo(listOf(w.line.op)) }
    } }
}

@Composable
fun Zrodlo(ops: List<String>) { val l = ops.mapNotNull { Sources.of(it) }.distinct(); if (l.isNotEmpty()) { val uri = androidx.compose.ui.platform.LocalUriHandler.current; Row(Modifier.padding(top = 14.dp).dotyk { runCatching { l[0].second.takeIf { it.isNotEmpty() }?.let(uri::openUri) } }.padding(vertical = 6.dp)) { T("Źródło: " + l.joinToString(", ") { it.first }, size = 12.5.sp, color = Zi.k.muted) } } }

/** Wiersz przystanku z kolorową linią trasy. */
@Composable
fun WierszTrasy(n: String, pole: String, rail: Boolean, lc: Color, first: Boolean, last: Boolean, end: Boolean, variant: Boolean, req: Boolean, pas: Boolean, min: String? = null, teraz: Boolean = false, on: Boolean = true, onClick: () -> Unit) { val k = Zi.k; val bg = if (pas) k.stripe else k.bg
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).background(bg).drawBehind { val x = 20.dp.toPx(); val y = size.height / 2; val z = 2.dp.toPx(); if (!variant) drawLine(lc, Offset(x, if (first) y else -0.5f), Offset(x, if (last) y else size.height + .5f), z) else drawLine(lc.copy(alpha = .4f), Offset(x, if (first) y else 0f), Offset(x, if (last) y else size.height), z)
        val c = Offset(if (variant) x + 8.dp.toPx() else x, y); if (variant) drawLine(lc.copy(alpha = .4f), Offset(x, y), c, z); if (end || teraz) drawCircle(lc, 6.5.dp.toPx(), c) else { drawCircle(k.bg, 5.dp.toPx(), c); drawCircle(if (variant) lc.copy(alpha = .55f) else lc, 5.dp.toPx(), c, style = Stroke(z)) } }.dotyk(enabled = on, onClick = onClick).padding(start = if (variant) 48.dp else 40.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (min != null) T(min, Modifier.width(34.dp), 14.sp, color = k.muted, align = TextAlign.End); if (min != null) Spacer(Modifier.width(12.dp))
        Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { T(n, Modifier.weight(1f, false), 15.5.sp, if (end || teraz) FontWeight.Bold else FontWeight.Normal, if (variant) k.muted else k.fg); if (req) Ikona("zadanie", 15.dp, k.muted, opis = "na żądanie") }
        Spacer(Modifier.width(8.dp)); Slupek(pole, rail) } }

@Composable
fun RozkladPrzystanku(s: Stan, m: Miasto, e: Ekran.Rozklad) {
    val r = m.ix.byId[e.id] ?: run { Pusto("Nie znaleziono linii"); return }; var wk by rememberSaveable(e.id) { mutableIntStateOf(0) }; var fan by rememberSaveable(e.id, e.si) { mutableStateOf<String?>(null) }; var pon by remember { mutableIntStateOf(0) }; var tab by rememberSaveable(e.id, e.di, wk) { mutableIntStateOf(-1) }
    val minuta by produceState(0) { while (true) { kotlinx.coroutines.delay(30000); value = value + 1 } }
    val v by liczone(m, e, wk, s.bezWariantow, s.bezZajezdni, fan, pon, minuta) { m.views.stop(m.z.line(r), e.di, e.si, wk, r, s.bezWariantow, s.bezZajezdni, fan) }
    var ost by remember { mutableStateOf<StopTimetable?>(null) }; v?.getOrNull()?.let { ost = it }; val w = ost; val k = Zi.k
    if (v?.isFailure == true) { BrakPolaczenia { pon++ }; return }; if (w == null) { Column(Modifier.padding(horizontal = 16.dp)) { NaglowekLinii(m, r, "", ""); Wczytywanie() }; return }
    val lc = kolorLinii(r, m.pal, k).let { if (r.t == "night" && k.dark) k.grey else it }; val dzis = w.columns.indexOfFirst { it.today }; val t = (if (tab < 0) maxOf(0, dzis) else tab).coerceIn(0, maxOf(0, w.columns.size - 1))
    val przyciski = @Composable {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
                val odwr = remember(w) { m.wPrzeciwna(w.line, w.di, w.si) }; if (odwr != null) Przycisk("kierunek", "Przeciwny kierunek", size = 42.dp) { s.nav.zamien(Ekran.Rozklad(e.id, odwr.first, odwr.second)) }
                Przycisk("slupek", "Wszystkie odjazdy z przystanku", size = 42.dp) { s.nav.idz(Ekran.Przystanek(StopSel(w.stop.name, m.kod, if (w.stop.pole.isNotEmpty() && !w.stop.rail) listOf(w.stop.pole) else emptyList(), if (m.kod == "all" && w.stop.area in StopSel.TRI3) w.stop.area else null))) }
                Tygodnie(w.span) { wk = it }; Przycisk("nav_map", "Pokaż linię na mapie", size = 42.dp) { s.mapaLinii(listOf(r.id), w.stop.id) }; Gwiazda(s.lubi(Ulubiony(e.id, w.di, w.si)), 42.dp) { s.przelacz(Ulubiony(e.id, w.di, w.si, w.stop.name)) } }
    }
    val godziny = @Composable { obok: Boolean -> Column {
            w.noRun?.let { q -> Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).background(k.panel).dotyk(enabled = q.next != null) { q.next?.let { n -> w.span?.let { sp -> wk = sp.mondays.indexOfFirst { it == n.monday }.coerceAtLeast(0) } } }.padding(14.dp), Arrangement.spacedBy(3.dp)) { T(q.text, w = FontWeight.Medium); q.next?.let { T("Najbliższy kurs w dniu ${it.dmy}", color = k.muted) } } }
            if (w.columns.isNotEmpty()) { val nag = w.columns.map { Triple(it.title, it.dates, it.col.special) }
                if (obok) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { w.columns.forEachIndexed { i, c -> Column(Modifier.weight(1f)) { Zakladki(listOf(nag[i]), 0) {}; Godziny(c) } } }
                else { Zakladki(nag, t) { tab = it }; Godziny(w.columns[t]) } }
            val pokaz = if (obok) w.columns else listOfNotNull(w.columns.getOrNull(t)); val lit = pokaz.flatMap { c -> c.rows.flatMap { h -> h.cells.map { it.letter } } }.toHashSet(); val tla = pokaz.flatMap { c -> c.rows.flatMap { h -> h.cells.map { it.tw } } }.toHashSet()
            Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(5.dp)) {
                w.notes.filter { it.key in lit }.forEach { n -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(n.key, Modifier.width(16.dp), 14.sp, FontWeight.Medium, k.alert); T(n.text, size = 14.sp) } }
                w.twNotes.filter { it.first in tla }.forEach { (i, x) -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.size(16.dp).background(if (i == 1) k.tw1 else k.tw2)); T(x, size = 14.sp) } }
                w.plainNotes.forEach { val (x, i) = zeZnakami(it, m, listOf(r.n)); T(x, size = 14.sp, inline = i, lh = 1.5f) } }
    } }
    val trasa = @Composable { Column {
            if (w.fan != null && w.fan!!.size > 1) { T("Trasa od", Modifier.padding(top = 18.dp, bottom = 6.dp), 14.sp, color = k.muted); Lista(w.fan!!.map { it.name }, w.fanSel?.name ?: "") { fan = it } }
            Podtytul("Trasa", Modifier.padding(top = 22.dp, bottom = 8.dp))
            w.route.forEachIndexed { i, x -> WierszTrasy(x.name, x.pole, x.rail, lc, i == 0, i == w.route.size - 1, x.end, x.variant, x.onRequest, i % 2 == 0, x.mins, x.current, x.enabled && !x.current) { s.nav.zamien(Ekran.Rozklad(e.id, w.di, x.si)) } }
    } }
    val odstep = Modifier.padding(horizontal = 16.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // tablet: trasa ma własną kolumnę z lewej i przewija się osobno
        val szer = maxWidth; if (szer >= SZEROKO) { Column(odstep) { NaglowekLinii(m, r, w.stop.name, w.head); PasekUtrudnien(s, m, Alerts.forLine(r, s.alerty), true, Modifier.pelnaSzerokosc())
            Row(Modifier.weight(1f).padding(top = 8.dp), Arrangement.spacedBy(20.dp)) { Column(Modifier.width(minOf(szer * .34f, 360.dp)).fillMaxHeight().verticalScroll(rememberScrollState())) { trasa(); Spacer(Modifier.height(20.dp)) }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { przyciski(); godziny(w.columns.size > 1 && szer * .66f / w.columns.size > 150.dp); Zrodlo(listOf(w.line.op)); Spacer(Modifier.height(20.dp)) } } } }
        else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).then(odstep)) { NaglowekLinii(m, r, w.stop.name, w.head); PasekUtrudnien(s, m, Alerts.forLine(r, s.alerty), true, Modifier.pelnaSzerokosc()); przyciski(); godziny(szer >= 620.dp && w.columns.size > 1); trasa(); Zrodlo(listOf(w.line.op)); Spacer(Modifier.height(28.dp)) } }
}

/** ten sam przystanek w przeciwnym kierunku: numer kierunku i wiersza */
fun Miasto.wPrzeciwna(l: Line, di: Int, si: Int): Pair<Int, Int>? { if (l.dirs.size < 2) return null; val n = tt.name(l.dirs[di], si); val d2 = (di + 1) % l.dirs.size; val d = l.dirs[d2]; val i = d.pats[0].firstOrNull { tt.name(d, it) == n && it != d.pats[0].last() } ?: d.stops.indices.firstOrNull { tt.name(d, it) == n } ?: return d2 to d.pats[0][0]; return d2 to i }

@Composable
fun Godziny(c: DayColumn) { val k = Zi.k
    c.col.note?.let { T(it, Modifier.fillMaxWidth().padding(top = 8.dp).ramka(k.line).padding(10.dp, 8.dp), 13.5.sp) }; c.xnote?.let { T(it, Modifier.fillMaxWidth().padding(top = 8.dp), 13.5.sp) }
    if (c.empty != null) { T(c.empty!!, Modifier.padding(vertical = 18.dp), color = k.muted); return }
    val rows = c.rows.filter { it.cells.isNotEmpty() || it.gap || it.about != null }
    rows.forEachIndexed { i, h -> Row(Modifier.fillMaxWidth().background(if (i % 2 == 1) k.stripe else k.bg).padding(start = 6.dp, end = 4.dp, top = 5.dp, bottom = 5.dp)) {
        T((h.h % 24).toString(), Modifier.width(32.dp), 15.5.sp, FontWeight.Bold, align = TextAlign.Center); Spacer(Modifier.width(8.dp))
        if (h.about != null) T(h.about!!, size = 15.sp) else FlowRow(Modifier.weight(1f)) { h.cells.forEach { x -> val mm = "%02d".format(x.min); Box(Modifier.widthIn(min = 27.dp).background(if (x.next) k.now else if (x.tw == 1) k.tw1 else if (x.tw == 2) k.tw2 else Color.Transparent).padding(start = 3.dp, end = 3.dp).semantics { contentDescription = "${h.h % 24}:$mm${if (x.letter.isNotEmpty()) " " + x.letter else ""}" }) {
            T(buildAnnotatedString { append(mm); if (x.letter.isNotEmpty()) withStyle(SpanStyle(k.alert, .72.em, FontWeight.Medium, baselineShift = BaselineShift(.1f))) { append(x.letter) } }, size = 15.5.sp, w = if (x.next) FontWeight.Medium else FontWeight.Normal, max = 1) } } } } }
}

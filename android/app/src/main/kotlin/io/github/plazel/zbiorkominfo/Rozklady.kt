package io.github.plazel.zbiorkominfo

import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import kotlinx.coroutines.launch
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateContentSize
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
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
fun szer(r: Route) = if (okragly(r) || r.n.length <= 3 && r.t != "rail" || r.t == "rail" && r.n.length <= 2) 42f else maxOf(42f, 14f + r.n.length * 8.6f)
fun wiersze(l: List<Route>, w: Float, gap: Float = 9f): List<List<Route>> { val out = ArrayList<List<Route>>(); var c = ArrayList<Route>(); var x = 0f; l.forEach { val s = szer(it); if (c.isNotEmpty() && x + s > w + .5f) { out.add(c); c = ArrayList(); x = 0f }; c.add(it); x += s + gap }; if (c.isNotEmpty()) out.add(c); return out }

@Composable
fun ListaLinii(s: Stan, m: Miasto) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val w = maxWidth.value - 32; val rows = remember(m, w) { m.sekcje.map { it to wiersze(it.lines, w) } }; val otworz = { r: Route -> s.nav.idz(Ekran.Linia(r.id)) }; val grupy = laczeniaMiasta(s, m); val lacz = remember(grupy, w) { wierszeLaczen(grupy.orEmpty(), w) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)) {
        item("al") { PasekUtrudnien(s, m, Alerts.traffic(s.alerty), modifier = Modifier.pelnaSzerokosc()) }
        rows.forEachIndexed { i, (sec, rs) -> item("n$i") { Column(Modifier.padding(top = 16.dp)) { Naglowek(sec.icon, sec.name) } }; itemsIndexed(rs, key = { j, _ -> "$i-$j" }) { _, r -> Wiersz(r, m, otworz) }; if (i < rows.size - 1) item("k$i") { Kreska(Modifier.padding(top = 5.dp)) } }
        if (lacz.isNotEmpty()) { item("kl") { Kreska(Modifier.padding(top = 5.dp)) }; item("nl") { NaglowekLaczen(s, m) }; itemsIndexed(lacz, key = { i, _ -> "l$i" }) { _, w -> WierszLaczen(w, m) { g -> s.nav.idz(Ekran.Lacznie(g.map { it.id })) } } }
    }
}
@Composable fun Naglowek(ik: String, t: String, modifier: Modifier = Modifier) = Row(modifier.padding(bottom = 12.dp).semantics(true) { heading() }, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ikona(ik, 32.dp); T(t, size = 16.sp, w = FontWeight.Medium) }
@Composable fun Wiersz(l: List<Route>, m: Miasto, f: (Route) -> Unit) = Row(Modifier.padding(bottom = 9.dp), Arrangement.spacedBy(9.dp)) { l.forEach { r -> Znak(r, m.pal) { f(r) } } }

/** Nagłówek linii: symbol pojazdu, znak linii, skąd i dokąd. */
@Composable
fun NaglowekLinii(m: Miasto, r: Route, od: String, dokad: String) = Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { val k = Zi.k
    Ikona(Sections.icon(r, m.kod), 40.dp); Znak(r, m.pal, 52.dp)
    SkadDokad(od, dokad, Modifier.weight(1f)) }

/** Skąd i dokąd: dwa kółka połączone kropkami, każde na wysokości środka swojej nazwy – także zapisanej w kilku wierszach. */
@Composable
fun SkadDokad(od: String, dokad: String, modifier: Modifier = Modifier) { val k = Zi.k; var h1 by remember { mutableIntStateOf(0) }; var h2 by remember { mutableIntStateOf(0) }
    Column(modifier.drawBehind { val x = 6.dp.toPx(); val a = if (h1 > 0) h1 / 2f else 10.5f.dp.toPx(); val b = size.height - (if (h2 > 0) h2 / 2f else 12.5f.dp.toPx()); drawCircle(k.muted, 4.2.dp.toPx(), Offset(x, a), style = Stroke(1.8.dp.toPx())); drawCircle(k.fg, 5.8.dp.toPx(), Offset(x, b))
        // łącznik: kropki w równych odstępach między krawędziami obu kółek
        val y0 = a + 5.1f.dp.toPx(); val y1 = b - 5.8f.dp.toPx(); val n = maxOf(2, Math.round((y1 - y0) / 4.4f.dp.toPx())); for (i in 0 until n) drawCircle(k.muted, 1.dp.toPx(), Offset(x, y0 + (y1 - y0) * (i + .5f) / n)) }.padding(start = 22.dp), Arrangement.spacedBy(7.dp)) {
        T(od, Modifier.onSizeChanged { h1 = it.height }, 15.5.sp, color = k.muted, max = 2); T(dokad, Modifier.onSizeChanged { h2 = it.height }.semantics { heading() }, 18.sp, FontWeight.Medium, max = 3) } }

/** bok przycisków nad rozkładem przystanku: na wąskim telefonie mniejszy, żeby cały rząd się zmieścił */
@Composable
fun bokNarzedzi() = LocalConfiguration.current.screenWidthDp.let { if (it < 345) 34.dp else if (it < 376) 37.dp else 42.dp }

@Composable
fun Tygodnie(span: Span?, bok: Dp = 38.dp, ustaw: (Int) -> Unit) { if (span == null) return
    Row(verticalAlignment = Alignment.CenterVertically) { Przycisk("lewo", "Poprzedni tydzień", enabled = span.i > 0, size = bok, ic = 18.dp) { ustaw(span.i - 1) }; T("${maxOf(span.monday, span.a).dm} – ${(span.monday + 6).dm}", size = 14.5.sp, max = 1); Przycisk("prawo", "Następny tydzień", enabled = span.i < span.mondays.size - 1, size = bok, ic = 18.dp) { ustaw(span.i + 1) } } }

/** Zakładki na ciemnym pasku (dni, kierunki). */
@Composable
fun Zakladki(t: List<Triple<String, String?, Boolean>>, on: Int, wybierz: (Int) -> Unit) = Row(Modifier.fillMaxWidth().rog().background(Zi.k.head).then(if (t.size > 3) Modifier.horizontalScroll(rememberScrollState()) else Modifier).height(IntrinsicSize.Min)) { val k = Zi.k
    t.forEachIndexed { i, (a, b, szczeg) -> val z = i == on
        Column((if (t.size > 3) Modifier.widthIn(min = 104.dp) else Modifier.weight(1f)).fillMaxHeight().drawBehind { if (z && t.size > 1) drawRect(if (szczeg) k.mark else k.headFg, Offset(0f, size.height - 3.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx())) }.dotyk(enabled = t.size > 1, tlo = Color.White.copy(alpha = .12f)) { wybierz(i) }.padding(8.dp, 11.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            T(a, size = 14.sp, w = FontWeight.Medium, color = if (szczeg) Color(0xFFFFE27A) else if (z) k.headFg else k.headFg.copy(alpha = .68f), align = TextAlign.Center); if (!b.isNullOrEmpty()) T(b, size = 12.sp, color = k.headFg.copy(alpha = .75f), align = TextAlign.Center) } } }

@Composable
fun StronaLinii(s: Stan, m: Miasto, e: Ekran.Linia) {
    val r = m.ix.byId[e.id] ?: run { Pusto("Nie znaleziono linii"); return }; var wk by rememberSaveable(e.id) { mutableIntStateOf(0) }; var kier by rememberSaveable(e.id) { mutableIntStateOf(0) }; var pon by remember { mutableIntStateOf(0) }
    val v by liczone(m, e.id, wk, s.bezWariantow, s.bezZajezdni, pon) { m.views.line(m.z.line(r), wk, s.bezWariantow, s.bezZajezdni) }
    val w = v?.getOrNull(); if (v != null && w == null) { BrakPolaczenia { pon++ }; return }
    if (w == null) { Column(Modifier.padding(horizontal = 16.dp)) { NaglowekLinii(m, r, r.ends.firstOrNull() ?: "", r.ends.lastOrNull() ?: ""); Wczytywanie() }; return }
    val k = Zi.k; val lc = kolorLinii(r, m.pal, k).let { if (r.t == "night" && k.dark) k.grey else it }; val dir = w.dirs.getOrNull(kier) ?: w.dirs.firstOrNull(); var fan by rememberSaveable(e.id) { mutableStateOf<String?>(null) }; val obj = objazdyLinii(s, m, r.takeIf { wk == 0 })
    @Composable fun wiersz(d: LineDir, i: Int, x: LineRow) = Column { val o = obj?.get(d.di); WierszTrasy(x.name, x.pole, x.rail, lc, i == 0, i == d.rows.size - 1, x.end, x.variant, x.onRequest, i % 2 == 0, on = x.enabled, pom = o != null && x.si in o.pominiete) { s.nav.idz(Ekran.Rozklad(r.id, d.di, x.si)) }; if (o != null && o.kotwica(d.rows.map { it.si }) == x.si) PrzystankiObjazdu(m, o, lc); x.breakAfter?.let { T(it, Modifier.padding(40.dp, 8.dp), 13.5.sp, color = k.muted) } }
    BoxWithConstraints { val obok = maxWidth >= SZEROKO && w.dirs.size > 1 && w.fan == null
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 28.dp)) {
        item { NaglowekLinii(m, r, if (kier == 1 && w.dirs.size > 1) w.to else w.from, if (kier == 1 && w.dirs.size > 1) w.dirs[1].head else w.to); PasekUtrudnien(s, m, Alerts.forLine(r, s.alerty), true, Modifier.pelnaSzerokosc())
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) { if (PlanBrygad.ZRODLA[r.op] != null) Przycisk("brygady", "Rozkład brygad") { s.nav.idz(Ekran.Brygady(r.id)) }; Tygodnie(w.span) { wk = it }; Przycisk("nav_map", "Pokaż linię na mapie") { s.mapaLinii(listOf(r.id)) } } }
        val f = w.fan
        if (f != null) { item { Zakladki(listOf(Triple(w.to, null, false)), 0) {} }; f.forEachIndexed { gi, g -> item("f$gi") { Column { Row(Modifier.fillMaxWidth().background(if (gi % 2 == 0) k.stripe else k.bg).dotyk { fan = if (fan == g.name) null else g.name }.padding(12.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { T(g.name, Modifier.weight(1f), w = FontWeight.Medium); Ikona(if (fan == g.name) "gora" else "dol", 16.dp, k.muted) }
                if (fan == g.name) { val d = w.line.dirs[0]; val p = d.pats[g.pats[0]]; p.forEachIndexed { j, si -> val st = m.tt.stop(d, si); WierszTrasy(st.name, st.pole, st.rail, lc, j == 0, j == p.size - 1, j == 0 || j == p.size - 1, false, d.stops[si].onRequest, j % 2 == 0, on = j < p.size - 1) { s.nav.idz(Ekran.Rozklad(r.id, 0, si)) } } } } } } }
        else if (obok) item { Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { w.dirs.forEach { d -> Column(Modifier.weight(1f)) { Zakladki(listOf(Triple(d.head, null, false)), 0) {}; if (obj?.get(d.di) != null) ZnakObjazdu(Modifier.padding(vertical = 8.dp)); d.rows.forEachIndexed { i, x -> wiersz(d, i, x) } } } } }
        else if (dir != null) { item { if (w.dirs.size > 1) Zakladki(w.dirs.map { Triple(it.head, null, false) }, w.dirs.indexOf(dir)) { kier = it }; if (obj?.get(dir.di) != null) ZnakObjazdu(Modifier.padding(vertical = 8.dp)) }
            itemsIndexed(dir.rows, key = { _, x -> "${dir.di}-${x.si}" }) { i, x -> wiersz(dir, i, x) } }
        item { Zrodlo(listOf(w.line.op)) }
    } }
}

@Composable
fun Zrodlo(ops: List<String>) { val l = ops.mapNotNull { Sources.of(it) }.distinct(); if (l.isNotEmpty()) { val uri = androidx.compose.ui.platform.LocalUriHandler.current; Row(Modifier.padding(top = 14.dp).dotyk { runCatching { l[0].second.takeIf { it.isNotEmpty() }?.let(uri::openUri) } }.padding(vertical = 6.dp)) { T("Źródło: " + l.joinToString(", ") { it.first }, size = 12.5.sp, color = Zi.k.muted) } } }

/** o ile w bok od trasy stoi przystanek wariantu */ private val ODNOGA = 24.dp

/** Wiersz przystanku z kolorową linią trasy; [min] – minuty przejazdu albo godzina wybranego kursu. */
@Composable
fun WierszTrasy(n: String, pole: String, rail: Boolean, lc: Color, first: Boolean, last: Boolean, end: Boolean, variant: Boolean, req: Boolean, pas: Boolean, min: String? = null, teraz: Boolean = false, on: Boolean = true, /** pominięty z powodu objazdu */ pom: Boolean = false, onClick: () -> Unit) { val k = Zi.k; val bg = if (pas) k.stripe else k.bg; val lc = if (pom) k.alert else lc
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).background(bg).drawBehind { val x = 20.dp.toPx(); val y = size.height / 2; val z = 2.dp.toPx(); drawLine(lc, Offset(x, if (first) y - (if (variant) z / 2 else 0f) else -0.5f), Offset(x, if (last) y + (if (variant) z / 2 else 0f) else size.height + .5f), z)
        // przystanek wariantu na odnodze w bok od trasy – jak na stronie
        val c = Offset(if (variant) x + ODNOGA.toPx() else x, y); if (variant) drawLine(lc, Offset(x, y), Offset(c.x - 5.dp.toPx(), y), z); if (end || teraz) drawCircle(lc, 6.5.dp.toPx(), c) else { drawCircle(k.bg, 5.dp.toPx(), c); drawCircle(lc, 5.dp.toPx(), c, style = Stroke(z)) } }.semantics { if (pom) stateDescription = "nieobsługiwany w związku z objazdem" }.dotyk(enabled = on, onClick = onClick).padding(start = if (variant) 40.dp + ODNOGA else 40.dp, end = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (min != null) { val godz = ':' in min; T(min, Modifier.width(if (godz) 42.dp else 34.dp), 14.sp, if (godz) FontWeight.Medium else FontWeight.Normal, if (godz) k.fg else k.muted, align = TextAlign.End, max = 1); Spacer(Modifier.width(12.dp)) }
        Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { T(n, Modifier.weight(1f, false), 15.5.sp, if (end || teraz) FontWeight.Bold else FontWeight.Normal, if (variant || pom) k.muted else k.fg, skresl = pom); if (req) Ikona("zadanie", 15.dp, k.muted, opis = "na żądanie") }
        Spacer(Modifier.width(8.dp)); Slupek(pole, rail) } }

@Composable
fun RozkladPrzystanku(s: Stan, m: Miasto, e: Ekran.Rozklad) {
    val r = m.ix.byId[e.id] ?: run { Pusto("Nie znaleziono linii"); return }; var wk by rememberSaveable(e.id) { mutableIntStateOf(0) }; var fan by rememberSaveable(e.id, e.si) { mutableStateOf<String?>(null) }; var pon by remember { mutableIntStateOf(0) }
    val minuta by produceState(0) { while (true) { kotlinx.coroutines.delay(30000); value = value + 1 } }
    val v by liczone(m, e, wk, s.bezWariantow, s.bezZajezdni, fan, pon, minuta) { m.views.stop(m.z.line(r), e.di, e.si, wk, r, s.bezWariantow, s.bezZajezdni, fan) }
    var ost by remember { mutableStateOf<StopTimetable?>(null) }; v?.getOrNull()?.let { ost = it }; val w = ost; val k = Zi.k
    if (v?.isFailure == true) { BrakPolaczenia { pon++ }; return }; if (w == null) { Column(Modifier.padding(horizontal = 16.dp)) { NaglowekLinii(m, r, "", ""); Wczytywanie() }; return }
    val lc = kolorLinii(r, m.pal, k).let { if (r.t == "night" && k.dark) k.grey else it }; val dzis = w.columns.indexOfFirst { it.today }; val dni = key(e.id, e.di, wk, w.columns.size) { rememberPagerState(maxOf(0, dzis)) { w.columns.size } }; val t = dni.currentPage.coerceIn(0, maxOf(0, w.columns.size - 1)); val zak = rememberCoroutineScope()
    // dotknięty kurs: trasa pokazuje jego przystanki i godziny; ponowne dotknięcie – z powrotem minuty przejazdu
    var kurs by remember(e.id, e.di, e.si, wk, fan) { mutableStateOf<TripMark?>(null) }; val przew = rememberScrollState(); val skad = remember { intArrayOf(0) }; val tuJest = remember { BringIntoViewRequester() }; val gest = LocalDensity.current; val wybor = { c: Cell -> val x = TripMark(c.dep.pi, c.dep.t0); kurs = if (kurs?.pi == x.pi && kurs?.t0 == x.t0) null else x }
    BackHandler(kurs != null) { kurs = null }
    // tabela bywa dłuższa od ekranu: po wybraniu kursu widać go na trasie – od tego przystanku dalej
    var bylKurs by remember { mutableStateOf(false) }; LaunchedEffect(kurs) { val x = bylKurs; bylKurs = kurs != null; if (kurs != null) { if (!x) skad[0] = przew.value; withFrameNanos { }; with(gest) { tuJest.bringIntoView(Rect(0f, -48.dp.toPx(), 1f, 260.dp.toPx())) } } else if (x) przew.animateScrollTo(skad[0]) }
    val obj = objazdyLinii(s, m, r.takeIf { wk == 0 })?.get(w.di); val odw = odwolaneKursy(s, m, if (wk == 0) listOf(r) else emptyList())?.get(r.id)?.get(w.di).orEmpty()
    val przyciski = @Composable { val bok = bokNarzedzi()
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
                val odwr = remember(w) { m.wPrzeciwna(w.line, w.di, w.si) }; if (odwr != null) Przycisk("kierunek", "Przeciwny kierunek", size = bok) { s.nav.zamien(Ekran.Rozklad(e.id, odwr.first, odwr.second)) }
                Przycisk("slupek", "Wszystkie odjazdy z przystanku", size = bok) { s.nav.idz(Ekran.Przystanek(StopSel(w.stop.name, m.kod, if (w.stop.pole.isNotEmpty() && !w.stop.rail) listOf(w.stop.pole) else emptyList(), if (m.kod == "all" && w.stop.area in StopSel.TRI3) w.stop.area else null))) }
                Tygodnie(w.span, minOf(38.dp, bok - 3.dp)) { wk = it }; Przycisk("nav_map", "Pokaż linię na mapie", size = bok) { s.mapaLinii(listOf(r.id), w.stop.id) }; Gwiazda(s.lubi(Ulubiony(e.id, w.di, w.si)), bok) { s.przelacz(Ulubiony(e.id, w.di, w.si, w.stop.name)) } }
    }
    val godziny = @Composable { obok: Boolean -> Column {
            w.noRun?.let { BrakKursu(it, w.span) { n -> wk = n } }
            if (obj != null && w.si in obj.pominiete) NieobslugiwanyObjazd() else if (w.columns.isNotEmpty()) { val nag = w.columns.map { Triple(it.title, it.dates, it.col.special) }
                if (obok) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { w.columns.forEachIndexed { i, c -> Column(Modifier.weight(1f)) { Zakladki(listOf(nag[i]), 0) {}; Godziny(c, kurs, odw = odw, wybierz = wybor) } } }
                else { Zakladki(nag, t) { zak.launch { dni.animateScrollToPage(it) } }; HorizontalPager(dni, Modifier.fillMaxWidth().animateContentSize(tween(160)), verticalAlignment = Alignment.Top) { i -> Column(Modifier.fillMaxWidth()) { w.columns.getOrNull(i)?.let { Godziny(it, kurs, odw = odw, wybierz = wybor) } } } } }
            val pokaz = if (obj != null && w.si in obj.pominiete) emptyList() else if (obok) w.columns else listOfNotNull(w.columns.getOrNull(t)); val lit = pokaz.flatMap { c -> c.rows.flatMap { h -> h.cells.map { it.letter } } }.toHashSet(); val tla = pokaz.flatMap { c -> c.rows.flatMap { h -> h.cells.map { it.tw } } }.toHashSet()
            Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(5.dp)) {
                w.notes.filter { it.key in lit }.forEach { n -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(n.key, Modifier.width(16.dp), 14.sp, FontWeight.Medium, k.alert); T(n.text, size = 14.sp) } }
                w.twNotes.filter { it.first in tla }.forEach { (i, x) -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.size(16.dp).rog(Rog.maly).background(if (i == 1) k.tw1 else k.tw2)); T(x, size = 14.sp) } }
                w.plainNotes.forEach { val (x, i) = zeZnakami(it, m, listOf(r.n)); T(x, size = 14.sp, inline = i, lh = 1.5f) } }
    } }
    val trasa = @Composable { Column {
            if (w.fan != null && w.fan!!.size > 1) { T("Trasa od", Modifier.padding(top = 18.dp, bottom = 6.dp), 14.sp, color = k.muted); Lista(w.fan!!.map { it.name }, w.fanSel?.name ?: "") { fan = it } }
            val x = kurs?.let { q -> w.line.dirs.getOrNull(w.di)?.takeIf { q.pi in it.prof.indices } }; Row(Modifier.padding(top = 14.dp, bottom = 2.dp).heightIn(min = 42.dp), verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Podtytul(if (x == null) "Trasa" else "Trasa kursu"); if (obj != null) ZnakObjazdu() }; if (x != null) Przycisk("zamknij", "Pokaż czas przejazdu", size = 42.dp, ic = 16.dp) { kurs = null } }
            if (x != null) { val q = kurs!!; val p = x.pats[x.prof[q.pi].pat]; val o = x.prof[q.pi].off; p.forEachIndexed { j, si -> val st = m.ix.stops[m.tt.stopOf(x, q.pi, j)] ?: m.tt.stop(x, si); Box(if (si == w.si) Modifier.bringIntoViewRequester(tuJest) else Modifier) { WierszTrasy(st.name, st.pole, st.rail, lc, j == 0, j == p.size - 1, j == 0 || j == p.size - 1, false, x.stops[si].onRequest, j % 2 == 0, BoardTime.clock((q.t0 + o[j]).toDouble()), si == w.si, j < p.size - 1 && si != w.si, obj != null && si in obj.pominiete) { s.nav.zamien(Ekran.Rozklad(e.id, w.di, si)) } }; if (obj != null && obj.kotwica(p.toList()) == si) PrzystankiObjazdu(m, obj, lc, tekst = 94) } }
            else { val kot = obj?.kotwica(w.route.map { it.si }); w.route.forEachIndexed { i, x -> WierszTrasy(x.name, x.pole, x.rail, lc, i == 0, i == w.route.size - 1, x.end, x.variant, x.onRequest, i % 2 == 0, x.mins, x.current, x.enabled && !x.current, obj != null && x.si in obj.pominiete) { s.nav.zamien(Ekran.Rozklad(e.id, w.di, x.si)) }; if (obj != null && x.si == kot) PrzystankiObjazdu(m, obj, lc, tekst = 86) } }
    } }
    val odstep = Modifier.padding(horizontal = 16.dp)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // tablet: trasa ma własną kolumnę z lewej i przewija się osobno
        val szer = maxWidth; if (szer >= SZEROKO) { Column(odstep) { NaglowekLinii(m, r, w.stop.name, w.head); PasekUtrudnien(s, m, Alerts.forLine(r, s.alerty), true, Modifier.pelnaSzerokosc())
            Row(Modifier.weight(1f).padding(top = 8.dp), Arrangement.spacedBy(20.dp)) { Column(Modifier.width(minOf(szer * .34f, 360.dp)).fillMaxHeight().verticalScroll(rememberScrollState())) { trasa(); Spacer(Modifier.height(20.dp)) }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { przyciski(); godziny(w.columns.size > 1 && szer * .66f / w.columns.size > 150.dp); Zrodlo(listOf(w.line.op)); Spacer(Modifier.height(20.dp)) } } } }
        else Column(Modifier.fillMaxSize().verticalScroll(przew).then(odstep)) { NaglowekLinii(m, r, w.stop.name, w.head); PasekUtrudnien(s, m, Alerts.forLine(r, s.alerty), true, Modifier.pelnaSzerokosc()); przyciski(); godziny(szer >= 620.dp && w.columns.size > 1); trasa(); Zrodlo(listOf(w.line.op)); Spacer(Modifier.height(28.dp)) } }
}

/** „Linia nie kursuje…” z najbliższym kursem: dotknięcie otwiera tydzień tego kursu. */
@Composable
fun BrakKursu(q: NoRun, span: Span?, tydzien: (Int) -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 12.dp).rog().background(Zi.k.panel).dotyk(enabled = q.next != null) { q.next?.let { n -> span?.let { sp -> tydzien(sp.mondays.indexOfFirst { it == n.monday }.coerceAtLeast(0)) } } }.padding(14.dp), Arrangement.spacedBy(3.dp)) { T(q.text, w = FontWeight.Medium); q.next?.let { T("Najbliższy kurs w dniu ${it.dmy}", color = Zi.k.muted) } }

/** ten sam przystanek w przeciwnym kierunku: numer kierunku i wiersza */
fun Miasto.wPrzeciwna(l: Line, di: Int, si: Int): Pair<Int, Int>? { if (l.dirs.size < 2) return null; val n = tt.name(l.dirs[di], si); val d2 = (di + 1) % l.dirs.size; val d = l.dirs[d2]; val i = d.pats[0].firstOrNull { tt.name(d, it) == n && it != d.pats[0].last() } ?: d.stops.indices.firstOrNull { tt.name(d, it) == n } ?: return d2 to d.pats[0][0]; return d2 to i }

@Composable
fun Godziny(c: DayColumn, kurs: TripMark? = null, /** łączenie: linia, której kursy są wyróżnione */ li: Int? = null, linie: List<Route> = emptyList(), /** kursy odwołane dzisiaj */ odw: Set<Pair<Int, Int>> = emptySet(), wybierz: ((Cell) -> Unit)? = null) { val k = Zi.k; fun cx(x: Cell) = c.today && (x.dep.pi to x.dep.t0) in odw
    // najbliższy kurs odwołany: wyróżniony jest następny
    val nast = if (odw.isEmpty() || !c.today) null else { val l = c.rows.flatMap { it.cells }; val i = l.indexOfFirst { it.next }; if (i < 0) null else l.drop(i).firstOrNull { !cx(it) } }
    c.col.note?.let { T(it, Modifier.fillMaxWidth().padding(top = 8.dp).rog().ramka(k.line).padding(10.dp, 8.dp), 13.5.sp) }; c.xnote?.let { T(it, Modifier.fillMaxWidth().padding(top = 8.dp), 13.5.sp) }
    if (c.empty != null) { T(c.empty!!, Modifier.padding(vertical = 18.dp), color = k.muted); return }
    val rows = c.rows.filter { it.cells.isNotEmpty() || it.gap || it.about != null }
    rows.forEachIndexed { i, h -> Row(Modifier.fillMaxWidth().background(if (i % 2 == 1) k.stripe else k.bg).padding(start = 6.dp, end = 4.dp, top = 3.dp, bottom = 3.dp)) {
        T((h.h % 24).toString(), Modifier.width(32.dp).padding(vertical = 2.dp), 15.5.sp, FontWeight.Bold, align = TextAlign.Center); Spacer(Modifier.width(8.dp))
        if (h.about != null) T(h.about!!, size = 15.sp) else FlowRow(Modifier.weight(1f)) { h.cells.forEach { x -> val mm = "%02d".format(x.min); val od = cx(x); val nx = if (nast != null) x === nast else x.next && !od; val on = kurs != null && kurs.pi == x.dep.pi && kurs.t0 == x.dep.t0 && kurs.li == x.dep.li; val blady = li != null && x.dep.li != li && !on; Box(Modifier.widthIn(min = 28.dp).rog(Rog.maly).background(if (on) k.fg else if (nx) k.now else if (x.tw == 1) k.tw1 else if (x.tw == 2) k.tw2 else Color.Transparent).then(if (wybierz != null) Modifier.dotyk { wybierz(x) } else Modifier).padding(3.dp, 2.dp).alpha(if (blady) .28f else 1f).semantics { selected = on; contentDescription = "${h.h % 24}:$mm${linie.getOrNull(x.dep.li)?.let { ", linia " + it.n } ?: ""}${if (x.letter.isNotEmpty()) " " + x.letter else ""}${if (od) ", kurs odwołany" else ""}" }) {
            T(buildAnnotatedString { append(mm); if (x.letter.isNotEmpty()) withStyle(SpanStyle(if (on) k.bg else k.alert, .72.em, FontWeight.Medium, baselineShift = BaselineShift(.1f))) { append(x.letter) } }, size = 15.5.sp, w = if (nx || on || li != null && !blady) FontWeight.Medium else FontWeight.Normal, color = if (on) k.bg else if (od) k.alert else k.fg, max = 1, skresl = od) } } } } }
}

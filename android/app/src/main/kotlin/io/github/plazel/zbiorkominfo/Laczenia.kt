package io.github.plazel.zbiorkominfo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// Łączenie linii: kilka linii na wspólnym odcinku – jedna lista przystanków i jeden rozkład, jak na stronie.

private val MIEDZY = 6.dp; private const val GRUPY = 20f
/** łączenia miasta – gotowe i własne; gotowe bez wspólnego kierunku wszystkich linii są pomijane (sprawdzane raz na wydanie rozkładów) */
@Composable
fun laczeniaMiasta(s: Stan, m: Miasto): List<List<Route>>? { val moje = s.laczenia
    val l by produceState<List<List<Route>>?>(null, m, moje) { withContext(Dispatchers.Default) { val la = m.laczenia; val klucz = "laczenia_${m.kod}"; val zap = s.prefs.getString(klucz, null)?.split(';').orEmpty().takeIf { it.firstOrNull() == m.ix.generated }; val zle = zap?.drop(1)?.toMutableSet() ?: HashSet(); val wl = la.moje(moje).map { it.l.sortedWith(Natural) }.toSet(); val lista = la.lista(moje)
        fun daj() { value = lista.filter { it in wl || it.joinToString("+") !in zle }.map { g -> g.map { la.linia(it)!! } } }
        daj(); if (zap != null) return@withContext; var pewne = true; lista.forEach { g -> kotlinx.coroutines.yield(); if (g !in wl) runCatching { m.laczenie.polacz(g.map { la.linia(it)!! }) }.onSuccess { if (!la.dobre(it, g.size)) zle.add(g.joinToString("+")) }.onFailure { pewne = false } }
        daj(); if (pewne) s.prefs.edit().putString(klucz, (listOf(m.ix.generated) + zle).joinToString(";")).apply() } }
    return l }
/** łączenia ułożone w wiersze o szerokości [w] */
fun wierszeLaczen(l: List<List<Route>>, w: Float): List<List<List<Route>>> { val out = ArrayList<List<List<Route>>>(); var c = ArrayList<List<Route>>(); var x = 0f; l.forEach { g -> val s = g.sumOf { szer(it).toDouble() }.toFloat() + (g.size - 1) * MIEDZY.value + 12f; if (c.isNotEmpty() && x + s > w + .5f) { out.add(c); c = ArrayList(); x = 0f }; c.add(g); x += s + GRUPY - 12f }; if (c.isNotEmpty()) out.add(c); return out }

@Composable
fun NaglowekLaczen(s: Stan, m: Miasto) = Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) { val tram = remember(m) { m.ix.routes.any { inCity(it, m.kod) && (it.t == "tram" || it.nt) } }
    Naglowek(if (tram) "combo" else "combo2", "Łączenia linii", Modifier.weight(1f)); PrzyciskT("Opcje łączeń", Modifier.padding(bottom = 12.dp), false) { s.nav.idz(Ekran.OpcjeLaczen) } }
@Composable
fun WierszLaczen(w: List<List<Route>>, m: Miasto, f: (List<Route>) -> Unit) = Row(Modifier.offset(x = (-6).dp).padding(bottom = 4.dp), Arrangement.spacedBy((GRUPY - 12f).dp)) { w.forEach { g -> Box(Modifier.rog().dotyk("Łączenie linii " + g.joinToString(" + ") { it.n }) { f(g) }.padding(6.dp)) { ZnakiLaczenia(g, m) } } }
@Composable
fun ZnakiLaczenia(g: List<Route>, m: Miasto, size: Dp = 42.dp) = FlowRow(horizontalArrangement = Arrangement.spacedBy(MIEDZY), verticalArrangement = Arrangement.spacedBy(MIEDZY)) { g.forEach { Znak(it, m.pal, size) } }

/** wspólny kolor trasy, gdy wszystkie linie mają ten sam; inaczej szary */
@Composable
private fun kolorTrasy(rs: List<Route>, m: Miasto): Color { val k = Zi.k; val c = rs.map { kolorLinii(it, m.pal, k).let { x -> if (it.t == "night" && k.dark) k.grey else x } }.distinct(); return c.singleOrNull() ?: k.grey }
/** miejsce, w którym trasy się rozjeżdżają i łączą ponownie: linia przerywana */
@Composable
private fun Przerwa(lc: Color) = Spacer(Modifier.fillMaxWidth().height(26.dp).drawBehind { val x = 20.dp.toPx(); drawLine(lc, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))) })

@Composable
private fun NaglowekL(rs: List<Route>, m: Miasto, od: String?, dokad: String?) = Column(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(12.dp)) { ZnakiLaczenia(rs, m, if (rs.size > 5) 38.dp else 46.dp); if (od != null && dokad != null) SkadDokad(od, dokad) }

@Composable
fun StronaLaczenia(s: Stan, m: Miasto, e: Ekran.Lacznie) { val rs = remember(m, e) { e.ids.mapNotNull { m.ix.byId[it] } }; if (rs.size < 2) { Srodek { Pusto("Nie znaleziono linii") }; return }; var kier by rememberSaveable(e.ids) { mutableIntStateOf(0) }; var pon by remember { mutableIntStateOf(0) }
    val v by liczone(m, e.ids, pon) { m.laczenie.polacz(rs) }; if (v?.isFailure == true) { Srodek { BrakPolaczenia { pon++ } }; return }; val p = v?.getOrNull(); val k = Zi.k; val lc = kolorTrasy(rs, m)
    BoxWithConstraints { val kk = p?.kierunki.orEmpty(); val ki = kier.coerceIn(0, maxOf(0, kk.size - 1)); val obok = maxWidth >= SZEROKO && kk.size == 2
        fun LazyListScopeWiersz(q: Int, i: Int): @Composable () -> Unit = { val d = kk[q]; val o = d.przystanki.size - 1; val n = d.przystanki[i]; Column { if (d.przerwy[i]) Przerwa(lc); WierszTrasy(n, "", false, lc, i == 0, i == o, i == 0 || i == o, false, m.views.naZadanie(p!!, d, n), i % 2 == 0, on = i < o) { s.nav.idz(Ekran.RozkladLacznie(e.ids, q, i)) } } }
        // odcinkiem w tę stronę nie jeżdżą wszystkie linie – znaki tych, które jeżdżą
        val czlonkowie: @Composable (Int) -> Unit = { q -> val d = kk[q]; if (p != null && d.linie.size < p.rs.size) Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T("Na tym odcinku:", color = k.muted); Box(Modifier.weight(1f)) { ZnakiLaczenia(d.linie.map { p.rs[it.li] }, m, 30.dp) } } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 28.dp)) {
            item { NaglowekL(rs, m, null, null); Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center) { Przycisk("nav_map", "Pokaż linie na mapie") { s.mapaLinii(e.ids) } } }
            if (p == null) item { Wczytywanie() }
            else if (kk.isEmpty()) item { Pusto("Podane linie nie posiadają wspólnych odcinków", "Wspólny odcinek to co najmniej dwa kolejne wspólne przystanki.") }
            else if (obok) item { Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { kk.indices.forEach { q -> Column(Modifier.weight(1f)) { Zakladki(listOf(Triple(kk[q].przystanki.last(), null, false)), 0) {}; czlonkowie(q); kk[q].przystanki.indices.forEach { LazyListScopeWiersz(q, it)() } } } } }
            else { item { Zakladki(kk.map { Triple(it.przystanki.last(), null, false) }, ki) { kier = it }; czlonkowie(ki) }; itemsIndexed(kk[ki].przystanki, key = { i, _ -> "$ki-$i" }) { i, _ -> LazyListScopeWiersz(ki, i)() } }
            item { Zrodlo(rs.map { it.op }) } } } }

@Composable
fun RozkladLaczenia(s: Stan, m: Miasto, e: Ekran.RozkladLacznie) { val rs = remember(m, e.ids) { e.ids.mapNotNull { m.ix.byId[it] } }; if (rs.size < 2) { Srodek { Pusto("Nie znaleziono linii") }; return }; var wk by rememberSaveable(e.ids) { mutableIntStateOf(0) }; var pon by remember { mutableIntStateOf(0) }; val k = Zi.k
    val minuta by produceState(0) { while (true) { kotlinx.coroutines.delay(30000); value = value + 1 } }
    val v by liczone(m, e, wk, pon, minuta) { val p = m.laczenie.polacz(rs); p.kierunki.getOrNull(e.ki)?.let { if (e.i in it.przystanki.indices) m.views.wspolny(p, e.ki, e.i, wk) else null } }
    var ost by remember { mutableStateOf<WspolnyRozklad?>(null) }; v?.getOrNull()?.let { ost = it }; val w = ost; if (v?.isFailure == true) { Srodek { BrakPolaczenia { pon++ } }; return }; if (v != null && w == null) { Srodek { Pusto("Nie znaleziono przystanku") }; return }
    if (w == null) { Column(Modifier.padding(horizontal = 16.dp)) { NaglowekL(rs, m, "", ""); Wczytywanie() }; return }
    val lc = kolorTrasy(rs, m); val dni = key(e.ids, e.ki, wk, w.dni.size) { rememberPagerState(maxOf(0, w.dni.indexOfFirst { it.today })) { w.dni.size } }; val t = dni.currentPage.coerceIn(0, maxOf(0, w.dni.size - 1)); val zak = rememberCoroutineScope()
    var li by rememberSaveable(e.ids) { mutableStateOf<Int?>(null) }; var kurs by remember(e.ids, e.ki, e.i, wk) { mutableStateOf<TripMark?>(null) }; val przew = rememberScrollState(); BackHandler(kurs != null) { kurs = null }
    val wybor = { c: Cell -> val x = TripMark(c.dep.pi, c.dep.t0, c.dep.li); kurs = if (kurs?.let { it.pi == x.pi && it.t0 == x.t0 && it.li == x.li } == true) null else x }; val kier = w.p.kierunki[w.ki]
    val przyciski = @Composable { Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
        if (w.p.kierunki.size > 1) Przycisk("kierunek", "Przeciwny kierunek", size = bokNarzedzi()) { val q = (w.ki + 1) % w.p.kierunki.size; s.nav.zamien(Ekran.RozkladLacznie(e.ids, q, w.p.kierunki[q].przystanki.indexOf(w.nazwa).coerceAtLeast(0))) }
        Przycisk("slupek", "Wszystkie odjazdy z przystanku", size = bokNarzedzi()) { s.nav.idz(Ekran.Przystanek(StopSel(w.nazwa, m.kod))) }; Tygodnie(w.span, minOf(38.dp, bokNarzedzi() - 3.dp)) { wk = it }; Przycisk("nav_map", "Pokaż linie na mapie", size = bokNarzedzi()) { s.mapaLinii(e.ids) } } }
    val godziny = @Composable { obok: Boolean -> Column {
        w.brak?.let { BrakKursu(it, w.span) { n -> wk = n } }
        if (w.dni.isNotEmpty()) { val nag = w.dni.map { Triple(it.title, it.dates, it.col.special) }
            if (obok) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) { w.dni.forEachIndexed { i, c -> Column(Modifier.weight(1f)) { Zakladki(listOf(nag[i]), 0) {}; Godziny(c, kurs, li, w.p.rs, wybierz = wybor) } } }
            else { Zakladki(nag, t) { zak.launch { dni.animateScrollToPage(it) } }; HorizontalPager(dni, Modifier.fillMaxWidth().animateContentSize(tween(160)), verticalAlignment = Alignment.Top) { i -> Column(Modifier.fillMaxWidth()) { w.dni.getOrNull(i)?.let { Godziny(it, kurs, li, w.p.rs, wybierz = wybor) } } } } }
        // wyróżnienie kursów jednej linii
        FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(4.dp), Arrangement.spacedBy(4.dp)) { kier.linie.forEach { c -> val on = li == c.li; Box(Modifier.rog().background(if (on) k.fg else Color.Transparent).dotyk("Wyróżnij kursy linii ${w.p.rs[c.li].n}") { li = if (on) null else c.li }.semantics { selected = on }.padding(5.dp)) { Znak(w.p.rs[c.li], m.pal, 34.dp) } } }
        val pokaz = if (obok) w.dni else listOfNotNull(w.dni.getOrNull(t)); val lit = pokaz.flatMap { c -> c.rows.flatMap { h -> h.cells.map { it.letter } } }.toHashSet()
        Column(Modifier.padding(top = 12.dp), Arrangement.spacedBy(5.dp)) { w.uwagi.filter { it.key in lit }.forEach { n -> val (x, i) = zeZnakami("Linia " + n.text, m, w.p.rs.map { it.n }); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { T(n.key, Modifier.width(16.dp).padding(top = 1.dp), 14.sp, FontWeight.Medium, k.alert); T(x, size = 14.sp, inline = i, lh = 1.5f) } }
            if (w.zadanie) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(16.dp), Alignment.Center) { Ikona("zadanie", 15.dp) }; T("Na tym przystanku część linii zatrzymuje się na żądanie", size = 14.sp) } } } }
    val trasa = @Composable { Column { val x = kurs; val d = x?.let { q -> kier.linie.firstOrNull { it.li == q.li }?.let { w.p.ls[it.li].dirs[it.di] } }?.takeIf { x.pi in it.prof.indices }
        Row(Modifier.padding(top = 14.dp, bottom = 2.dp).heightIn(min = 42.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { if (d != null) Znak(w.p.rs[x.li], m.pal, 30.dp); Podtytul(if (d == null) "Wspólne przystanki" else "Trasa kursu", Modifier.weight(1f)); if (d != null) Przycisk("zamknij", "Pokaż wspólne przystanki", size = 42.dp, ic = 16.dp) { kurs = null } }
        if (d != null) { val pr = d.prof[x.pi]; val pp = d.pats[pr.pat]; pp.forEachIndexed { j, si -> val st = m.ix.stops[m.tt.stopOf(d, x.pi, j)] ?: m.tt.stop(d, si); val na = kier.przystanki.indexOf(st.name); WierszTrasy(st.name, st.pole, st.rail, kolorTrasy(listOf(w.p.rs[x.li]), m), j == 0, j == pp.size - 1, j == 0 || j == pp.size - 1, false, d.stops[si].onRequest, j % 2 == 0, BoardTime.clock((x.t0 + pr.off[j]).toDouble()), st.name == w.nazwa, na >= 0 && na != w.i && na < kier.przystanki.size - 1) { s.nav.zamien(Ekran.RozkladLacznie(e.ids, w.ki, na)) } } }
        else { val o = w.trasa.size - 1; w.trasa.forEachIndexed { i, q -> if (q.przerwa) Przerwa(lc); WierszTrasy(q.nazwa, "", false, lc, i == 0, i == o, i == 0 || i == o, false, q.zadanie, i % 2 == 0, q.min, i == w.i, i < o && i != w.i) { s.nav.zamien(Ekran.RozkladLacznie(e.ids, w.ki, i)) } } } } }
    val odstep = Modifier.padding(horizontal = 16.dp); val ops = rs.map { it.op }
    BoxWithConstraints(Modifier.fillMaxSize()) { val szer = maxWidth
        if (szer >= SZEROKO) Column(odstep) { NaglowekL(rs, m, w.nazwa, w.cel); Row(Modifier.weight(1f).padding(top = 8.dp), Arrangement.spacedBy(20.dp)) { Column(Modifier.width(minOf(szer * .34f, 360.dp)).fillMaxHeight().verticalScroll(rememberScrollState())) { trasa(); Spacer(Modifier.height(20.dp)) }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) { przyciski(); godziny(w.dni.size > 1 && szer * .66f / w.dni.size > 150.dp); Zrodlo(ops); Spacer(Modifier.height(20.dp)) } } }
        else Column(Modifier.fillMaxSize().verticalScroll(przew).then(odstep)) { NaglowekL(rs, m, w.nazwa, w.cel); przyciski(); godziny(szer >= 620.dp && w.dni.size > 1); trasa(); Zrodlo(ops); Spacer(Modifier.height(28.dp)) } } }

/** „Opcje łączeń”: nowe łączenie z wybranych linii albo wszystkich linii między dwoma przystankami; własne łączenia z usuwaniem. */
@Composable
fun OpcjeLaczen(s: Stan, m: Miasto) { val k = Zi.k; val la = m.laczenia; var rs by remember(m) { mutableStateOf<List<Route>>(emptyList()) }; var a by remember(m) { mutableStateOf<StopSel?>(null) }; var b by remember(m) { mutableStateOf<StopSel?>(null) }; val moje = remember(s.laczenia, m) { la.moje(s.laczenia) }
    val pasuja = remember(rs, m) { if (rs.isEmpty()) null else la.pasujace(rs.map { it.n }).map { it.first } }
    val znal by produceState<Result<List<Route>>?>(null, a, b, m) { value = null; val x = a; val y = b; if (x != null && y != null && x.name != y.name) value = withContext(Dispatchers.IO) { runCatching { la.miedzy(x.name, y.name, m.tt) { m.z.line(it) } } } }
    val dodaj: @Composable (List<Route>, () -> Unit) -> Unit = { l, potem -> val g = l.map { it.n }; val jest = la.jest(s.laczenia, g); PrzyciskT(if (jest) "To łączenie już jest na liście" else "Dodaj łączenie", Modifier.fillMaxWidth(), enabled = l.size > 1 && !jest) { s.laczenie(la.nowe(g), true); potem() } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 18.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Tytul("Opcje łączeń") }
        item { Column(Modifier.widthIn(max = 560.dp), Arrangement.spacedBy(10.dp)) { Podtytul("Linie"); WyborLinii(m, rs, pasuja) { rs = it }; dodaj(rs) { rs = emptyList() } } }
        item { Column(Modifier.widthIn(max = 560.dp).padding(top = 12.dp), Arrangement.spacedBy(10.dp)) { Podtytul("Wszystkie linie między przystankami"); WyborPrzystanku(m, a, "Przystanek początkowy", true) { a = it }; WyborPrzystanku(m, b, "Przystanek końcowy", true) { b = it }
            if (a != null && b != null) { if (a!!.name == b!!.name) T("Przystanki muszą być różne.") else { val r = znal; when { r == null -> Wczytywanie(); r.isFailure -> T("Nie udało się wczytać rozkładów. Sprawdź połączenie z internetem."); r.getOrThrow().isEmpty() -> T("Żadna linia nie jedzie między tymi przystankami."); else -> { val l = r.getOrThrow(); ZnakiLaczenia(l, m); if (l.size == 1) T("Między tymi przystankami jeździ tylko jedna linia. Łączenie wymaga co najmniej dwóch linii.") else dodaj(l) {} } } } } } }
        if (moje.isNotEmpty()) { item { Podtytul("Twoje łączenia", Modifier.padding(top = 12.dp)) }
            itemsIndexed(moje, key = { _, w -> w.c + w.l }) { i, w -> val l = w.l.mapNotNull { la.linia(it) }; Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) k.stripe else k.bg).padding(10.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Box(Modifier.weight(1f).dotyk("Pokaż łączenie") { s.nav.idz(Ekran.Lacznie(l.map { it.id })) }) { ZnakiLaczenia(l, m, 36.dp) }; Przycisk("usun", "Usuń łączenie " + w.l.joinToString(" + "), size = 42.dp, ic = 19.dp) { s.laczenie(w, false) } } } } } }

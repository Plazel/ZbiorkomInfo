package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Odjazdy z przystanku na dziś: rozkład od razu, godziny na żywo po chwili i co 20 sekund. */
class StanTablicy { var l by mutableStateOf<List<Board>?>(null); var brak by mutableStateOf(false); var teraz by mutableDoubleStateOf(0.0); var zywe by mutableStateOf(false) }
@Composable
fun tablica(m: Miasto, st: StopSel): StanTablicy { val t = remember(m, st) { StanTablicy() }
    LaunchedEffect(m, st) { if (t.l == null) withContext(Dispatchers.IO) { runCatching { m.bo.around(st, m.clock.nowM() - 2, m.clock.nowM() + 1440) } }.let { t.teraz = m.clock.nowM(); if (it.isFailure) t.brak = true else if (!t.zywe) t.l = it.getOrNull() } }
    CoCzas(20000, m, st) { val r = withContext(Dispatchers.IO) { runCatching { val sch = m.bo.around(st, m.clock.nowM() - 180, m.clock.nowM() + 1440); m.live.departures(st, sch).let { (it ?: sch) to (it != null) } } }; r.getOrNull()?.let { t.teraz = m.clock.nowM(); t.l = it.first; t.zywe = it.second; t.brak = false } ?: run { if (t.l == null) t.brak = true } }
    CoCzas(5000, t) { t.teraz = m.clock.nowM() }
    return t }
/** odjazdy, których jeszcze nie było: pojazd widoczny na żywo znika dopiero po odjeździe */
/** najwyżej tyle najbliższych odjazdów na tablicy (cały dzień – na stronie przystanku, po wybraniu dnia) */
const val NAJBLIZSZE = 20
/** najbliższe odjazdy; [przeszle] – razem z tymi, które już były, [tylko] – jednej linii */
fun StanTablicy.nastepne(przeszle: Boolean = false, tylko: String = "", ktore: (Board) -> Boolean = { true }): List<Board> { val od = { b: Board -> b.t >= Math.floor(teraz) - (if (b.live) .5 else 0.0) }; val w = l.orEmpty().filter { (tylko.isEmpty() || it.r.id == tylko) && ktore(it) }; return (if (przeszle) w.filterNot(od) else emptyList()) + w.filter(od).take(NAJBLIZSZE) }

@Composable
fun WierszOdjazdu(b: Board, m: Miasto, teraz: Double, pas: Boolean, slupek: Boolean = true, data: Boolean = false, /** stała wysokość wiersza */ wys: androidx.compose.ui.unit.Dp? = null, /** podgląd kursu dla czytnika ekranu; samo przytrzymanie obsługuje lista ([podgladTablicy]) */ podglad: ((Run) -> Unit)? = null, dzwonek: Boolean = false, onClick: (() -> Unit)?) { val k = Zi.k; val c = BoardTime.text(b, teraz, m.kod)
    Row(Modifier.fillMaxWidth().background(if (pas) k.stripe else k.bg).then(if (onClick != null) Modifier.dotyk(onClick = onClick) else Modifier).then(if (podglad != null && b.run != null) Modifier.semantics { onLongClick(tr("Pokaż pojazd na mapie")) { podglad(b.run!!); true } } else Modifier).then(if (wys != null) Modifier.height(wys) else Modifier.heightIn(min = 46.dp)).padding(horizontal = 12.dp, vertical = if (wys != null) 2.dp else 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.width(40.dp), Alignment.CenterStart) { Znak(b.r, m.pal, 31.dp, stale = b.r.n.length <= 4) }; T(b.head, Modifier.weight(1f), if (wys != null && b.head.length > 26) 14.sp else 15.5.sp, max = 2, lh = if (wys != null) 1.2f else 1.4f); if (slupek) Slupek(b.pole, b.r.t == "rail"); if (dzwonek) Ikona("dzwonek1", 15.dp, k.fg, opis = "przypomnienie")
        T(c, Modifier.widthIn(min = 48.dp).then(if (c == ">>>") Modifier.semantics { contentDescription = "odjeżdża" } else Modifier), 15.5.sp, FontWeight.Medium, if (b.live) k.fg else k.fg.copy(alpha = .82f), align = TextAlign.End, max = 1) } }

/** Kurs otwierany z tablicy: na mapie, z listą przystanków. */
fun Stan.otworzKurs(b: Board, town: String? = null) { b.run?.let { nav.idzW(Sekcja.MAPA, Ekran.Kurs(it, null, b, town)) } ?: nav.idz(Ekran.Linia(b.r.id)) }

@Composable
fun StronaPrzystanku(s: Stan, m: Miasto, st0: StopSel) {
    var slup by rememberSaveable(st0) { mutableStateOf(st0.poles.joinToString("|")) }; val st = remember(slup) { st0.copy(poles = slup.split('|').filter { it.isNotEmpty() }) }; val poles = remember(m, st0) { m.bo.poles(st0) }; val k = Zi.k
    /* -1 – najbliższe odjazdy, 0 – cały dzisiejszy dzień */ var dz by rememberSaveable { mutableIntStateOf(-1) }; var tylko by rememberSaveable { mutableStateOf("") }; val dzis = m.clock.today(); val znany = remember(m, st0) { m.bo.stopsNamed(st0.name).any { m.bo.accepts(st0.copy(poles = emptyList()), it) } }
    if (!znany) { Srodek { Pusto("Nie znaleziono przystanku", st0.name) }; return }
    val t = if (dz < 0) tablica(m, st) else null; val dzien by liczone(m, st, dz) { if (dz < 0) emptyList() else m.bo.day(st, dzis + dz, 0) }
    val linie = liczone(m, st0) { m.bo.linesAt(st0.copy(poles = emptyList())).toHashSet().let { l -> m.sekcje.flatMap { it.lines }.distinct().filter { it in l } } }.value?.getOrNull().orEmpty()
    val l = if (t != null) t.l?.let { t.nastepne(s.przeszle, tylko) } else dzien?.getOrNull()?.filter { tylko.isEmpty() || it.r.id == tylko }
    val wybor = @Composable { Column {
            Row(verticalAlignment = Alignment.CenterVertically) { Tytul(st0.name + (st0.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f)); Gwiazda(s.lubi(st0)) { s.przelacz(st0) }; Przycisk("pinezka", "Pokaż na mapie") { s.mapaPrzystanku(st0) } }
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { val w0 = "Wszystkie słupki"; if (poles.size > 1) Lista(listOf(w0) + poles, if (st.poles.isEmpty()) w0 else st.poles.joinToString(", "), Modifier.weight(1f), "Słupek") { slup = if (it == w0) "" else it }
                fun nazwa(i: Int) = when (i) { -1 -> "Najbliższe"; 0 -> "Dzisiaj"; 1 -> "Jutro"; else -> dayNameDm(dzis + i) }
                Lista((-1..13).map(::nazwa), nazwa(dz), Modifier.weight(1f), "Dzień") { x -> dz = (-1..13).first { nazwa(it) == x } } }
            FlowRow(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { linie.forEach { r -> Znak(r, m.pal, 34.dp, przygas = tylko.isNotEmpty() && tylko != r.id) { tylko = if (tylko == r.id) "" else r.id } } }
    } }
    val naglowek = @Composable { Box(Modifier.fillMaxWidth().background(k.boardHead).padding(14.dp, 12.dp)) { T(if (dz < 0) "Najbliższe odjazdy" else dayNameDm(dzis + dz), w = FontWeight.Medium, size = 15.5.sp) } }
    val odjazdy: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {
        when { l == null && (t?.brak == true || dzien?.isFailure == true) -> item { BrakPolaczenia { s.wczytaj(m.kod) } }; l == null -> item { Wczytywanie() }; l.isEmpty() -> item { T("Brak odjazdów", Modifier.padding(14.dp, 20.dp), color = k.muted) }
            else -> itemsIndexed(l) { i, b -> if (t != null) WierszOdjazdu(b, m, t.teraz, i % 2 == 1, st.poles.size != 1, podglad = s::podejrzyj, dzwonek = s.przypomnienia.dla(b, m.kod) != null) { s.otworzKurs(b, st.town) } else WierszOdjazdu(b, m, -1e6, i % 2 == 1, st.poles.size != 1) { s.nav.idz(Ekran.Linia(b.r.id)) } } }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) { val lista = rememberLazyListState(); /* [o] – ile wierszy listy jest przed odjazdami; podgląd tylko przy najbliższych odjazdach */ @Composable fun Modifier.podglad(o: Int) = podgladTablicy(s, lista::srodekWiersza) { p -> if (t == null) null else lista.wiersz(p)?.let { l?.getOrNull(it - o)?.run } }
        if (maxWidth >= SZEROKO) { val szer = maxWidth; Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(20.dp)) { Column(Modifier.width(minOf(szer * .36f, 380.dp)).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 20.dp)) { wybor(); Zrodlo(linie.map { it.op }.distinct()) }
            Column(Modifier.weight(1f).padding(top = 14.dp)) { naglowek(); LazyColumn(Modifier.weight(1f).podglad(0), lista, contentPadding = PaddingValues(bottom = 20.dp), content = odjazdy) } } }
        else LazyColumn(Modifier.fillMaxSize().podglad(1), lista, contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 28.dp)) { item { wybor(); naglowek() }; odjazdy(); item { Zrodlo(linie.map { it.op }.distinct()) } } }
}

/** Tablica odjazdów z najbliższego albo wybranego przystanku. */
@Composable
fun Odjazdy(s: Stan, m: Miasto) { val c = LocalContext.current; val k = Zi.k
    var wyb by remember(m.kod) { mutableStateOf(s.prefs.getString("odjazdy_${m.kod}", null)?.split('|')?.let { q -> StopSel(q[0], m.kod, town = q.getOrNull(1)?.ifEmpty { null }) }?.takeIf { it.name in m.bo.stopNames }) }; var szuka by remember { mutableStateOf(maZgode(c)) }; var blad by remember { mutableStateOf<String?>(null) }; var blisko by remember(m.kod) { mutableStateOf<List<Pair<StopSel, Int>>>(emptyList()) }; var reczny by remember(m.kod) { mutableStateOf(false) }
    val wybor = { x: StopSel, r: Boolean -> wyb = x; reczny = r; s.prefs.edit().putString("odjazdy_${m.kod}", x.name + "|" + (x.town ?: "")).apply() }
    LaunchedEffect(s.wybranyDoOdjazdow) { s.wybranyDoOdjazdow?.let { wybor(it, true); szuka = false; blad = null; s.wybranyDoOdjazdow = null } }
    val prosba = zgodaNaPolozenie { if (it) { if (wlaczoneGps(c)) { blad = null; reczny = false; szuka = true } else blad = "Włącz lokalizację w telefonie, aby znaleźć najbliższy przystanek." } else blad = "Bez dostępu do położenia przystanek można wyszukać ręcznie." }
    val o = androidx.lifecycle.compose.LocalLifecycleOwner.current
    if (szuka) LaunchedEffect(m.kod) { val job = this; o.lifecycle.let { var p0: Polozenie? = null
        kotlinx.coroutines.withTimeoutOrNull(if (wyb == null) 15000 else 60000) { polozenia(c).collect { p -> if (reczny) return@collect; val q = p0; if (q != null && distM(q.lat, q.lon, p.lat, p.lon) < 30) return@collect; p0 = p
            val n = withContext(Dispatchers.IO) { m.search.near(p.lat, p.lon, 3000.0, 6) }; blisko = n; if (n.isNotEmpty()) { if (!reczny) wybor(n[0].first, false) } else s.inneMiasto.jest(p) } }
        if (blisko.isEmpty() && wyb == null) blad = "Nie znaleziono przystanku w pobliżu"; szuka = false } }
    val st = wyb
    Column(Modifier.fillMaxSize()) {
        if (st == null) { Srodek { if (szuka) Trwa("Trwa wyszukiwanie najbliższego przystanku")
            else Pusto(blad ?: "Wybierz przystanek", if (blad != null) "Spróbuj wyszukać przystanek ręcznie" else null, if (blad != null) "uwaga" else "nav_dep") { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { PrzyciskT("Najbliższy") { prosba() }; PrzyciskT("Wyszukaj", glowny = false) { s.szukanie.otworz() } } } }; return@Column }
        val t = tablica(m, st); val l = t.l?.let { t.nastepne() }; val kolej = remember(m, st) { m.bo.routesAt(st.name).let { r -> r.isNotEmpty() && r.all { it.t == "rail" } } }
        PasekUtrudnien(s, m, Alerts.board(s.alerty, kolej))
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp, 6.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) { Tytul(st.name, Modifier.weight(1f)); blisko.firstOrNull { it.first == st }?.let { T("${it.second} m", size = 13.5.sp, color = k.muted) }; Gwiazda(s.lubi(st)) { s.przelacz(st) }; Przycisk("namierz", "Odjazdy z najbliższego przystanku", on = !reczny && blisko.isNotEmpty()) { prosba() } }
        val inneP = (blisko.map { it.first } + s.lubianePrzystanki).distinct().filter { it != st }.take(8)
        if (inneP.isNotEmpty()) androidx.compose.foundation.lazy.LazyRow(Modifier.padding(bottom = 10.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(inneP.size) { i -> Box(Modifier.rog().ramka(k.line).dotyk { wybor(inneP[i], true) }.padding(12.dp, 9.dp)) { T(inneP[i].name, size = 13.5.sp, max = 1) } } }
        // słupki jednego kierunku na jednej tablicy, drugiego na drugiej: na telefonie jedna pod drugą, na szerokim ekranie obok siebie – obie widać naraz
        val podzial = if (s.kierunki) liczone(m, st) { m.bo.sides(st) }.value else Result.success(null); val dwie = podzial?.getOrNull()
        Powieksz(Modifier.weight(1f)) { when { l == null && t.brak -> Srodek { BrakPolaczenia { s.wczytaj(m.kod) } }; l == null || podzial == null -> Srodek { Wczytywanie() }; l.isEmpty() -> Srodek { Pusto("Brak odjazdów", ikona = "nav_dep") }
            dwie == null -> ListaOdjazdow(s, m, st, t, l, Modifier.fillMaxSize())
            else -> BoxWithConstraints(Modifier.fillMaxSize()) { val a = @Composable { q: Modifier -> TablicaKierunku(s, m, st, t, dwie.a, dwie::first, q) }; val b = @Composable { q: Modifier -> TablicaKierunku(s, m, st, t, dwie.b, { !dwie.first(it) }, q) }
                if (maxWidth >= SZEROKO) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp)) { a(Modifier.weight(1f).fillMaxHeight()); b(Modifier.weight(1f).fillMaxHeight()) } else Column(Modifier.fillMaxSize()) { a(Modifier.weight(1f).fillMaxWidth()); b(Modifier.weight(1f).fillMaxWidth()) } } } }
    }
}

@Composable
private fun ListaOdjazdow(s: Stan, m: Miasto, st: StopSel, t: StanTablicy, l: List<Board>, modifier: Modifier) { val lista = rememberLazyListState()
    LazyColumn(modifier.podgladTablicy(s, lista::srodekWiersza) { p -> lista.wiersz(p)?.let { l.getOrNull(it)?.run } }, lista, contentPadding = PaddingValues(bottom = 20.dp)) { itemsIndexed(l) { i, b -> WierszOdjazdu(b, m, t.teraz, i % 2 == 0, podglad = s::podejrzyj, dzwonek = s.przypomnienia.dla(b, m.kod) != null) { s.otworzKurs(b, st.town) } } } }

/** Odjazdy w jednym kierunku: nagłówek z nazwą i słupkami („Chałubińskiego 01, 03”), pod nim przewijana lista. */
@Composable
private fun TablicaKierunku(s: Stan, m: Miasto, st: StopSel, t: StanTablicy, slupki: List<String>, ktore: (Board) -> Boolean, modifier: Modifier) { val k = Zi.k; val l = t.nastepne(ktore = ktore)
    Column(modifier) { Box(Modifier.fillMaxWidth().background(k.boardHead).padding(16.dp, 8.dp)) { T(st.name + " " + slupki.joinToString(", "), Modifier.semantics { heading() }, 14.5.sp, FontWeight.Medium, max = 2) }
        if (l.isEmpty()) T("Brak odjazdów", Modifier.padding(16.dp, 14.dp), color = k.muted) else ListaOdjazdow(s, m, st, t, l, Modifier.fillMaxSize()) } }

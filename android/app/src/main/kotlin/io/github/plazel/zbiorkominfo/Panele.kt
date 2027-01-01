package io.github.plazel.zbiorkominfo

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.launch

/** Stopień wysokości panelu (0 – zwinięty, 1 – średni, 2 – cały), gdy ma go zmieniać także treść; zapamiętany po wyjściu z sekcji. */
class StanPanelu(start: Int) { var stopien by mutableIntStateOf(start); var nr by mutableIntStateOf(0); fun ustaw(i: Int) { stopien = i; nr++ } }

/** Panel u dołu mapy: przeciągany uchwytem i nagłówkiem między stopniami; ściągnięty na sam dół – [zamknij]. [zwin] – najmniejsza wysokość panelu, którego się nie zamyka. */
@Composable
fun BoxScope.Panel(h: Dp, klucz: Any?, srednio: Float, zwin: Dp? = null, zamknij: (() -> Unit)? = null, wysokosc: (Dp) -> Unit = {}, stan: StanPanelu? = null, naglowek: @Composable () -> Unit, tresc: @Composable ColumnScope.() -> Unit) { val k = Zi.k; val d = LocalDensity.current; val z = rememberCoroutineScope()
    if (LocalBok.current) { LaunchedEffect(Unit) { wysokosc(0.dp) }; Column(Modifier.fillMaxSize().drawBehind { drawLine(k.line, Offset(size.width, 0f), Offset(size.width, size.height), 1.dp.toPx()) }.padding(top = 8.dp)) { naglowek(); Column(Modifier.weight(1f).fillMaxWidth()) { tresc() } }; return }
    val px = with(d) { h.toPx() }; val lo = zwin?.let { with(d) { it.toPx() } } ?: 0f; val stopnie = listOf(lo, px * srednio, px * .92f); val a = remember(klucz, zwin != null) { Animatable(stan?.let { stopnie[it.stopien] } ?: lo) }
    LaunchedEffect(a, px, lo, stan?.nr) { if (stan != null) a.animateTo(stopnie[stan.stopien], tween(220)) else if (zwin == null) a.animateTo(stopnie[1], tween(240)) else if (a.value > stopnie[2]) a.snapTo(stopnie[2]) }
    val palec = remember(a) { floatArrayOf(lo) }
    fun doStopnia(v: Float) { val c = palec[0]; val cel = if (v < -900) stopnie.firstOrNull { it > c + 4 } ?: stopnie[2] else if (v > 900) stopnie.lastOrNull { it < c - 4 } ?: lo else stopnie.minByOrNull { Math.abs(it - c) }!!; stan?.stopien = stopnie.indexOf(cel); z.launch { a.animateTo(cel, tween(200)); if (cel == 0f) zamknij?.invoke() } }
    val drag = rememberDraggableState { dy -> palec[0] = (palec[0] - dy).coerceIn(lo, stopnie[2]); val y = palec[0]; z.launch { a.snapTo(y) } }; LaunchedEffect(a.targetValue, h) { wysokosc(with(d) { a.targetValue.toDp() }) }
    Column(Modifier.align(Alignment.BottomCenter).widthIn(max = 620.dp).fillMaxWidth().layout { m, c -> val w = a.value.toInt().coerceAtLeast(0); val p = m.measure(c.copy(minHeight = w, maxHeight = w)); layout(p.width, w) { p.place(0, 0) } }.arkusz()) {
        Column(Modifier.fillMaxWidth().draggable(drag, Orientation.Vertical, onDragStarted = { palec[0] = a.value }, onDragStopped = { doStopnia(it) }).dotyk("Zmień wysokość panelu", tlo = Color.Transparent) { val i = stopnie.indices.minByOrNull { Math.abs(stopnie[it] - a.value) }!!; val n = if (zwin != null) (if (i == 0) 1 else 0) else if (i == 2) 1 else 2; stan?.stopien = n; z.launch { a.animateTo(stopnie[n], tween(200)) } }) {
            Box(Modifier.fillMaxWidth().height(11.dp), Alignment.Center) { Spacer(Modifier.size(44.dp, 4.dp).rog(2.dp).background(k.line)) }
            naglowek() }
        Column(Modifier.weight(1f).fillMaxWidth()) { tresc() } } }

/** Kierunek i wariant zaznaczonej linii – mapa zmienia się od razu nad panelem. */
@Composable
private fun WyborTrasy(sm: StanMapy, id: String, w: MapChoice) { val k = Zi.k; val t = sm.trasa(id); fun ust(v: Int, d: Int?) = sm.wybierz(id, WybranaTrasa(v, d))
    @Composable fun wiersz(znak: String, tx: String, on: Boolean, wybierz: () -> Unit) = Row(Modifier.fillMaxWidth().background(if (on) k.panel else k.bg).dotyk(role = Role.RadioButton, onClick = wybierz).semantics { selected = on }.heightIn(min = 44.dp).padding(horizontal = 10.dp, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).rog(Rog.maly).background(if (on) k.fg else k.bg).ramka(if (on) k.fg else k.grey, r = Rog.maly), Alignment.Center) { if (znak.isNotEmpty()) T(znak, size = 14.sp, w = FontWeight.Medium, color = if (on) k.bg else k.fg, max = 1) else if (on) Ikona("zaznacz", 13.dp, k.bg) }; T(tx, Modifier.weight(1f), 15.sp, if (on) FontWeight.Medium else FontWeight.Normal, max = 2) }
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
        if (w.poczatki.isNotEmpty()) { T("Początek trasy", size = 15.sp, w = FontWeight.Medium); Column(Modifier.rog().ramka(k.line).padding(1.dp)) { wiersz("", "Wszystkie trasy", t.wariant !in w.poczatki.indices) { ust(MapChoice.MAIN, null) }; w.poczatki.forEachIndexed { i, g -> wiersz("", g.name, t.wariant == i) { ust(i, null) } } }; return@Column }
        if (w.kierunki.size > 1) { T("Kierunek", size = 15.sp, w = FontWeight.Medium); Column(Modifier.rog().ramka(k.line).padding(1.dp)) { wiersz("", "Oba kierunki", t.kierunek == null) { ust(t.wariant, null) }; w.kierunki.forEach { d -> wiersz("", w.krance(d)?.second ?: "", t.kierunek == d) { ust(if (w.kierunekWariantu(t.wariant, d) != d) MapChoice.MAIN else t.wariant, d) } } } }
        if (w.warianty.isNotEmpty()) { T("Wariant", Modifier.padding(top = 4.dp), 15.sp, FontWeight.Medium); Column(Modifier.rog().ramka(k.line).padding(1.dp)) { wiersz("", "Trasa podstawowa", t.wariant == MapChoice.MAIN) { ust(MapChoice.MAIN, t.kierunek) }; w.warianty.forEach { v -> wiersz(LITERY.getOrNull(v)?.toString() ?: "*", w.opis(v), t.wariant == v) { ust(v, w.kierunekWariantu(v, t.kierunek)) } }; if (w.warianty.size > 1) wiersz("", "Wszystkie warianty", t.wariant == MapChoice.ALL) { ust(MapChoice.ALL, t.kierunek) } } } } }
private const val LITERY = "abcdefghijklmnoprstuwxyz"
/** opis wybranej trasy w nagłówku panelu */
private fun MapChoice.podpis(v: Int, d: Int?): Pair<String, String> = if (poczatki.isNotEmpty()) (poczatki.getOrNull(v)?.name ?: "Wszystkie trasy") to "Kierunek: ${krance(null)?.second ?: ""}" else (if (v == MapChoice.MAIN) "Trasa podstawowa" else if (v == MapChoice.ALL) "Wszystkie warianty" else opis(v)) to (if (d == null) krance(null)?.let { "${it.first} – ${it.second}" } ?: "" else "Kierunek: ${krance(d)?.second ?: ""}")

/** Lista linii pod mapą: dotknięcie zaznacza linię, zaznaczone są na mapie i w nagłówku; dotknięcie numeru w nagłówku pokazuje i chowa wybór kierunku i wariantu tej linii, a sam panel zostaje taki, jaki był. */
@Composable
fun BoxScope.PanelLinii(s: Stan, m: Miasto, h: Dp, ge: MapData?, /** linie, których nie ma na schemacie – przygaszone */ poza: (Route) -> Boolean = { false }, wys: (Dp) -> Unit) { val sm = s.mapa; val k = Zi.k; val stan = remember(m.kod) { StanPanelu(0) }; val lista = rememberLazyListState(); val zak = rememberCoroutineScope(); val bok = LocalBok.current
    @Composable fun wybor(id: String) = remember(ge, id, s.nerdy, s.bezZajezdni) { wyborTrasy(s, m, ge, id)?.takeIf { it.jest } }
    /* zwinięty panel trzeba podnieść, a listę przewinąć na górę – inaczej wyboru nie byłoby widać */
    fun przelacz(id: String) { if (sm.otwarta == id && (bok || stan.stopien > 0) && lista.firstVisibleItemIndex == 0) { sm.otwarta = null; return }; sm.otwarta = id; if (!bok && stan.stopien == 0) stan.ustaw(1); zak.launch { lista.scrollToItem(0) } }
    @Composable
    fun Modifier.trasaLinii(id: String, t: MapChoice?, opis: String) = if (t == null) this else semantics { contentDescription = opis; stateDescription = if (sm.otwarta == id) "Rozwinięte" else "Zwinięte" }.dotyk { przelacz(id) }
    val jedna = sm.linie.singleOrNull()?.let { m.ix.byId[it] }; val wys0 = if (sm.linie.isEmpty()) 28.dp else if (ge != null) 40.dp else 36.dp
    Panel(h, m.kod, .5f, if (ge != null && sm.linie.isNotEmpty()) 56.dp else 48.dp, wysokosc = wys, stan = stan, naglowek = { Row(Modifier.fillMaxWidth().height(wys0).padding(end = 6.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
        if (sm.linie.isEmpty()) T("Linie", Modifier.weight(1f).padding(start = 16.dp), 15.5.sp, FontWeight.Medium) else { val w1 = jedna?.let { wybor(it.id) }
            if (jedna != null) { val (a, b) = w1?.let { val t = sm.trasa(jedna.id); it.podpis(t.wariant, t.kierunek) } ?: (null to null)
                Row(Modifier.weight(1f).fillMaxHeight().trasaLinii(jedna.id, w1, "Wybierz trasę: $a, $b").padding(start = 16.dp, end = 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Znak(jedna, m.pal, 28.dp); if (a != null && b != null) Column(Modifier.weight(1f)) { T(a, size = 14.5.sp, w = FontWeight.Medium, max = 1, lh = 1.15f); T(b, size = 13.sp, color = k.muted, max = 1, lh = 1.15f) } } }
            else LazyRow(Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(start = 13.dp, end = 5.dp)) { items(sm.linie.mapNotNull { m.ix.byId[it] }, { it.id }) { r -> val w = wybor(r.id)
                Box(Modifier.fillMaxHeight().trasaLinii(r.id, w, "Wybierz trasę: ${r.n}").padding(horizontal = 3.dp), Alignment.Center) { Znak(r, m.pal, 28.dp, przygas = sm.otwarta != null && sm.otwarta != r.id) } } }
            if (jedna != null) Przycisk("nav_tt", "Rozkład linii", size = 36.dp, ic = 20.dp) { s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(jedna.id)) }; Przycisk("zamknij", "Odznacz linie", size = 36.dp, ic = 17.dp) { sm.linie = emptyList() } } } }) {
        BoxWithConstraints { val w = maxWidth.value - 32; val rows = remember(m, w) { m.sekcje.map { it to wiersze(it.lines, w) } }
            LazyColumn(state = lista, contentPadding = PaddingValues(8.dp, 10.dp, 8.dp, 20.dp)) { item("trasa") { val id = sm.otwarta; /* chowa się jeszcze ta, która była rozwinięta */ val ost = remember { arrayOf(id) }; if (id != null) ost[0] = id; androidx.compose.animation.AnimatedVisibility(id != null, enter = expandVertically(tween(180)) + fadeIn(tween(180)), exit = shrinkVertically(tween(130)) + fadeOut(tween(110))) { ost[0]?.let { q -> wybor(q)?.let { Box(Modifier.padding(horizontal = 8.dp)) { WyborTrasy(sm, q, it) } } } } }; rows.forEach { (sec, l) -> item(sec.name) { val ids = sec.lines.map { it.id }; val on = ids.all { it in sm.linie }; /* cały nagłówek zaznacza i odznacza linie kategorii */ Box(Modifier.fillMaxWidth().padding(vertical = 3.dp).rog().dotyk(if (on) "Odznacz wszystkie" else "Zaznacz wszystkie") { sm.linie = if (on) sm.linie - ids.toSet() else (sm.linie + ids).distinct() }.semantics { heading(); selected = on }.heightIn(min = 44.dp).padding(horizontal = 8.dp, vertical = 6.dp), Alignment.CenterStart) { T(sec.name, size = 15.sp, w = FontWeight.Medium) } }
                items(l) { row -> Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 9.dp), Arrangement.spacedBy(9.dp)) { row.forEach { r -> val on = r.id in sm.linie; Znak(r, m.pal, przygas = sm.linie.isNotEmpty() && !on || poza(r)) { if (on) sm.linie = sm.linie - r.id else { sm.linie = sm.linie + r.id } } } } } } } } } }

/** Tablica przystanku dotkniętego na mapie; węzeł ze schematu ([w] – kilka przystanków): odjazdy wszystkich albo jednego z nich, wybór pod nazwą. */
@Composable
fun BoxScope.PanelPrzystanku(s: Stan, m: Miasto, w: List<StopSel>, h: Dp, wys: (Dp) -> Unit) { val sm = s.mapa; val tt = w.map { key(it) { tablica(m, it) } }; val k = Zi.k; val teraz = tt.maxOf { it.teraz }; val on = if (w.size == 1) 0 else w.indexOfFirst { it.name == sm.zWezla }; val st = w.getOrNull(on)
    val tu = if (st == null) w.indices.toList() else listOf(on); val l = if (tu.all { tt[it].l == null }) null else tu.flatMap { i -> tt[i].nastepne().map { it to w[i] } }.let { x -> if (tu.size == 1) x else x.sortedBy { it.first.t }.take(NAJBLIZSZE) }
    Panel(h, w, .44f, zamknij = { sm.przystanek = null }, wysokosc = wys, naglowek = { Column(Modifier.fillMaxWidth().padding(bottom = if (w.size == 1) 4.dp else 10.dp)) { Row(Modifier.fillMaxWidth().heightIn(min = if (w.size == 1) 40.dp else 46.dp).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        T(st?.name ?: w.joinToString { it.name }, Modifier.weight(1f), 17.sp, FontWeight.Bold, max = 2, lh = 1.25f)
        if (st != null) Przycisk("slupek", if (w.size == 1) "Przejdź do przystanku" else "Przejdź do przystanku: ${st.name}", size = 40.dp, ic = 20.dp) { s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(st)) }; Przycisk("zamknij", "Zamknij", size = 40.dp, ic = 17.dp) { sm.przystanek = null } }
        if (w.size > 1) WyborZWezla(m, w, on, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) { sm.zWezla = w.getOrNull(it)?.name } } }) {
        val lista = remember(w, on) { LazyListState() }; LazyColumn(Modifier.podgladTablicy(s, lista::srodekWiersza) { p -> lista.wiersz(p)?.let { l?.getOrNull(it)?.first?.run } }, lista) { when { l == null && tu.any { tt[it].brak } -> item { T("Brak połączenia z internetem", Modifier.padding(16.dp), color = k.muted) }; l == null -> item { Wczytywanie() }; l.isEmpty() -> item { T("Brak odjazdów", Modifier.padding(16.dp), color = k.muted) }; else -> itemsIndexed(l) { i, (b, q) -> WierszOdjazdu(b, m, teraz, i % 2 == 0, podglad = s::podejrzyj, dzwonek = s.przypomnienia.dla(b, m.kod) != null) { b.run?.let { s.nav.idz(Ekran.Kurs(it, null, b, q.town)) } } } } } } }

/** Przełącznik odjazdów węzła: „Wszystkie” i każdy przystanek – ikony jego pojazdów, a przy dwóch takich samych także to, czym różni się nazwa. Wygląd jak [Wybor]; [on] – numer przystanku, −1 – wszystkie. */
@Composable
private fun WyborZWezla(m: Miasto, w: List<StopSel>, on: Int, modifier: Modifier, ustaw: (Int) -> Unit) = BoxWithConstraints(modifier.fillMaxWidth()) { val k = Zi.k; val mt = rememberTextMeasurer(); val d = LocalDensity.current; val st = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, fontFamily = Roboto); val wsz = tr("Wszystkie")
    class Pole(val i: Int, val ikony: List<String>, val tekst: String) { val ik = if (ikony.isEmpty()) 0f else ikony.size * 21f + (ikony.size - 1) * 6f + (if (tekst.isEmpty()) 0f else 6f); val txt = if (tekst.isEmpty()) 0f else mt.measure(tekst, st).size.width / d.density + 1; val pelna = ik + txt + 20; val min = ik + (if (ikony.isEmpty()) txt else minOf(txt, 60f)) + 20 }
    val pola = remember(m, w, wsz, d) { val r = w.map { q -> m.rodzajePrzystanku(q.name).mapNotNull { IKONA[it] } }; listOf(Pole(-1, emptyList(), wsz)) + w.mapIndexed { i, q -> Pole(i, r[i], Schemat.krotko(q.name, w.indices.filter { r[it] == r[i] }.map { w[it].name })) } }
    /* w jednym rzędzie, a gdy się nie mieszczą (węzeł z wieloma przystankami) – w kilku; równe, o ile najdłuższy napis na to pozwala */
    val rzedy = remember(pola, maxWidth) { val o = ArrayList<List<Pair<Pole, Float>>>(); var r = ArrayList<Pole>(); val W = maxWidth.value; fun koniec() { if (r.isEmpty()) return; val c = W - (r.size - 1); val a = r.sumOf { it.pelna.toDouble() }.toFloat(); val b = r.sumOf { it.min.toDouble() }.toFloat(); o += if (r.all { it.pelna <= c / r.size }) r.map { it to 1f } else if (a <= c) r.map { it to it.pelna + (c - a) / r.size } else r.map { it to it.min + (it.pelna - it.min) * ((c - b) / (a - b)).coerceIn(0f, 1f) }; r = ArrayList() }
        pola.forEach { p -> if (r.isNotEmpty() && r.sumOf { it.min.toDouble() } + p.min + r.size > W) koniec(); r += p }; koniec(); o }
    Column(Modifier.fillMaxWidth().rog().ramka(k.line)) { rzedy.forEachIndexed { j, r -> if (j > 0) Kreska(); Row(Modifier.fillMaxWidth().height(40.dp)) { r.forEachIndexed { x, (p, waga) -> val jest = p.i == on; val c = if (jest) k.bg else k.fg; if (x > 0) Spacer(Modifier.width(1.dp).fillMaxHeight().background(k.line))
        Row(Modifier.weight(waga).fillMaxHeight().background(if (jest) k.fg else Color.Transparent).dotyk(role = Role.Tab) { ustaw(p.i) }.clearAndSetSemantics { contentDescription = if (p.i < 0) wsz else w[p.i].name; selected = jest; role = Role.Tab; onClick { ustaw(p.i); true } }.padding(horizontal = 6.dp), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) { p.ikony.forEach { Ikona(it, 21.dp, c, bg = if (jest) k.fg else k.bg) }; if (p.tekst.isNotEmpty()) T(p.tekst, Modifier.weight(1f, false), 14.sp, FontWeight.Medium, c, max = 1) } } } } } }

/** Kurs: linia i kierunek, opóźnienie, przystanki z godzinami – od ostatniego minionego. */
@Composable
fun BoxScope.PanelKursu(s: Stan, m: Miasto, e: Ekran.Kurs, h: Dp, wys: (Dp) -> Unit) { val q = e.stan(); val k = Zi.k; val run = q.run; val v = q.t?.veh ?: q.veh; val r = run?.r ?: v?.let { m.live.routeOf(it) }
    var wszystkie by remember(e) { mutableStateOf(false) }; val plan = e.bezPojazdu(m); val dt = java.time.LocalDate.ofEpochDay((e.dzien ?: 0).toLong())
    Panel(h, e, .44f, zamknij = { s.nav.wstecz() }, wysokosc = wys, naglowek = { Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (r != null) Znak(r, m.pal, 38.dp) { s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) } else if (v != null) T(v.line, size = 18.sp, w = FontWeight.Bold)
        Column(Modifier.weight(1f)) { T(run?.let { m.tt.name(it.d, it.ps.last()) } ?: v?.head?.ifEmpty { null } ?: r?.ends?.joinToString(" – ") ?: "", size = 16.sp, w = FontWeight.Medium, max = 2); val d = q.t?.delay; val nr = v?.label?.takeIf { it.isNotEmpty() && v?.est == false }?.let { "pojazd $it" }
            val op = when { q.t == null -> null; d == null -> if (q.t?.live == true) null else "według rozkładu"; Math.abs(d) < 60 -> "na czas"; d > 0 -> "${d / 60} min opóźnienia"; else -> "${-d / 60} min przed czasem" }; OpisKursu(op, listOfNotNull(nr, v?.model?.ifEmpty { null }, if (plan) e.brygada?.let { "brygada $it" } else null, if (plan && e.dzien != m.clock.today()) "%d.%02d".format(dt.dayOfMonth, dt.monthValue) else null), 2) }
        val od = e.b; if (PRZYPOMNIENIA_ODJAZDU && od != null && od.t > m.clock.nowM()) { val p = s.przypomnienia.dla(od, m.kod) != null; Przycisk(if (p) "dzwonek1" else "dzwonek", "Przypomnij o odjeździe", size = 38.dp, ic = 20.dp) { s.przypomnij = od to e.town } }; if (run != null && !plan && s.jest(Sekcja.MSIP)) Przycisk("nav_guide", "Otwórz w mSIP", size = 38.dp, ic = 21.dp) { s.msip(m, run) }
        if (!q.sledz && !plan) Przycisk("namierz", "Śledź pojazd", size = 40.dp, ic = 20.dp) { q.sledz = true }; Przycisk("zamknij", "Zamknij", size = 40.dp, ic = 17.dp) { s.nav.wstecz() } }; Kreska() }) {
        if (run == null) { if (q.brak) T("Brak informacji o trasie", Modifier.padding(16.dp), color = k.muted) else Wczytywanie(); return@Panel }
        val t = q.t; val nx = if (plan) -1 else t?.next ?: 0; val od = if (wszystkie) 0 else maxOf(0, nx - 1); val lc = kolorLinii(run.r, m.pal, k); val st = rememberLazyListState(); val obj = objazdyLinii(s, m, run.r.takeIf { !plan || e.dzien == m.clock.today() })?.get(run.di); val kot = obj?.kotwica(run.ps.toList())
        Column { if (obj != null) ZnakObjazdu(Modifier.padding(16.dp, 8.dp)); LazyColumn(state = st, contentPadding = PaddingValues(bottom = 16.dp)) { if (od > 0) item("wczesniej") { Box(Modifier.fillMaxWidth().dotyk { wszystkie = true }.padding(40.dp, 10.dp)) { T("Wcześniejsze przystanki ($od)", size = 13.5.sp, color = k.muted) } }
            items((od until run.ps.size).toList(), { it }) { j -> val z = m.ix.stops[m.tt.stopOf(run.d, run.pi, j)] ?: m.tt.stop(run.d, run.ps[j]); val min = j < nx; val pl = (run.t0 + run.off[j]).toDouble(); val rz = t?.times?.get(j) ?: pl; val pom = obj != null && run.ps[j] in obj.pominiete; val inna = BoardTime.clock(rz) != BoardTime.clock(pl) && t?.live == true && !min && !pom
                Column { Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).background(if (j == nx) k.panel else k.bg).dotyk { s.mapaPrzystanku(StopSel(z.name, m.kod)) }.drawBehind { val x = 25.dp.toPx(); val y = size.height / 2; val w = 3.dp.toPx(); val c0 = if (min) lc.copy(alpha = .35f) else lc; if (j > 0) drawLine(if (j <= nx) lc.copy(alpha = .35f) else lc, Offset(x, 0f), Offset(x, y), w); if (j < run.ps.size - 1) drawLine(c0, Offset(x, y), Offset(x, size.height), w); drawCircle(k.bg, 6.dp.toPx(), Offset(x, y)); if (j == run.ps.size - 1 || j == 0) drawCircle(c0, 6.dp.toPx(), Offset(x, y)) else drawCircle(c0, 5.dp.toPx(), Offset(x, y), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }.padding(start = 46.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    T(z.name, Modifier.weight(1f), 15.3.sp, if (j == nx) FontWeight.Bold else FontWeight.Normal, if (min || pom) k.muted else k.fg, max = 2, skresl = pom); Slupek(z.pole, run.r.t == "rail", size = 13f)
                    if (inna) androidx.compose.foundation.text.BasicText(BoardTime.clock(pl), style = androidx.compose.ui.text.TextStyle(k.muted, 13.sp, fontFamily = Roboto, textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough)); if (!pom) T(BoardTime.clock(rz), Modifier.width(44.dp), 15.sp, FontWeight.Medium, if (min) k.muted else k.fg, align = TextAlign.End, max = 1) }; if (obj != null && run.ps[j] == kot) PrzystankiObjazdu(m, obj, if (min) lc.copy(alpha = .35f) else lc, 25, 46, 3f) } } } } } }

package io.github.plazel.zbiorkominfo

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.transformWhile
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Położenie, dopóki ekran jest widoczny: najpierw szybko i dokładnie, potem co kilkanaście sekund. */
@Composable
private fun SledzOkolice(q: Okolica, m: Miasto) { val c = LocalContext.current; val o = LocalLifecycleOwner.current
    LaunchedEffect(m) { o.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { if (!wlaczoneGps(c)) { if (q.l == null) q.blad = "Lokalizacja w telefonie jest wyłączona"; return@repeatOnLifecycle }; q.blad = null
        withTimeoutOrNull(20000) { polozenia(c, 1000).transformWhile { emit(it); it.dokl > 25 }.collect { q.ustaw(m, it) } }; if (q.l == null) q.blad = "Nie udało się ustalić położenia"
        polozenia(c, 15000).collect { q.ustaw(m, it) } } }
    LaunchedEffect(m, q.l == null) { if (q.l != null) q.dokladnie(m) } }

/** Home: odjazdy z najbliższego przystanku, mapka okolicy, ulubione rozkłady i przystanki. */
@Composable
fun Home(s: Stan, m: Miasto) = BoxWithConstraints(Modifier.fillMaxSize().semantics { paneTitle = "Home" }) { val c = LocalContext.current; val q = remember(m.kod) { s.okolica.apply { dla(m.kod) } }; var zgoda by remember { mutableStateOf(maZgode(c)) }; if (zgoda) SledzOkolice(q, m)
    val prosba = zgodaNaPolozenie { zgoda = it; q.blad = if (it) null else "Aplikacja nie ma dostępu do położenia" }; val st = (q.wybrany ?: q.l?.firstOrNull()?.first)?.let { x -> q.nr?.let { x.copy(poles = listOf(it)) } ?: x }; val al = Alerts.traffic(s.alerty); val sz = maxWidth; val wys = maxHeight; val ile = if (wys < 560.dp) 4 else if (wys < 700.dp) 5 else if (wys < 1000.dp) 6 else 10; val ulub = s.lubianeRozklady.isNotEmpty() || s.lubianePrzystanki.isNotEmpty()
    val gora = @Composable { PasekUtrudnien(s, m, al) }
    val brak: @Composable () -> Unit = { val bl = q.blad
        if (zgoda && bl == null && q.l == null) Trwa("Trwa wyszukiwanie najbliższego przystanku")
        else Pusto(if (q.l != null) "Brak przystanków w pobliżu" else bl ?: "Odjazdy z najbliższego przystanku", ikona = if (q.l != null || bl != null) "uwaga" else "namierz") { if (q.l == null) PrzyciskT(if (zgoda) "Spróbuj ponownie" else "Włącz położenie") { if (zgoda && !wlaczoneGps(c)) runCatching { c.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } else { if (zgoda) { zgoda = false }; prosba() } } } }
    if (sz >= SZEROKO) Column(Modifier.fillMaxSize()) { gora(); Row(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1.1f).fillMaxHeight()) { if (st == null) Srodek { brak() } else Tablica(s, m, st, null, Modifier.weight(1f)) }
        if (st != null || ulub) Column(Modifier.weight(1f).fillMaxHeight().padding(top = 16.dp, end = 16.dp, bottom = 16.dp), Arrangement.spacedBy(14.dp)) { if (st != null) Mapka(s, m, Modifier.weight(1f).fillMaxWidth()); if (ulub) Column(Modifier.heightIn(max = wys * (if (st != null) .46f else 1f)).verticalScroll(rememberScrollState())) { Ulubione(s, m) } } } }
    else if (st == null && !ulub) Column(Modifier.fillMaxSize()) { gora(); Srodek(Modifier.weight(1f).fillMaxWidth()) { brak() } }
    else if (st != null && !ulub && wys >= 480.dp) Column(Modifier.fillMaxSize()) { gora(); Tablica(s, m, st, ile, Modifier); Mapka(s, m, Modifier.padding(top = 14.dp).weight(1f).fillMaxWidth()) }
    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) { gora()
        /* z ulubionymi pod spodem: na środku miejsca, które za chwilę zajmie tablica i mapka – nic się wtedy nie przesuwa */
        if (st == null) Box(Modifier.fillMaxWidth().heightIn(min = (58.dp + 46.dp * ile) * LocalDensity.current.fontScale.coerceIn(1f, 1.6f) + (wys * .3f).coerceIn(180.dp, 400.dp) + 18.dp), Alignment.Center) { brak() } else { Tablica(s, m, st, ile, Modifier); Mapka(s, m, Modifier.padding(16.dp, 14.dp, 16.dp, 4.dp).fillMaxWidth().height((wys * .3f).coerceIn(180.dp, 400.dp))) }
        if (ulub) Column(Modifier.padding(horizontal = 16.dp)) { Ulubione(s, m) } } }

/** Tablica przystanku: [ile] wierszy albo (null) lista na całą wysokość. Zajmuje zawsze tyle samo miejsca – niezależnie od długości nazwy, liczby odjazdów i wczytywania (wymaganie użytkownika). */
@Composable
private fun Tablica(s: Stan, m: Miasto, st: StopSel, ile: Int?, modifier: Modifier) { val k = Zi.k; val q = s.okolica; val t = tablica(m, st); val l = t.l?.let { t.nastepne() }; val skala = LocalDensity.current.fontScale.coerceIn(1f, 1.6f); val wiersz = 46.dp * skala; val wysPx = with(LocalDensity.current) { wiersz.roundToPx() }; val dluga = st.name.length > 21
    Column(modifier) { Row(Modifier.fillMaxWidth().height(58.dp * skala).padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).fillMaxHeight().dotyk("Wszystkie odjazdy z przystanku") { s.nav.idz(Ekran.Przystanek(st.copy(poles = emptyList()))) }.padding(start = 16.dp, end = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(st.name + (st.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f, false).semantics { heading() }, if (dluga) 16.5.sp else 20.sp, FontWeight.Bold, max = 2, lh = 1.2f); st.poles.singleOrNull()?.let { Slupek(it, "R" in q.rodzaje(st), size = 15f) } ?: q.l?.firstOrNull { it.first == st }?.let { T("${it.second} m", size = 13.5.sp, color = k.muted, max = 1) } }
            if (q.wybrany != null) Przycisk("namierz", "Najbliższy przystanek") { q.najblizszy() }; st.copy(poles = emptyList()).let { x -> Gwiazda(s.lubi(x)) { s.przelacz(x) } } }
        @Composable fun stany(): Boolean { if (l == null && t.brak) BrakPolaczenia { s.wczytaj(m.kod) } else if (l == null) Box(Modifier.fillMaxWidth().height(wiersz * (ile ?: 6)), Alignment.Center) { Kolko() } else if (l.isEmpty()) Pusto("Brak odjazdów", ikona = "nav_dep") else return false; return true }
        if (ile != null) Box(Modifier.fillMaxWidth().height(wiersz * ile), if (l.isNullOrEmpty()) Alignment.Center else Alignment.TopCenter) { if (!stany()) Column(Modifier.podgladTablicy(s, { p -> ((p.y / wysPx).toInt() + .5f) * wysPx }) { p -> l?.take(ile)?.getOrNull((p.y / wysPx).toInt())?.run }) { l!!.take(ile).forEachIndexed { i, b -> WierszOdjazdu(b, m, t.teraz, i % 2 == 0, wys = wiersz, podglad = s::podejrzyj, dzwonek = s.przypomnienia.dla(b, m.kod) != null) { s.otworzKurs(b, st.town) } } } }
        else if (!stany()) { Powieksz(Modifier.weight(1f)) { val lista = rememberLazyListState(); LazyColumn(Modifier.fillMaxSize().podgladTablicy(s, lista::srodekWiersza) { p -> lista.wiersz(p)?.let { l?.getOrNull(it)?.run } }, lista, contentPadding = PaddingValues(bottom = 20.dp)) { itemsIndexed(l!!) { i, b -> WierszOdjazdu(b, m, t.teraz, i % 2 == 0, podglad = s::podejrzyj, dzwonek = s.przypomnienia.dla(b, m.kod) != null) { s.otworzKurs(b, st.town) } } } } } } }

/** Ulubione rozkłady (z najbliższymi godzinami) i przystanki. */
@Composable
private fun Ulubione(s: Stan, m: Miasto) = BoxWithConstraints { val ile = if (maxWidth < 420.dp) 2 else 3; Column { val k = Zi.k; val minuta by produceState(0) { while (true) { kotlinx.coroutines.delay(20000); value += 1 } }
    Podtytul("Ulubione", Modifier.padding(top = 12.dp, bottom = 6.dp))
    s.lubianeRozklady.forEach { (u, r) -> key(u.id, u.di, u.si) { UlubionyRozklad(s, m, u, r, minuta, ile) } }
    s.lubianePrzystanki.forEach { p -> Kreska(); Row(Modifier.fillMaxWidth().dotyk { s.nav.idz(Ekran.Przystanek(p)) }.heightIn(min = 48.dp).padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.width(40.dp), Alignment.Center) { Ikona("slupek", 19.dp, k.muted) }; T(p.name + (p.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f), 15.5.sp, max = 2); Ikona("prawo", 15.dp, k.muted) } } } }

@Composable
private fun UlubionyRozklad(s: Stan, m: Miasto, u: Ulubiony, r: Route, minuta: Int, ile: Int) { val k = Zi.k; val w by liczone(m, u, minuta) { m.skrot(u, r) }; var ost by remember { mutableStateOf<Skrot?>(null) }; w?.getOrNull()?.let { ost = it }; val x = ost; if (w?.isSuccess == true && w?.getOrNull() == null) return
    Kreska(); Row(Modifier.fillMaxWidth().dotyk { s.nav.idz(Ekran.Rozklad(r.id, u.di, x?.si ?: u.si)) }.heightIn(min = 54.dp).padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.widthIn(min = 40.dp)) { Znak(r, m.pal, 31.dp) }
        Column(Modifier.weight(1f)) { T(x?.stop ?: u.n, size = 15.5.sp, w = FontWeight.Medium, max = 1); T(x?.head ?: "", size = 13.5.sp, color = k.muted, max = 1) }; x?.godz?.let { T(it.take(ile).joinToString("   "), size = 14.5.sp, align = TextAlign.End, max = 1) } } }

class Skrot(val si: Int, val stop: String, val head: String, val godz: List<String>)
/** najbliższe odjazdy ulubionego rozkładu; null – linia nie staje już na tym przystanku */
private fun Miasto.skrot(u: Ulubiony, r: Route): Skrot? { val d = z.line(r).dirs.getOrNull(u.di) ?: return null
    // numer wiersza zmienia się razem z rozkładem – pewna jest nazwa przystanku
    val si = u.si.takeIf { it in d.stops.indices && (u.n.isEmpty() || tt.name(d, it) == u.n) } ?: d.stops.indices.firstOrNull { tt.name(d, it) == u.n } ?: return null; val teraz = Math.floor(clock.nowM()); val dzis = clock.today()
    val t = (-1..1).flatMap { i -> tt.depsTw(d, si, d.planOn(dzis + i)).filter { !it.ar }.map { it.t + i * 1440 } }.filter { it >= teraz }.sorted().take(3); return Skrot(si, tt.name(d, si), d.head, t.map { "%d:%02d".format(it / 60 % 24, it % 60) }) }

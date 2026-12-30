package io.github.plazel.zbiorkominfo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.Jezyk
import io.github.plazel.zbiorkominfo.core.Cities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Działy ustawień; [grupa] – odstępy na liście, [rodzic] – podstrona otwierana z innego działu, nie z listy. */
enum class Dzial(val tytul: String, val ikona: String, val grupa: Int, val rodzic: Dzial? = null) { KONTO("Konto", "konto1", 0), MIASTO("Miasto", "miasto", 0), OGOLNE("Ogólne", "ustawienia", 1), WYGLAD("Wygląd", "motyw", 1), POWIADOMIENIA("Powiadomienia", "dzwonek", 1), ROZKLADY("Rozkłady", "nav_tt", 2), MAPA("Mapa", "nav_map", 2), MSIP("mSIP", "nav_guide", 2), NERDY("Dla nerdów", "okulary", 3),
    PASEK("Dolny pasek", "pasek", 1, WYGLAD), PAMIEC("Rozkłady w telefonie", "pobierz", 2, ROZKLADY) }

/** Nagłówek ustawień: przycisk cofania i tytuł. Tylko tutaj – w pozostałych miejscach cofa się gestem systemowym. */
@Composable
private fun NaglowekUstawien(s: Stan, t: String, cofa: Boolean = true, cofnij: () -> Unit = { s.nav.wstecz() }) = Row(Modifier.fillMaxWidth().padding(start = if (cofa) 6.dp else 16.dp, end = 16.dp).height(60.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) { if (cofa) Przycisk("wstecz", "Wstecz", onClick = cofnij); Tytul(t, Modifier.weight(1f)) }

/** Wiersz z nazwą i wartością – obie tej samej wielkości; ze strzałką, gdy coś otwiera. */
@Composable
fun Wartosc(t: String, v: String, modifier: Modifier = Modifier, ikona: String? = null, kropka: Boolean = false, on: Boolean = false, onClick: (() -> Unit)? = null) { val k = Zi.k
    Row(modifier.fillMaxWidth().background(if (on) k.panel else k.bg).then(if (onClick != null) Modifier.dotyk(onClick = onClick) else Modifier).heightIn(min = if (ikona != null) 54.dp else 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (ikona != null) Ikona(ikona, 22.dp, bg = if (on) k.panel else k.bg); T(t, if (v.isEmpty()) Modifier.weight(1f) else Modifier, 16.sp, if (on) FontWeight.Medium else FontWeight.Normal)
        if (v.isNotEmpty()) T(v, Modifier.weight(1f), 16.sp, color = if (onClick != null) k.muted else k.fg, align = androidx.compose.ui.text.style.TextAlign.End, max = 2); if (kropka) Spacer(Modifier.size(8.dp).background(k.accent)); if (onClick != null) Ikona("prawo", 14.dp, k.muted) } }

/** Przycisk, który sam pokazuje, co się dzieje: w trakcie – kółko i postęp, po zakończeniu przez chwilę wynik z ikoną. [praca] zwraca wynik i czy się udało. */
@Composable
fun PrzyciskZeStanem(t: String, trwa: String, modifier: Modifier = Modifier, postep: String? = null, praca: suspend () -> Pair<String, Boolean>) { val k = Zi.k; val z = rememberCoroutineScope(); var pracuje by remember { mutableStateOf(false) }; var wynik by remember { mutableStateOf<Pair<String, Boolean>?>(null) }; LaunchedEffect(wynik) { if (wynik != null) { delay(4000); wynik = null } }
    val on = !pracuje && wynik == null; Row(modifier.fillMaxWidth().heightIn(min = 48.dp).rog().ramka(if (on) k.fg else k.line).dotyk(enabled = on) { pracuje = true; z.launch { wynik = praca(); pracuje = false } }.semantics { liveRegion = LiveRegionMode.Polite }.padding(16.dp, 10.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (pracuje) Kolko(18.dp) else wynik?.let { Ikona(if (it.second) "zaznacz" else "uwaga", 18.dp) }; T(if (pracuje) trwa + (postep?.let { " $it" } ?: "") else wynik?.first ?: t, size = 15.sp, w = FontWeight.Medium, max = 2) } }

/** Wiersz wyboru jednej z kilku możliwości. */
@Composable
fun WierszWyboru(t: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) { val k = Zi.k
    Row(modifier.fillMaxWidth().background(if (on) k.panel else k.bg).dotyk(role = Role.RadioButton, onClick = onClick).semantics { selected = on }.heightIn(min = 48.dp).padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(t, Modifier.weight(1f), 16.sp, if (on) FontWeight.Medium else FontWeight.Normal); if (on) Ikona("zaznacz", 17.dp, bg = k.panel) } }

/** Ustawienia w działach; na szerokim ekranie lista działów zostaje z lewej. */
@Composable
fun Ustawienia(s: Stan, d: Dzial?) = BoxWithConstraints(Modifier.fillMaxSize()) { val k = Zi.k; val dzialy = Dzial.entries.filter { it.rodzic == null && (it != Dzial.MSIP || s.jest(Sekcja.MSIP)) && (it != Dzial.NERDY || s.konta.konto != null) }
    @Composable fun lista(on: Dzial?) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp)) { dzialy.forEachIndexed { i, x -> if (i > 0 && dzialy[i - 1].grupa != x.grupa) { Spacer(Modifier.height(20.dp)); Kreska() }; Wartosc(x.tytul, when (x) { Dzial.KONTO -> s.konta.konto?.nazwa ?: "Zaloguj się"; Dzial.MIASTO -> s.kod?.let { Cities.name(it) } ?: ""; Dzial.WYGLAD -> MOTYWY.first { it.first == s.motyw }.second; Dzial.OGOLNE -> s.aktualizator.nowa?.let { "Nowa wersja ${it.nazwa}" } ?: ""; else -> "" }, ikona = x.ikona, kropka = x == Dzial.OGOLNE && s.aktualizator.nowa != null, on = on == x) { s.nav.ustawienia(x, on == null) }; Kreska() } }
    if (maxWidth >= SZEROKO) { val on = d?.takeIf { (it.rodzic ?: it) in dzialy } ?: dzialy.first(); BackHandler(d != null) { if (on.rodzic != null) s.nav.wstecz() else s.nav.okno = null }
        Row(Modifier.fillMaxSize()) { Column(Modifier.width(330.dp)) { NaglowekUstawien(s, "Ustawienia") { s.nav.okno = null }; lista(on.rodzic ?: on) }; Spacer(Modifier.fillMaxHeight().width(1.dp).background(k.line)); Box(Modifier.weight(1f).fillMaxHeight()) { key(on) { TrescDzialu(s, on, true) { NaglowekUstawien(s, on.nazwa(true), on.rodzic != null) } } } } }
    else if (d == null) Column { NaglowekUstawien(s, "Ustawienia"); lista(null) } else TrescDzialu(s, d, false) { NaglowekUstawien(s, d.nazwa(false)) } }
private fun Dzial.nazwa(bok: Boolean) = if (this == Dzial.PASEK && bok) "Pasek z sekcjami" else tytul
private val MOTYWY = listOf("auto" to "Automatyczny", "jasny" to "Jasny", "ciemny" to "Ciemny")

@Composable
private fun TrescDzialu(s: Stan, d: Dzial, bok: Boolean, naglowek: @Composable () -> Unit) { val k = Zi.k
    when (d) { Dzial.MIASTO -> return Column { naglowek(); WyborMiasta(s, true) }; Dzial.PAMIEC -> return Column { naglowek(); Pamiec(s) }; Dzial.PASEK -> return UstawieniaPaska(s, bok, naglowek); else -> {} }
    @Composable fun pod(t: String, m: Modifier = Modifier.padding(top = 22.dp, bottom = 8.dp)) = T(t, m, 15.5.sp, FontWeight.Medium)
    Column { naglowek(); Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).widthIn(max = 640.dp).padding(bottom = 32.dp)) { when (d) {
        Dzial.KONTO -> KontoUstawienia(s)
        Dzial.OGOLNE -> { pod("Język", Modifier.padding(top = 4.dp, bottom = 8.dp)); (linkedMapOf(TELEFONU to "Język telefonu") + Jezyk.NAZWY).let { j -> Lista(j.values.toList(), j.getValue(s.wyborJezyka), opis = "Język") { n -> s.wyborJezyka = j.entries.first { it.value == n }.key } }
            if (!s.kierowca) { /* kierowca zaczyna od mKomputera */ pod("Widok domyślny"); val u = s.uklad; Wybor(listOf(Sekcja.HOME to "Home", Sekcja.ROZKLADY to "Rozkłady", Sekcja.ODJAZDY to "Tablica", Sekcja.MAPA to "Mapa").filter { s.jest(it.first) && it.first !in u.ukryte }.map { it.first.name to it.second }, s.poczatek.name) { s.start = it } }
            val a = s.aktualizator; pod("Aplikacja"); Dana("Wersja", BuildConfig.VERSION_NAME); a.nowa?.let { Kreska(); Dana("Nowa wersja", it.nazwa) }; PrzyciskT(if (a.nowa != null) "Zaktualizuj" else "Sprawdź aktualizacje", Modifier.padding(top = 10.dp).fillMaxWidth(), glowny = a.nowa != null, enabled = !a.zajety) { a.sprawdz() } }
        Dzial.WYGLAD -> { pod("Motyw", Modifier.padding(top = 4.dp, bottom = 8.dp)); Wybor(MOTYWY, s.motyw, Modifier.padding(bottom = 14.dp)) { s.motyw = it }; Dalej(Dzial.PASEK.nazwa(bok)) { s.nav.ustawienia(Dzial.PASEK) } }
        Dzial.ROZKLADY -> { Przelacznik("Ukryj trasy wariantów", s.bezWariantow) { s.bezWariantow = it }; Kreska(); Przelacznik("Ukryj trasy kursów z/do zajezdni", s.bezZajezdni) { s.bezZajezdni = it }; Kreska(); Przelacznik("Pokazuj objazdy", s.objazdy, beta = true) { s.objazdy = it }; Kreska(); Przelacznik("Pokazuj przeszłe kursy na stronie przystanku", s.przeszle) { s.przeszle = it }; Kreska(); Dalej(Dzial.PAMIEC.tytul) { s.nav.ustawienia(Dzial.PAMIEC) } }
        Dzial.MAPA -> { pod("Podkład", Modifier.padding(top = 4.dp, bottom = 8.dp)); Wybor(listOf("mapa" to "Mapa", "schemat" to "Schemat"), s.podklad, Modifier.padding(bottom = 14.dp)) { s.podklad = it; s.mapa.zamiast = false }; Przelacznik("Scalaj kierunki", s.scalaj) { s.scalaj = it }; Kreska(); Przelacznik("Oznacz opóźnienia kolorami", s.opoznieniaKolor) { s.opoznieniaKolor = it } }
        Dzial.MSIP -> UstawieniaMsip(s)
        Dzial.POWIADOMIENIA -> UstawieniaPowiadomien(s)
        // opcje podrzędne widać zawsze; przy wyłączonym „Dla nerdów” są wyszarzone i pokazują zapamiętany wybór
        Dzial.NERDY -> { Przelacznik("Dla nerdów", s.nerdy) { s.nerdy = it; s.sekcjeZmienione() }; Kreska(); Przelacznik("Numer brygady przy numerze linii", s.brygadyZ, enabled = s.nerdy) { s.brygady = it }
            if (Sekcja.TABLICA.klucz?.let { s.konta.wylaczone(it) } != true) { Kreska(); Przelacznik("Autozapis tablic kierunkowych", s.tablicaAuto, enabled = s.nerdy) { s.tablicaAuto = it } } }
        else -> {} } } } }

/** wiersz ze strzałką bez marginesów z boku: podstrona działu albo ustawienia systemu */
@Composable
fun Dalej(t: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().dotyk(onClick = onClick).padding(vertical = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(t, Modifier.weight(1f)); Ikona("prawo", 14.dp, Zi.k.muted) }

/** nazwa i wartość bez marginesów z boku */
@Composable
fun Dana(t: String, v: String) = Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).padding(vertical = 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { T(t, Modifier.weight(1f)); T(v, w = FontWeight.Medium, max = 2) }

/** Miasta, których rozkłady są w całości w telefonie: działają bez internetu, a po uruchomieniu aplikacji pobierane są tylko zmiany. */
@Composable
private fun Pamiec(s: Stan) { val k = Zi.k; val z = rememberCoroutineScope(); class W(val jest: Long, val caly: Boolean, val bedzie: Long)
    val w by produceState<Map<String, W>>(emptyMap(), s.pamiecNr, s.wPamieci) { value = withContext(Dispatchers.IO) { if (s.baza.spis == null) runCatching { s.baza.nowySpis() }; OBSZARY.associate { (a, _) -> a to runCatching { W(s.baza.rozmiar(a), s.baza.pelny(a), s.baza.wielkosc(a)) }.getOrDefault(W(0, false, 0)) } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 28.dp)) {
        item { Column(Modifier.widthIn(max = 640.dp)) { s.miasto?.let { Dana("Rozkłady z dnia", it.ix.generated.substringBefore(' ')); Kreska() }; if (s.sprawdzono > 0) { Dana("Ostatnie sprawdzenie", kiedy(s.sprawdzono)); Kreska() }; if (s.czekaNaWifi) { Dana("Nowsze rozkłady", "Pobranie przez Wi‑Fi"); Kreska() }
            Dana("Zajęte miejsce", mb(w.filter { it.key in s.wPamieci }.values.sumOf { it.jest })); Kreska()
            PrzyciskZeStanem("Sprawdź rozkłady", "Trwa sprawdzanie rozkładów", Modifier.padding(top = 18.dp, bottom = 10.dp), s.postep?.let { "${it.done} / ${it.total}" }) { val o = s.miasto?.ix?.generated; val ok = s.odswiez(); (if (!ok) "Brak połączenia z internetem" else if (s.miasto?.ix?.generated != o) "Pobrano nowsze rozkłady" else "Rozkłady są aktualne") to ok }
            Przelacznik("Pobieraj tylko przez Wi‑Fi", s.tylkoWifi) { s.tylkoWifi = it; if (!it && s.czekaNaWifi) z.launch { s.odswiez(false) } } } }
        OBSZARY.groupBy { it.second }.forEach { (n, l) -> item(n) { T(n, Modifier.padding(top = 20.dp, bottom = 6.dp), 15.5.sp, FontWeight.Medium) }
            items(l, { it.first }) { (a, _) -> val on = a in s.wPamieci; val x = w[a]; val trwa = s.pobierany == a && on
                Column(Modifier.widthIn(max = 640.dp)) { Row(Modifier.fillMaxWidth().dotyk(role = Role.Checkbox) { s.wPamieci(a, !on) }.semantics { contentDescription = nazwaObszaru(a) + if (on) ", zapisane w telefonie" else ", niezapisane" }.padding(vertical = 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Pole01(on); T(nazwaObszaru(a), Modifier.weight(1f), 16.sp, max = 1)
                    if (trwa) { s.postep?.let { T("${it.done} / ${it.total}", size = 16.sp) }; Kolko(18.dp) } else if (x != null) T(if (on && x.caly) mb(x.jest) else if (on) "Niepobrane" else if (x.bedzie > 0) mb(x.bedzie) else "", size = 16.sp, color = if (on) k.fg else k.muted) }; Kreska() } } } } }
private fun nazwaObszaru(a: String) = Cities.name(if (a == "tri") "all" else a)
private fun kiedy(t: Long): String { val z = java.time.ZoneId.systemDefault(); val d = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(t), z); val dni = java.time.temporal.ChronoUnit.DAYS.between(d.toLocalDate(), java.time.LocalDate.now(z)); return (if (dni == 0L) "Dzisiaj" else if (dni == 1L) "Wczoraj" else "%02d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year)) + ", %d:%02d".format(d.hour, d.minute) }

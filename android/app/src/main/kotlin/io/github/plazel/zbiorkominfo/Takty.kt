package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.*

/** Wybór w Taktach, osobny dla każdego miasta i zapamiętany w telefonie. */
class StanTaktow(private val s: Stan, private val kod: String) {
    var linie by mutableStateOf<List<String>>(emptyList()); var kierunek by mutableIntStateOf(0); var naLinii by mutableStateOf(""); var dzien by mutableIntStateOf(0)
    var tryb by mutableStateOf("l"); var stop by mutableStateOf<StopSel?>(null); var slupki by mutableStateOf<List<String>>(emptyList())
    var podswietl by mutableStateOf(false); var war by mutableStateOf(Takty.Warunek.WIEKSZY); var x by mutableIntStateOf(15); var od by mutableStateOf<Int?>(null); var doG by mutableStateOf<Int?>(null); var zwarty by mutableStateOf(false)
    init { s.prefs.getString("takty_$kod", null)?.let { t -> runCatching { JsonParser.parseString(t).asJsonObject.let { o -> fun i(k: String) = o[k]?.takeIf { it.isJsonPrimitive }?.asInt
        linie = o.getAsJsonArray("l").map { it.asString }; tryb = o["t"].asString; o["s"]?.asString?.let { stop = StopSel(it, kod, town = o["c"]?.asString) }; slupki = o.getAsJsonArray("p").map { it.asString }; podswietl = o["h"].asBoolean; war = Takty.Warunek.entries.first { it.kod == o["w"].asString }; x = o["x"].asInt; od = i("od"); doG = i("do"); zwarty = o["z"].asBoolean } } } }
    fun zapisz() { s.prefs.edit().putString("takty_$kod", JsonObject().apply { add("l", JsonArray().apply { linie.forEach { add(it) } }); addProperty("t", tryb); stop?.let { addProperty("s", it.name); it.town?.let { t -> addProperty("c", t) } }; add("p", JsonArray().apply { slupki.forEach { add(it) } }); addProperty("h", podswietl); addProperty("w", war.kod); addProperty("x", x); od?.let { addProperty("od", it) }; doG?.let { addProperty("do", it) }; addProperty("z", zwarty) }.toString()).apply() }
}

@Composable
fun TaktyEkran(s: Stan, m: Miasto) { val t = remember(m.kod) { StanTaktow(s, m.kod) }; val k = Zi.k; val dzis = m.clock.today(); val dni = remember(m, dzis) { Takty.dni(m.ix, m.kod, dzis) }; val day = dzis + t.dzien.coerceIn(0, maxOf(0, dni.size - 1))
    val rs = remember(m, t.linie) { t.linie.mapNotNull { m.poNumerze(it) } }; val linie = t.tryb == "l"
    val pol by liczone(m, rs) { val l = Laczenie(m.tt, m.z); if (rs.isEmpty()) null else if (rs.size == 1) l.jedna(rs[0]) else l.polacz(rs) }
    val p = pol?.getOrNull()?.takeIf { it.rs.map { r -> r.id }.toSet() == rs.map { r -> r.id }.toSet() }; val ki = if (p == null || t.kierunek >= p.kierunki.size) 0 else t.kierunek; val wsp = p?.kierunki?.getOrNull(ki); val na = wsp?.przystanki?.let { if (t.naLinii in it) t.naLinii else it[0] }; val st = t.stop?.takeIf { it.name in m.bo.stopNames }?.copy(poles = t.slupki)
    val odj by liczone(m, p, ki, na, day, linie, st) { if (linie) { if (p == null || na == null) null else Takty.linie(m.tt, p, ki, na, day) } else st?.let { Takty.przystanek(m.bo, it, day) } }
    val wynik = remember(odj, t.war, t.x, t.od, t.doG) { odj?.getOrNull()?.let { Takty.licz(it, t.war, t.x, t.od, t.doG) } }
    val wybor: @Composable () -> Unit = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Tytul("Takty", Modifier.padding(top = 2.dp)); Wybor(listOf("l" to "Linie", "s" to "Przystanek"), t.tryb) { t.tryb = it; t.zapisz() }
        if (linie) { WyborLinii(m, rs) { l -> t.linie = l.map { it.n }; t.kierunek = 0; t.naLinii = ""; t.zapisz() }; when { rs.isEmpty() -> {}; pol?.isFailure == true -> T("Nie udało się wczytać rozkładów. Sprawdź połączenie z internetem.", color = k.muted); p == null -> Wczytywanie(); p.kierunki.isEmpty() -> Pusto("Brak wspólnego odcinka", "Te linie nie mają co najmniej dwóch kolejnych wspólnych przystanków."); else -> { fun nazwa(i: Int) = p.kierunki[i].przystanki.let { it.first() + " – " + it.last() }
            Opis("Kierunek") { Lista(p.kierunki.indices.map(::nazwa), nazwa(ki), Modifier.fillMaxWidth(), "Kierunek") { x -> t.kierunek = p.kierunki.indices.first { nazwa(it) == x }; t.naLinii = "" } }; Opis("Przystanek") { Lista(wsp!!.przystanki, na!!, Modifier.fillMaxWidth(), "Przystanek") { t.naLinii = it } } } } }
        else { WyborPrzystanku(m, t.stop) { t.stop = it; t.slupki = emptyList(); t.zapisz() }; if (st != null) { val sl = remember(m, t.stop) { m.bo.poles(st.copy(poles = emptyList())) }; if (sl.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { sl.forEach { n -> val on = n in t.slupki; Box(Modifier.rog().background(if (on) k.fg else k.bg).ramka(if (on) k.fg else k.line).dotyk { t.slupki = if (on) t.slupki - n else t.slupki + n; t.zapisz() }.padding(12.dp, 9.dp)) { Slupek(n, color = if (on) k.bg else k.fg) } } } } }
        if (if (linie) wsp != null else st != null) { fun nazwa(i: Int) = when (i) { 0 -> "Dzisiaj"; 1 -> "Jutro"; else -> dayNameDm(dzis + i) }
            Opis("Dzień") { Lista(dni.indices.map(::nazwa), nazwa(day - dzis), Modifier.fillMaxWidth(), "Dzień") { x -> t.dzien = dni.indices.first { nazwa(it) == x } } }
            Column { Przelacznik("Podświetl kursy, gdy odstęp jest", t.podswietl) { t.podswietl = it; t.zapisz() }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Lista(Takty.Warunek.entries.map { it.opis }, t.war.opis, Modifier.weight(1f), "Warunek") { o -> t.war = Takty.Warunek.entries.first { it.opis == o }; t.podswietl = true; t.zapisz() }
                    var v by remember { mutableStateOf(TextFieldValue("${t.x}")) }; PoleT(v, { n -> v = n.copy(text = n.text.filter { it.isDigit() }.take(3)); t.x = v.text.toIntOrNull() ?: 0; t.podswietl = true; t.zapisz() }, "Odstęp w minutach", Modifier.width(70.dp), KeyboardType.Number, TextAlign.End); T("min") } }
            Opis("Statystyka w godzinach") { Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { val g = (0..47).map { hm(it * 30) }; Lista(listOf("cały dzień") + g, t.od?.let { hm(it) } ?: "cały dzień", Modifier.weight(1f), "Od godziny") { o -> t.od = g.indexOf(o).takeIf { it >= 0 }?.times(30); t.zapisz() }; T("–"); Lista(listOf("cały dzień") + g, t.doG?.let { hm(it) } ?: "cały dzień", Modifier.weight(1f), "Do godziny") { o -> t.doG = g.indexOf(o).takeIf { it >= 0 }?.times(30); t.zapisz() } } } }
        wynik?.takeIf { it.first.isNotEmpty() }?.let { Liczby(it.second, t) } } }
    val lista: LazyListScope.(Int) -> Unit = { kol -> if (if (linie) wsp != null else st != null) when { odj?.isFailure == true -> item { BrakPolaczenia { s.wczytaj(m.kod) } }; wynik == null -> item { Wczytywanie() }
        wynik.first.isEmpty() -> item { T("Tego dnia nie ma odjazdów.", Modifier.padding(vertical = 18.dp), color = k.muted) }
        else -> { val sl = !linie && t.slupki.size != 1
            if (t.zwarty) { val wi = wynik.first.chunked(kol); itemsIndexed(wi) { i, w -> Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) k.stripe else k.bg)) { w.forEach { WierszTaktu(it, m, t, sl, true, Modifier.weight(1f)) }; repeat(kol - w.size) { Spacer(Modifier.weight(1f)) } } } } else itemsIndexed(wynik.first) { i, w -> WierszTaktu(w, m, t, sl, false, Modifier.background(if (i % 2 == 0) k.stripe else k.bg)) } } } }
    val nad: @Composable () -> Unit = { if (wynik?.first?.isNotEmpty() == true) Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { T("Odjazdy", Modifier.weight(1f), 15.5.sp, FontWeight.Medium); Przycisk("kolumny", "Widok kompaktowy", on = t.zwarty, size = 40.dp, ic = 19.dp) { t.zwarty = !t.zwarty; t.zapisz() } } }
    BoxWithConstraints(Modifier.fillMaxSize()) { val w = maxWidth
        if (w >= SZEROKO) Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(24.dp)) { val lw = minOf(w * .4f, 400.dp); Column(Modifier.width(lw).fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 14.dp)) { wybor() }; Column(Modifier.weight(1f).padding(top = 8.dp)) { nad(); LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) { lista(maxOf(2, ((w - lw - 56.dp) / 170.dp).toInt())) } } }
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 14.dp, 16.dp, 28.dp)) { item { wybor(); nad() }; lista(maxOf(2, ((w - 32.dp) / 170.dp).toInt())) } } }

/** Podpis nad polem. */
@Composable
fun Opis(t: String, modifier: Modifier = Modifier, tresc: @Composable () -> Unit) = Column(modifier, Arrangement.spacedBy(6.dp)) { Podtytul(t); tresc() }

/** Wybór kilku linii: wybrane ze znakiem usuwania i pole z podpowiedziami; [pasuja] – linie proponowane najpierw, zanim coś wpisano. */
@Composable
fun WyborLinii(m: Miasto, rs: List<Route>, pasuja: List<Route>? = null, ustaw: (List<Route>) -> Unit) { val k = Zi.k; var q by remember { mutableStateOf(TextFieldValue("")) }; var fok by remember { mutableStateOf(false) }; val fm = LocalFocusManager.current
    val wszystkie = remember(m) { m.sekcje.flatMap { it.lines }.distinct() }; val f = q.text.trim().uppercase(); val prop = remember(f, rs, m, pasuja) { (if (f.isEmpty() && pasuja != null) pasuja else wszystkie).filter { r -> rs.none { it.id == r.id } && (f.isEmpty() || r.n.uppercase().startsWith(f) || r.n.uppercase().trimStart { it.isLetter() }.startsWith(f)) }.sortedWith(compareBy({ it.n.uppercase() != f }, { !it.n.uppercase().startsWith(f) })).take(40) }
    val dodaj = { r: Route -> ustaw(rs + r); q = TextFieldValue("") }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (rs.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { rs.forEachIndexed { i, r -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { if (i > 0) T("+", color = k.muted); Row(Modifier.rog().ramka(k.line).dotyk("Usuń linię ${r.n}") { ustaw(rs - r) }.padding(6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Znak(r, m.pal, 32.dp); Ikona("zamknij", 12.dp, k.muted) } } } }
        Pole(q, { q = it }, if (rs.isEmpty()) "Linia" else "Dodaj linię", onFokus = { fok = it }) { prop.firstOrNull()?.takeIf { f.isNotEmpty() }?.let { dodaj(it); fm.clearFocus() } }
        if (fok || f.isNotEmpty()) Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).rog().ramka(k.line).padding(1.dp).verticalScroll(rememberScrollState())) { if (prop.isEmpty()) T("Brak wyników", Modifier.padding(12.dp), color = k.muted); prop.forEach { r -> Row(Modifier.fillMaxWidth().dotyk { dodaj(r); fm.clearFocus() }.padding(10.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Znak(r, m.pal, 30.dp); T(r.ends.joinToString(" – "), Modifier.weight(1f), 14.5.sp, max = 2) } } } } }

/** Wybór przystanku z podpowiedziami; [nazwy] – sama nazwa, bez miejscowości przy powtórzonych. */
@Composable
fun WyborPrzystanku(m: Miasto, st: StopSel?, podpis: String = "Przystanek", nazwy: Boolean = false, wybrano: (StopSel) -> Unit) { val k = Zi.k; val nazwa = { x: StopSel -> x.name + (x.town?.let { " (" + Cities.name(it) + ")" } ?: "") }; var q by remember(m) { mutableStateOf(TextFieldValue(st?.let(nazwa) ?: "")) }; var fok by remember { mutableStateOf(false) }; val fm = LocalFocusManager.current
    val prop = remember(q.text, m) { if (q.text.isBlank()) emptyList() else m.search.find(q.text, true).filter { it.pole == null }.map { StopSel(it.stop!!, m.kod, town = it.town.takeIf { !nazwy }) }.distinct() }
    val wez = { x: StopSel -> if (st != x) wybrano(x); q = TextFieldValue(nazwa(x)); fm.clearFocus() }
    Column { Pole(q, { q = it }, podpis, onFokus = { fok = it }) { prop.firstOrNull()?.let(wez) }
        if (fok && q.text.isNotBlank() && q.text != st?.let(nazwa)) Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).rog().ramka(k.line).padding(1.dp).verticalScroll(rememberScrollState())) { if (prop.isEmpty()) T("Brak wyników", Modifier.padding(12.dp), color = k.muted); prop.forEach { x -> T(nazwa(x), Modifier.fillMaxWidth().dotyk { wez(x) }.padding(12.dp, 12.dp)) } } } }

@Composable
private fun Liczby(x: Takty.Statystyka, t: StanTaktow) { val k = Zi.k; val min = { v: Int? -> v?.let { "$it min" } ?: "–" }
    val l = listOf("${x.odjazdow}" to if (t.od != null || t.doG != null) "odjazdów w tych godzinach" else "odjazdów", (x.sredni?.let { Takty.liczba(it) + " min" } ?: "–") to "średni odstęp", (x.oczekiwanie?.let { Takty.liczba(it) + " min" } ?: "–") to "średnie oczekiwanie", min(x.najdluzszy) to "najdłuższa przerwa" + if (x.najdluzszy != null) " (do ${hm(x.najdluzszyDo)})" else "", min(x.najkrotszy) to "najkrótszy odstęp") + if (t.podswietl) listOf("${x.spelnia}" to "kursów spełnia warunek") else emptyList()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { l.chunked(2).forEach { w -> Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(8.dp)) { w.forEach { (a, b) -> Column(Modifier.weight(1f).fillMaxHeight().rog().background(k.panel).padding(12.dp, 9.dp)) { T(a, size = 18.sp, w = FontWeight.Bold); T(b, size = 13.sp, color = k.muted) } }; if (w.size == 1) Spacer(Modifier.weight(1f)) } } } }

@Composable
private fun WierszTaktu(w: Takty.Wiersz, m: Miasto, t: StanTaktow, slupek: Boolean, zwarty: Boolean, modifier: Modifier) { val k = Zi.k; val hit = t.podswietl && w.spelnia; val g = w.odstep?.let { "+$it min" } ?: "pierwszy"
    Row(modifier.fillMaxWidth().then(if (hit) Modifier.background(k.alert.copy(alpha = .13f)) else Modifier).alpha(if (w.wZakresie) 1f else .45f).semantics(true) { contentDescription = "${hm(w.o.t)}, linia ${w.o.r.n}, ${w.o.head}, $g" }.padding(horizontal = if (zwarty) 6.dp else 10.dp, vertical = if (zwarty) 4.dp else 7.dp), Arrangement.spacedBy(if (zwarty) 7.dp else 12.dp), Alignment.CenterVertically) {
        T(hm(w.o.t), size = if (zwarty) 14.sp else 15.5.sp, w = FontWeight.Medium); Znak(w.o.r, m.pal, if (zwarty) 24.dp else 30.dp); if (zwarty) Spacer(Modifier.weight(1f)) else { T(w.o.head, Modifier.weight(1f), 15.sp, max = 2); if (slupek) Slupek(w.o.pole, w.o.r.t == "rail") }
        T(g, size = if (zwarty) 13.sp else 14.5.sp, w = if (hit) FontWeight.Bold else FontWeight.Normal, color = if (hit) k.alert else k.muted, max = 1) } }

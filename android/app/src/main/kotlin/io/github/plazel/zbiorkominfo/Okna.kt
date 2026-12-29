package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Wyszukiwarka linii i przystanków. */
@Composable
fun Szukaj(s: Stan, m: Miasto) { var q by remember { mutableStateOf(TextFieldValue("")) }; val fr = remember { FocusRequester() }; val tylko = s.nav.sekcja == Sekcja.ODJAZDY; val k = Zi.k
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }; val l by produceState<List<Hit>>(emptyList(), q.text, m) { value = withContext(Dispatchers.Default) { m.search.find(q.text, tylko) } }
    val wybierz = { h: Hit -> val r = h.route; if (r != null) { if (s.nav.sekcja == Sekcja.MAPA) s.mapaLinii(listOf(r.id)) else s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) } else { val st = StopSel(h.stop!!, m.kod, listOfNotNull(h.pole), h.town); when (s.nav.sekcja) { Sekcja.ODJAZDY -> { s.wybranyDoOdjazdow = st.copy(poles = emptyList()); s.nav.okno = null }; Sekcja.MAPA -> s.mapaPrzystanku(st); else -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(st)) } } }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) { Pole(q, { q = it }, if (tylko) "Wyszukaj przystanek" else "Wyszukaj linię lub przystanek", Modifier.padding(vertical = 14.dp), fr, { Ikona("szukaj", 18.dp, k.muted) }) { l.firstOrNull()?.let(wybierz) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) { itemsIndexed(l) { i, h -> val r = h.route
            Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) k.stripe else k.bg).dotyk { wybierz(h) }.heightIn(min = 48.dp).padding(10.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (r != null) { Znak(r, m.pal, 32.dp); T(r.ends.joinToString(" – "), Modifier.weight(1f), max = 2) } else { Box(Modifier.width(32.dp), Alignment.Center) { Ikona("slupek", 18.dp, k.muted) }; T(h.stop!! + (h.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f)); h.pole?.let { Slupek(it) } } } }
            if (q.text.isNotBlank() && l.isEmpty()) item { T("Brak wyników", Modifier.padding(vertical = 16.dp), color = k.muted) } } } }

private val KRAJE = listOf("Polska" to listOf("gda", "sop", "gdy", "all", "wej", "waw", "krk", "wro", "poz", "ldz", "gzm", "lub", "byd", "ns", "km"), "Niemcy" to listOf("ber", "ham", "muc", "kol", "ffm", "ffo", "kie", "fl"), "Czechy" to listOf("prg", "brn", "ost"), "Słowacja" to listOf("bts"), "Holandia" to listOf("ams", "haa"), "Norwegia" to listOf("osl", "brg"))

@Composable
fun WyborMiasta(s: Stan) { val c = LocalContext.current; val k = Zi.k; var stan by remember { mutableStateOf<String?>(null) }; val z = rememberCoroutineScope()
    val znajdz = zgodaNaPolozenie { ok -> if (!ok) stan = "Bez dostępu do położenia wybierz miasto z listy." else if (!wlaczoneGps(c)) stan = "Lokalizacja w telefonie jest wyłączona." else { stan = ""; z.launch { val p = kotlinx.coroutines.withTimeoutOrNull(12000) { var o: Polozenie? = null; polozenia(c).collectUntil { o = it; it.dokl < 3000 }; o }
        val w = p?.let { withContext(Dispatchers.IO) { s.baza.fresh("miasta.json", 7 * 86400000L)?.let { b -> runCatching { Search.cityAt(b, p.lat, p.lon) }.getOrNull() } } }; if (w != null && w.second < 8000) s.wybierz(w.first) else stan = if (p == null) "Nie udało się ustalić położenia." else "W pobliżu nie ma miasta z rozkładami." } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 28.dp)) {
        item { Row(verticalAlignment = Alignment.CenterVertically) { Tytul("Wybierz miasto", Modifier.weight(1f)); if (stan == "") Kolko(24.dp, Modifier.padding(end = 10.dp)) else Przycisk("namierz", "Miasto według położenia") { znajdz() } }; stan?.takeIf { it.isNotEmpty() }?.let { T(it, Modifier.padding(top = 6.dp), 14.sp, color = k.muted) } }
        KRAJE.forEach { (n, l) -> item(n) { Podtytul(n, Modifier.padding(top = 18.dp, bottom = 4.dp)) }; items(l, { it }) { x -> val on = x == s.kod; Row(Modifier.fillMaxWidth().background(if (on) k.panel else k.bg).dotyk { s.wybierz(x) }.padding(10.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) { T(Cities.name(x), Modifier.weight(1f), 16.sp, if (on) FontWeight.Medium else FontWeight.Normal); if (on) Ikona("zaznacz", 17.dp) }; Kreska() } }
    } }
suspend fun <V> kotlinx.coroutines.flow.Flow<V>.collectUntil(f: (V) -> Boolean) { try { collect { if (f(it)) throw Koniec() } } catch (e: Koniec) { } }
private class Koniec : kotlinx.coroutines.CancellationException()

@Composable
fun Ustawienia(s: Stan) { val z = rememberCoroutineScope(); val k = Zi.k; var spr by remember { mutableStateOf(false) }; var wynik by remember { mutableStateOf<String?>(null) }; val a = s.aktualizator
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).widthIn(max = 640.dp)) { Tytul("Ustawienia", Modifier.padding(vertical = 16.dp))
        Podtytul("Motyw", Modifier.padding(bottom = 8.dp)); Wybor(listOf("auto" to "Automatyczny", "jasny" to "Jasny", "ciemny" to "Ciemny"), s.motyw) { s.motyw = it }
        Podtytul("Rozkłady", Modifier.padding(top = 22.dp, bottom = 2.dp)); Przelacznik("Ukryj trasy wariantów", s.bezWariantow) { s.bezWariantow = it }; Kreska(); Przelacznik("Ukryj trasy kursów z/do zajezdni", s.bezZajezdni) { s.bezZajezdni = it }; Kreska(); Przelacznik("Pokazuj przeszłe kursy na stronie przystanku", s.przeszle) { s.przeszle = it }
        Podtytul("Mapa", Modifier.padding(top = 22.dp, bottom = 2.dp)); Przelacznik("Kolory opóźnień pojazdów", s.opoznieniaKolor) { s.opoznieniaKolor = it }
        Podtytul("Dane rozkładów", Modifier.padding(top = 22.dp, bottom = 8.dp)); s.miasto?.let { T("Rozkłady z dnia ${it.ix.generated}" + (if (s.sprawdzono > 0) ", sprawdzone ${kiedy(s.sprawdzono)}" else ""), size = 14.5.sp, color = k.muted) }
        Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { PrzyciskT("Odśwież rozkłady", glowny = false, enabled = !spr) { spr = true; wynik = null; z.launch { val o = s.miasto?.ix?.generated; val ok = s.odswiez(); spr = false; wynik = if (!ok) "Brak połączenia" else if (s.miasto?.ix?.generated != o) "Pobrano nowsze rozkłady" else "Rozkłady są aktualne" } }
            if (spr) { Kolko(22.dp); s.postep?.let { T("${it.done} / ${it.total}", size = 14.sp, color = k.muted) } } else wynik?.let { T(it, size = 14.sp, color = k.muted) } }
        Podtytul("Aplikacja", Modifier.padding(top = 26.dp, bottom = 8.dp)); T("ZbiorkomInfo ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", size = 14.5.sp, color = k.muted)
        PrzyciskT(if (a.nowa != null) "Zaktualizuj do wersji ${a.nowa!!.nazwa}" else "Sprawdź aktualizacje", Modifier.padding(top = 10.dp, bottom = 32.dp), glowny = a.nowa != null, enabled = !a.zajety) { a.sprawdz() }
    } }

/** Okno aktualizacji aplikacji: wynik sprawdzenia, postęp pobierania, instalacja. */
@Composable
fun OknoAktualizacji(s: Stan) { val a = s.aktualizator; val x = a.s; if (x is Aktualizator.S.Nic) return; val c = LocalContext.current; val k = Zi.k; val zamknij = { a.s = Aktualizator.S.Nic }
    @Composable fun przyciski(vararg p: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp, Alignment.End)) { p.forEach { it() } }
    @Composable fun trwa(t: String, il: Float?, op: String?) = Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) { Kolko(38.dp); Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { T(t, w = FontWeight.Medium); if (il != null) Box(Modifier.fillMaxWidth().height(6.dp).background(k.line)) { Spacer(Modifier.fillMaxWidth(il.coerceIn(0f, 1f)).fillMaxHeight().background(k.fg)) }; if (op != null) T(op, size = 13.5.sp, color = k.muted) } }
    Okno({ if (!a.zajety) zamknij() }, !a.zajety) { when (x) {
        is Aktualizator.S.Sprawdzam -> trwa("Trwa sprawdzanie aktualizacji…", null, null)
        is Aktualizator.S.Aktualna -> { T("Aplikacja jest aktualna", size = 17.sp, w = FontWeight.Bold); T("Wersja ${BuildConfig.VERSION_NAME}", color = k.muted); przyciski({ PrzyciskT("Zamknij", onClick = zamknij) }) }
        is Aktualizator.S.Jest -> { T("Nowa wersja ${x.w.nazwa}", size = 17.sp, w = FontWeight.Bold); if (x.w.zmiany.isNotEmpty()) Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) { x.w.zmiany.forEach { T("• $it") } }; T("Zainstalowana wersja: ${BuildConfig.VERSION_NAME}" + (if (x.w.rozmiar > 0) ", do pobrania ${mb(x.w.rozmiar)}" else ""), size = 13.5.sp, color = k.muted); przyciski({ PrzyciskT("Później", glowny = false, onClick = zamknij) }, { PrzyciskT("Aktualizuj") { a.aktualizuj(x.w) } }) }
        is Aktualizator.S.Zgoda -> { T("Potrzebna zgoda systemu", size = 17.sp, w = FontWeight.Bold); T("Android musi pozwolić aplikacji ZbiorkomInfo na instalowanie aktualizacji. W ustawieniach włącz „Zezwalaj z tego źródła” i wróć tutaj."); przyciski({ PrzyciskT("Anuluj", glowny = false, onClick = zamknij) }, { PrzyciskT("Otwórz ustawienia") { runCatching { c.startActivity(a.ustawieniaZgody()) } } }) }
        is Aktualizator.S.Pobieram -> { trwa("Trwa pobieranie wersji ${x.w.nazwa}…", if (x.z > 0) x.ile.toFloat() / x.z else 0f, "${mb(x.ile)} z ${mb(x.z)}"); przyciski({ PrzyciskT("Anuluj", glowny = false) { a.przerwij() } }) }
        is Aktualizator.S.Instaluje -> trwa("Trwa instalowanie wersji ${x.w.nazwa}…", null, null)
        is Aktualizator.S.Blad -> { T("Aktualizacja się nie udała", size = 17.sp, w = FontWeight.Bold); T(x.t); przyciski({ PrzyciskT("Zamknij", glowny = false, onClick = zamknij) }, { PrzyciskT("Spróbuj ponownie") { x.w?.let { a.s = Aktualizator.S.Jest(it); a.aktualizuj(it) } ?: a.sprawdz() } }) }
        else -> {} } } }
private fun kiedy(t: Long): String { val z = java.time.ZoneId.systemDefault(); val d = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(t), z); val dni = java.time.temporal.ChronoUnit.DAYS.between(d.toLocalDate(), java.time.LocalDate.now(z)); return (if (dni == 0L) "dziś" else if (dni == 1L) "wczoraj" else "%02d.%02d".format(d.dayOfMonth, d.monthValue)) + " o %d:%02d".format(d.hour, d.minute) }
private fun mb(b: Long) = "%.1f MB".format(java.util.Locale("pl"), b / 1048576.0)

@Composable
fun Aktualnosci(s: Stan, m: Miasto) { val l = s.alerty.filter { it.info }; val k = Zi.k
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { Tytul("Aktualności") }
        if (l.isEmpty()) item { if (s.alertyBrak) Wczytywanie() else Pusto("Brak aktualności", "Przewoźnik nie opublikował teraz żadnych aktualności.") }
        items(l) { a -> var open by androidx.compose.runtime.saveable.rememberSaveable(a.key) { mutableStateOf(false) }; val uri = androidx.compose.ui.platform.LocalUriHandler.current; val rs = a.lines.mapNotNull { m.poNumerze(it) }
            Column(Modifier.fillMaxWidth().ramka(k.line).dotyk { open = !open }.padding(16.dp, 14.dp), Arrangement.spacedBy(9.dp)) {
                val strona: @Composable () -> Unit = { if (a.url.startsWith("http")) Przycisk("okno", "Szczegóły na stronie przewoźnika", size = 32.dp, ic = 17.dp) { runCatching { uri.openUri(a.url) } } }
                val tyt: @Composable (Modifier) -> Unit = { mo -> val (t, i) = zeZnakami(if (rs.isEmpty()) a.title else Alerts.title(a), m, a.lines, true); T(t, mo, 16.sp, inline = i, lh = 1.5f) }
                if (rs.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { tyt(Modifier.weight(1f)); strona() }
                else { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { rs.forEach { r -> Znak(r, m.pal, 28.dp) { s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) } } }; strona() }; tyt(Modifier) }
                if (open) Alerts.paragraphs(a).forEach { (p, h) -> zeZnakami(p, m, a.lines, h).let { (t, i) -> T(t, size = 14.8.sp, inline = i, lh = 1.5f) } } } } } }

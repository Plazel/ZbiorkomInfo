package io.github.plazel.zbiorkominfo

import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val KRAJE = listOf("Polska" to listOf("gda", "sop", "gdy", "all", "wej", "waw", "krk", "wro", "poz", "ldz", "gzm", "lub", "byd", "ns", "km"), "Niemcy" to listOf("ber", "ham", "muc", "kol", "ffm", "ffo", "kie", "fl"), "Czechy" to listOf("prg", "brn", "ost"), "Słowacja" to listOf("bts"), "Holandia" to listOf("ams", "haa"), "Norwegia" to listOf("osl", "brg"))

/** Lista miast: na cały ekran przy pierwszym uruchomieniu, potem w ustawieniach ([bok] – bez własnego tytułu). */
@Composable
fun WyborMiasta(s: Stan, bok: Boolean = false) { val c = LocalContext.current; val k = Zi.k; var stan by remember { mutableStateOf<String?>(null) }; val z = rememberCoroutineScope()
    val znajdz = zgodaNaPolozenie { ok -> if (!ok) stan = "Bez dostępu do położenia wybierz miasto z listy." else if (!wlaczoneGps(c)) stan = "Lokalizacja w telefonie jest wyłączona." else { stan = ""; z.launch { val p = kotlinx.coroutines.withTimeoutOrNull(12000) { var o: Polozenie? = null; polozenia(c).collectUntil { o = it; it.dokl < 3000 }; o }
        val w = p?.let { withContext(Dispatchers.IO) { s.baza.fresh("miasta.json", 7 * 86400000L)?.let { b -> runCatching { Search.cityAt(b, p.lat, p.lon) }.getOrNull() } } }; if (w != null && w.second < 8000) s.wybierz(w.first) else stan = if (p == null) "Nie udało się ustalić położenia." else "W pobliżu nie ma miasta z rozkładami." } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(0.dp, if (bok) 0.dp else 16.dp, 0.dp, 28.dp)) {
        if (!bok) item { Tytul("Wybierz miasto", Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
        item { Row(Modifier.fillMaxWidth().dotyk(enabled = stan != "") { znajdz() }.semantics { liveRegion = LiveRegionMode.Polite }.heightIn(min = 54.dp).padding(16.dp, 8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { if (stan == "") Kolko(22.dp) else Ikona(if (stan == null) "namierz" else "uwaga", 22.dp); T(stan?.ifEmpty { "Trwa ustalanie położenia…" } ?: "Miasto według położenia", Modifier.weight(1f), 16.sp) }; Kreska() }
        if (bok && s.miastoStale == null) item { val zg = zgodaNaPolozenie { }; Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp)) { T("Położenie w innym mieście", Modifier.padding(bottom = 8.dp), 15.5.sp, FontWeight.Medium); Wybor(InneMiasto.WYBOR, s.miastoAuto) { s.miastoAuto = it; if (it != InneMiasto.NIE) zg() } } }
        KRAJE.forEach { (n, l) -> item(n) { T(slowo(n), Modifier.padding(start = 16.dp, top = 20.dp, bottom = 6.dp), 15.5.sp, FontWeight.Medium) }; items(l, { it }) { x -> WierszWyboru(Cities.name(x), x == s.kod) { s.inneMiasto.wybrano(); s.wybierz(x) }; Kreska() } }
    } }
suspend fun <V> kotlinx.coroutines.flow.Flow<V>.collectUntil(f: (V) -> Boolean) { try { collect { if (f(it)) throw Koniec() } } catch (e: Koniec) { } }
private class Koniec : kotlinx.coroutines.CancellationException()

/** obszary danych według krajów: Trójmiasto i okolice to jeden obszar */
internal val OBSZARY: List<Pair<String, String>> = KRAJE.flatMap { (n, l) -> l.map { areaOfCity(it) to n } }.distinctBy { it.first }

/** Okno aktualizacji aplikacji: wynik sprawdzenia, postęp pobierania, instalacja. */
@Composable
fun OknoAktualizacji(s: Stan) { val a = s.aktualizator; val x = a.s; if (x is Aktualizator.S.Nic) return; val c = LocalContext.current; val k = Zi.k; val zamknij = { a.s = Aktualizator.S.Nic }
    @Composable fun przyciski(vararg p: @Composable () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp, Alignment.End)) { p.forEach { it() } }
    @Composable fun trwa(t: String, il: Float?, op: String?) = Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) { Kolko(38.dp); Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { T(t, w = FontWeight.Medium); if (il != null) Box(Modifier.fillMaxWidth().height(6.dp).background(k.line)) { Spacer(Modifier.fillMaxWidth(il.coerceIn(0f, 1f)).fillMaxHeight().background(k.fg)) }; if (op != null) T(op) } }
    Okno({ if (!a.zajety) (x as? Aktualizator.S.Jest)?.let { a.pozniej(it.w) } ?: zamknij() }, !a.zajety) { when (x) {
        is Aktualizator.S.Sprawdzam -> trwa("Trwa sprawdzanie aktualizacji…", null, null)
        is Aktualizator.S.Aktualna -> { T("Aplikacja jest aktualna", size = 17.sp, w = FontWeight.Bold); Dana("Wersja", BuildConfig.VERSION_NAME); przyciski({ PrzyciskT("Zamknij", onClick = zamknij) }) }
        is Aktualizator.S.Jest -> { T("Nowa wersja aplikacji", size = 17.sp, w = FontWeight.Bold); Column { Dana("Zainstalowana wersja", BuildConfig.VERSION_NAME); Kreska(); Dana("Nowa wersja", x.w.nazwa); if (x.w.rozmiar > 0) { Kreska(); Dana("Do pobrania", mb(x.w.rozmiar)) } }; przyciski({ PrzyciskT("Później", glowny = false) { a.pozniej(x.w) } }, { PrzyciskT("Aktualizuj") { a.aktualizuj(x.w) } }) }
        is Aktualizator.S.Zgoda -> { T("Potrzebna zgoda systemu", size = 17.sp, w = FontWeight.Bold); T("Android musi pozwolić aplikacji ZbiorkomInfo na instalowanie aktualizacji. W ustawieniach włącz „Zezwalaj z tego źródła” i wróć tutaj."); przyciski({ PrzyciskT("Anuluj", glowny = false, onClick = zamknij) }, { PrzyciskT("Otwórz ustawienia") { runCatching { c.startActivity(a.ustawieniaZgody()) } } }) }
        is Aktualizator.S.Pobieram -> { trwa("Trwa pobieranie wersji ${x.w.nazwa}…", if (x.z > 0) x.ile.toFloat() / x.z else 0f, "${mb(x.ile)} z ${mb(x.z)}"); przyciski({ PrzyciskT("Anuluj", glowny = false) { a.przerwij() } }) }
        is Aktualizator.S.Instaluje -> { trwa("Trwa instalowanie wersji ${x.w.nazwa}…", null, "Po zakończeniu aplikacja się zamknie. Otwórz ją ponownie."); if (a.mozna) przyciski({ PrzyciskT("Anuluj", glowny = false) { a.anulujInstalacje() } }) }
        is Aktualizator.S.Blad -> { T("Aktualizacja się nie udała", size = 17.sp, w = FontWeight.Bold); T(x.t); x.kod?.let { T("Odpowiedź systemu: $it") }; if (x.reczna && x.w != null) PrzyciskT("Pobierz plik w przeglądarce", Modifier.fillMaxWidth(), glowny = false) { runCatching { c.startActivity(a.wPrzegladarce(x.w)) } }; przyciski({ PrzyciskT("Zamknij", glowny = false, onClick = zamknij) }, { PrzyciskT("Spróbuj ponownie") { x.w?.let { a.s = Aktualizator.S.Jest(it); a.aktualizuj(it) } ?: a.sprawdz() } }) }
        else -> {} } } }
internal fun mb(b: Long) = (if (b < 10485760) "%.1f MB" else "%.0f MB").format(java.util.Locale("pl"), b / 1048576.0)

@Composable
fun Aktualnosci(s: Stan, m: Miasto) { val l = Alerts.news(s.alerty, m.kod); val k = Zi.k
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { Tytul("Aktualności") }
        if (l.isEmpty()) item { if (s.alertyBrak) Wczytywanie() else Pusto("Brak aktualności", "Przewoźnik nie opublikował teraz żadnych aktualności.") }
        items(l) { a -> var open by androidx.compose.runtime.saveable.rememberSaveable(a.key) { mutableStateOf(false) }; val uri = androidx.compose.ui.platform.LocalUriHandler.current; val rs = a.lines.mapNotNull { m.poNumerze(it) }
            Column(Modifier.fillMaxWidth().rog().ramka(k.line).dotyk { open = !open }.padding(16.dp, 14.dp), Arrangement.spacedBy(9.dp)) {
                val strona: @Composable () -> Unit = { if (a.url.startsWith("http")) Przycisk("okno", "Szczegóły na stronie przewoźnika", size = 32.dp, ic = 17.dp) { runCatching { uri.openUri(a.url) } } }
                val tyt: @Composable (Modifier) -> Unit = { mo -> val (t, i) = zeZnakami(if (rs.isEmpty()) a.title else Alerts.title(a), m, a.lines, true); T(t, mo, 16.sp, inline = i, lh = 1.5f) }
                if (rs.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { tyt(Modifier.weight(1f)); strona() }
                else { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { FlowRow(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Arrangement.spacedBy(6.dp)) { rs.forEach { r -> Znak(r, m.pal, 28.dp) { s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) } } }; strona() }; tyt(Modifier) }
                if (open) Alerts.paragraphs(a).forEach { (p, h) -> zeZnakami(p, m, a.lines, h).let { (t, i) -> T(t, size = 14.8.sp, inline = i, lh = 1.5f) } } } } } }

package io.github.plazel.zbiorkominfo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Wyszukiwarka linii i przystanków: lupa na środku paska sekcji otwiera pole nad klawiaturą, a wyniki rosną od niego w górę. */
class Szukanie { var otwarte by mutableStateOf(false); private set; var q by mutableStateOf(TextFieldValue(""))
    fun otworz() { q = TextFieldValue(""); otwarte = true }; fun zamknij() { otwarte = false } }

/** Ostatnio wyszukiwane – linie i przystanki wybrane z wyników, osobno dla każdego miasta i tylko w tym telefonie. */
class Ostatnie(private val p: android.content.SharedPreferences) { private var nr by mutableIntStateOf(0)
    data class Wpis(val linia: String?, val stop: String? = null, val slupek: String? = null, val miasto: String? = null)
    private fun klucz(m: String) = "szukane_$m"
    fun lista(m: String): List<Wpis> { nr; return p.getString(klucz(m), null)?.split('\n').orEmpty().mapNotNull { w -> val q = w.split('\t'); if (q.size < 4) null else Wpis(q[0].ifEmpty { null }, q[1].ifEmpty { null }, q[2].ifEmpty { null }, q[3].ifEmpty { null }) } }
    private fun zapisz(m: String, l: List<Wpis>) { p.edit().putString(klucz(m), l.joinToString("\n") { listOf(it.linia, it.stop, it.slupek, it.miasto).joinToString("\t") { x -> x.orEmpty() } }).apply(); nr++ }
    fun dodaj(m: String, w: Wpis) = zapisz(m, (listOf(w) + (lista(m) - w)).take(10))
    fun usun(m: String, w: Wpis) = zapisz(m, lista(m) - w) }

/** Sekcje, w których wyszukiwarka działa; w pozostałych przycisk jest wyszarzony. Same przystanki – w Odjazdach i w mSIP. */
private val SZUKANE = setOf(Sekcja.HOME, Sekcja.ROZKLADY, Sekcja.MAPA, Sekcja.ODJAZDY, Sekcja.MSIP); private val TYLKO_PRZYSTANKI = setOf(Sekcja.ODJAZDY, Sekcja.MSIP)
val Stan.mozeSzukac: Boolean get() = miasto != null && nav.okno == null && nav.sekcja in SZUKANE

/** Lupa na pasku: taka sama pozycja jak sekcje, w kolorze akcentu; wyszarzona tam, gdzie wyszukiwarka nie działa. Nie jest sekcją – przeciąganie po pasku jej nie włącza. */
@Composable
fun PrzyciskSzukania(s: Stan, m: Modifier = Modifier, bok: Boolean = false, podpis: Podpis = Podpis(false, 11.2f)) = Lupa(s.mozeSzukac, m, bok, podpis) { s.szukanie.otworz() }
/** sam wygląd (także w podglądzie układu paska – bez [f]) */
@Composable
fun Lupa(on: Boolean, m: Modifier = Modifier, bok: Boolean = false, podpis: Podpis = Podpis(false, 11.2f), f: (() -> Unit)? = null) = PozycjaPaska("szukaj", "Szukaj", false, if (on) m else m.semantics(mergeDescendants = true) { role = Role.Button; disabled() }, bok, podpis = podpis, tlo = false, barwa = if (on) Zi.k.accent else Zi.k.railFg.copy(alpha = .4f), f = f.takeIf { on })

/** Pole wyszukiwarki z wynikami nad treścią ekranu. */
@Composable
fun OknoSzukania(s: Stan, bok: Boolean) { val sz = s.szukanie; val m = s.miasto; val x = remember { Animatable(0f) }; val fm = LocalFocusManager.current; val kl = LocalSoftwareKeyboardController.current; LaunchedEffect(sz.otwarte) { if (!sz.otwarte) { fm.clearFocus(); kl?.hide() }; x.animateTo(if (sz.otwarte) 1f else 0f, tween(if (sz.otwarte) 190 else 120)) }
    val widac by remember { derivedStateOf { x.value > 0f } }; if (!sz.otwarte && !widac || m == null) return
    val k = Zi.k; val fr = remember { FocusRequester() }; val ime = WindowInsets.isImeVisible; var byla by remember { mutableStateOf(false) }; val tylko = s.nav.sekcja in TYLKO_PRZYSTANKI
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    // cofnięcie chowa najpierw klawiaturę; gdy nic nie wpisano – razem z nią całe okno
    LaunchedEffect(ime) { if (ime) byla = true else if (byla) { byla = false; if (sz.q.text.isBlank()) sz.zamknij() } }; BackHandler(sz.otwarte) { sz.zamknij() }
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = .42f * x.value) }.pointerInput(Unit) { detectTapGestures { sz.zamknij() } }.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime)).padding(top = 12.dp), Alignment.BottomCenter) {
        Column(Modifier.graphicsLayer { translationY = (1f - x.value) * 48.dp.toPx(); alpha = x.value }.padding(start = if (bok) 92.dp else 0.dp).widthIn(max = 640.dp).fillMaxWidth().arkusz().pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = "Wyszukiwarka" }) {
            if (sz.q.text.isNotBlank()) Znalezione(s, m, sz.q.text, tylko, Modifier.weight(1f, fill = false)) else Szukane(s, m, tylko, Modifier.weight(1f, fill = false))
            Pole(sz.q, { sz.q = it }, if (tylko) "Wyszukaj przystanek" else "Wyszukaj linię lub przystanek", Modifier.padding(12.dp), fr, { Ikona("szukaj", 18.dp, k.muted) }) } } }

private fun otworzZnalezione(s: Stan, m: Miasto, h: Hit) { s.szukanie.zamknij(); val r = h.route; s.ostatnie.dodaj(m.kod, if (r != null) Ostatnie.Wpis(r.id) else Ostatnie.Wpis(null, h.stop, h.pole, h.town))
    if (r != null) { if (s.nav.sekcja == Sekcja.MAPA) s.mapaLinii(listOf(r.id)) else s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) } else { val p = StopSel(h.stop!!, m.kod, listOfNotNull(h.pole), h.town); when (s.nav.sekcja) { Sekcja.ODJAZDY -> { s.wybranyDoOdjazdow = p.copy(poles = emptyList()); s.nav.okno = null }; Sekcja.MSIP -> { s.jazda.koniec(); s.msipPrzystanek = p.copy(poles = emptyList()); s.nav.okno = null }; Sekcja.MAPA -> s.mapaPrzystanku(p); else -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(p)) } } }

@Composable
private fun WierszZnaleziony(h: Hit, m: Miasto, pas: Boolean, usun: (() -> Unit)? = null, wybierz: () -> Unit) { val k = Zi.k; val r = h.route
    Row(Modifier.fillMaxWidth().background(if (pas) k.stripe else k.bg).dotyk(onClick = wybierz).heightIn(min = 50.dp).padding(start = 16.dp, end = if (usun != null) 6.dp else 16.dp, top = 7.dp, bottom = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        if (r != null) { Znak(r, m.pal, 32.dp); T(r.ends.joinToString(" – "), Modifier.weight(1f), max = 2) } else { Box(Modifier.width(32.dp), Alignment.Center) { Ikona("slupek", 18.dp, k.muted) }; T(h.stop!! + (h.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f)); h.pole?.let { Slupek(it) } }
        if (usun != null) Przycisk("zamknij", "Usuń z ostatnio wyszukiwanych", size = 40.dp, ic = 13.dp, color = k.muted, onClick = usun) } }

/** Pole jeszcze puste: ostatnio wyszukiwane, najnowsze tuż nad polem. */
@Composable
private fun Szukane(s: Stan, m: Miasto, tylko: Boolean, modifier: Modifier) { val l = s.ostatnie.lista(m.kod).mapNotNull { w -> val r = w.linia?.let { m.ix.byId[it] }; if (r != null && !tylko) w to Hit(r, null, null, null, 0.0) else if (w.stop != null && w.stop in m.bo.stopNames) w to Hit(null, w.stop, w.slupek.takeIf { !tylko }, w.miasto, 0.0) else null }.distinctBy { it.second.let { h -> listOf(h.route?.id, h.stop, h.pole, h.town) } }; if (l.isEmpty()) return
    LazyColumn(modifier.fillMaxWidth(), reverseLayout = true) { itemsIndexed(l, key = { _, x -> x.first.toString() }) { i, (w, h) -> WierszZnaleziony(h, m, i % 2 == 0, { s.ostatnie.usun(m.kod, w) }) { otworzZnalezione(s, m, h) } }
        item { Podtytul("Ostatnio wyszukiwane", Modifier.padding(16.dp, 14.dp, 16.dp, 6.dp)) } } }

/** Wyniki: najtrafniejszy tuż nad polem. */
@Composable
private fun Znalezione(s: Stan, m: Miasto, q: String, tylko: Boolean, modifier: Modifier) { val k = Zi.k; val l by produceState<List<Hit>?>(null, q, m) { value = withContext(Dispatchers.Default) { m.search.find(q, tylko) } }; val razem = remember(q, m, tylko) { if (tylko) null else m.laczenia.zTekstu(q) }; val st = rememberLazyListState(); LaunchedEffect(l) { st.scrollToItem(0) }
    val wybierz = { h: Hit -> otworzZnalezione(s, m, h) }
    LazyColumn(modifier.fillMaxWidth(), st, contentPadding = PaddingValues(top = 6.dp), reverseLayout = true) {
        if (razem != null) item { Row(Modifier.fillMaxWidth().dotyk("Łączenie linii " + razem.joinToString(" + ") { it.n }) { s.szukanie.zamknij(); val ids = razem.map { it.id }; if (s.nav.sekcja == Sekcja.MAPA) s.mapaLinii(ids) else s.nav.idzW(Sekcja.ROZKLADY, Ekran.Lacznie(ids)) }.heightIn(min = 50.dp).padding(16.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { ZnakiLaczenia(razem, m, 32.dp) } }
        itemsIndexed(l.orEmpty()) { i, h ->
            WierszZnaleziony(h, m, i % 2 == 0) { wybierz(h) } }
        if (l?.isEmpty() == true && razem == null) item { T("Brak wyników", Modifier.padding(16.dp, 14.dp), color = k.muted) } } }

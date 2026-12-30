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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Wyszukiwarka linii i przystanków: okrągły przycisk na środku paska sekcji otwiera pole nad klawiaturą, a wyniki rosną od niego w górę. */
class Szukanie { var otwarte by mutableStateOf(false); private set; var q by mutableStateOf(TextFieldValue(""))
    fun otworz() { q = TextFieldValue(""); otwarte = true }; fun zamknij() { otwarte = false } }

/** Sekcje, w których wyszukiwarka działa; w pozostałych przycisk jest wyszarzony. Same przystanki – w Odjazdach i w mSIP. */
private val SZUKANE = setOf(Sekcja.HOME, Sekcja.ROZKLADY, Sekcja.MAPA, Sekcja.ODJAZDY, Sekcja.MSIP); private val TYLKO_PRZYSTANKI = setOf(Sekcja.ODJAZDY, Sekcja.MSIP)
val Stan.mozeSzukac: Boolean get() = miasto != null && nav.okno == null && nav.sekcja in SZUKANE

/** Okrągła lupa na pasku sekcji. */
@Composable
fun PrzyciskSzukania(s: Stan, m: Modifier = Modifier) { val on = s.mozeSzukac
    Lupa(on, m, Modifier.dotyk("Wyszukaj", enabled = on, tlo = Color.Black.copy(alpha = .14f)) { s.szukanie.otworz() }) }
/** sam znak: jasne koło z lupą, wyszarzone tam, gdzie wyszukiwarka nie działa */
@Composable
fun Lupa(on: Boolean, m: Modifier = Modifier, dotyk: Modifier = Modifier) { val k = Zi.k; Box(m.size(46.dp).clip(CircleShape).background(if (on) Color.White else k.railOn).then(dotyk), Alignment.Center) { Ikona("szukaj", 22.dp, if (on) k.rail else k.railFg.copy(alpha = .4f), bg = Color.Transparent) } }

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
            if (sz.q.text.isNotBlank()) Znalezione(s, m, sz.q.text, tylko, Modifier.weight(1f, fill = false))
            Pole(sz.q, { sz.q = it }, if (tylko) "Wyszukaj przystanek" else "Wyszukaj linię lub przystanek", Modifier.padding(12.dp), fr, { Ikona("szukaj", 18.dp, k.muted) }) } } }

/** Wyniki: najtrafniejszy tuż nad polem. */
@Composable
private fun Znalezione(s: Stan, m: Miasto, q: String, tylko: Boolean, modifier: Modifier) { val k = Zi.k; val l by produceState<List<Hit>?>(null, q, m) { value = withContext(Dispatchers.Default) { m.search.find(q, tylko) } }; val st = rememberLazyListState(); LaunchedEffect(l) { st.scrollToItem(0) }
    val wybierz = { h: Hit -> s.szukanie.zamknij(); val r = h.route; if (r != null) { if (s.nav.sekcja == Sekcja.MAPA) s.mapaLinii(listOf(r.id)) else s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) } else { val p = StopSel(h.stop!!, m.kod, listOfNotNull(h.pole), h.town); when (s.nav.sekcja) { Sekcja.ODJAZDY -> { s.wybranyDoOdjazdow = p.copy(poles = emptyList()); s.nav.okno = null }; Sekcja.MSIP -> { s.jazda.koniec(); s.msipPrzystanek = p.copy(poles = emptyList()); s.nav.okno = null }; Sekcja.MAPA -> s.mapaPrzystanku(p); else -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(p)) } } }
    LazyColumn(modifier.fillMaxWidth(), st, contentPadding = PaddingValues(top = 6.dp), reverseLayout = true) { itemsIndexed(l.orEmpty()) { i, h -> val r = h.route
            Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) k.stripe else k.bg).dotyk { wybierz(h) }.heightIn(min = 50.dp).padding(16.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (r != null) { Znak(r, m.pal, 32.dp); T(r.ends.joinToString(" – "), Modifier.weight(1f), max = 2) } else { Box(Modifier.width(32.dp), Alignment.Center) { Ikona("slupek", 18.dp, k.muted) }; T(h.stop!! + (h.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f)); h.pole?.let { Slupek(it) } } } }
        if (l?.isEmpty() == true) item { T("Brak wyników", Modifier.padding(16.dp, 14.dp), color = k.muted) } } }

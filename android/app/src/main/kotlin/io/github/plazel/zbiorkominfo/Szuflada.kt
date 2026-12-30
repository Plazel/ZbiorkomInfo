package io.github.plazel.zbiorkominfo

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Szuflada z lewej: logo i wyszukiwarka. Pozostałe funkcje – w oknie „Więcej” (Wiecej.kt) i w ustawieniach. [x] – ile jest wysunięta (0–1); czytane tylko przy rysowaniu, więc gest nie przelicza ekranu. */
class Szuflada { val x = Animatable(0f); var otwarta by mutableStateOf(false); var q by mutableStateOf(TextFieldValue(""))
    fun szukaj() { q = TextFieldValue(""); otwarta = true }; fun zamknij() { otwarta = false } }

/** Treść z szufladą. Wysuwa ją przeciągnięcie w prawo z dowolnego miejsca albo uchwyt przy lewej krawędzi (na mapie, którą też się przeciąga); chowa przeciągnięcie w lewo, dotknięcie obok i cofnięcie. */
@Composable
fun ZSzuflada(s: Stan, tresc: @Composable () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) { val sz = s.szuflada; val k = Zi.k; val z = rememberCoroutineScope(); val w = with(LocalDensity.current) { minOf(320.dp, maxWidth - 52.dp).toPx() }; val fm = LocalFocusManager.current; val pasek = maxWidth >= 640.dp
    val ruch = spring<Float>(stiffness = 700f); LaunchedEffect(sz.otwarta) { sz.x.animateTo(if (sz.otwarta) 1f else 0f, ruch); if (!sz.otwarta) { fm.clearFocus(); sz.q = TextFieldValue("") } }
    // położenie palca liczone od razu, a nie z animacji – ta przy szybkim ruchu jest o krok za palcem i po puszczeniu wybór byłby zły
    val palec = remember { floatArrayOf(0f) }; val ust = s.nav.okno is Ekran.Ustawienia   // w ustawieniach szuflady nie ma, ale ruch w bok dalej przejmujemy – inaczej byłby dotknięciem wiersza
    val stan = rememberDraggableState { d -> if (ust) return@rememberDraggableState; palec[0] = (palec[0] + d / w).coerceIn(0f, 1f); val x = palec[0]; z.launch { sz.x.snapTo(x) } }
    val gest = Modifier.draggable(stan, Orientation.Horizontal, enabled = s.kod != null, onDragStarted = { palec[0] = sz.x.value }, onDragStopped = { v -> if (ust) return@draggable; val o = if (Math.abs(v) > 500) v > 0 else palec[0] > .5f; if (o != sz.otwarta) sz.otwarta = o else z.launch { sz.x.animateTo(if (o) 1f else 0f, ruch, v / w) } })
    val widac by remember { derivedStateOf { sz.x.value > 0f } }
    Box(Modifier.fillMaxSize().then(gest)) { tresc()
        if (s.kod != null && !ust) Box(Modifier.align(Alignment.CenterStart).size(18.dp, 150.dp).systemGestureExclusion().dotyk("Otwórz wyszukiwarkę", tlo = Color.Transparent) { sz.otwarta = true }.drawBehind { val b = 4.dp.toPx(); val h = 46.dp.toPx(); drawRect(if (pasek) Color.White.copy(alpha = .55f) else k.muted.copy(alpha = .6f), Offset(0f, (size.height - h) / 2), Size(b, h)); })
        if (widac) { Spacer(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black, alpha = .38f * sz.x.value) }.pointerInput(Unit) { detectTapGestures { sz.zamknij() } })
            PredictiveBackHandler(sz.otwarta) { p -> try { p.collect { sz.x.snapTo(1f - it.progress * .25f) }; if (sz.q.text.isNotEmpty()) { sz.q = TextFieldValue(""); sz.x.animateTo(1f, ruch) } else sz.zamknij() } catch (e: CancellationException) { z.launch { sz.x.animateTo(1f, ruch) }; throw e } }
            Box(Modifier.offset { IntOffset(((sz.x.value - 1f) * w).toInt(), 0) }.width(with(LocalDensity.current) { w.toDp() }).fillMaxHeight().background(k.bg).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = "Wyszukiwarka" }.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).union(WindowInsets.ime).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))) { WnetrzeSzuflady(s) } } } }

@Composable
private fun WnetrzeSzuflady(s: Stan) { val k = Zi.k; val sz = s.szuflada; val m = s.miasto; val fr = remember { FocusRequester() }; val tylko = s.nav.sekcja == Sekcja.ODJAZDY || s.nav.sekcja == Sekcja.MSIP
    LaunchedEffect(sz.otwarta) { if (sz.otwarta) runCatching { fr.requestFocus() } }
    Column(Modifier.fillMaxSize()) { Row(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Logo(24f); T("ZbiorkomInfo", Modifier.weight(1f), 18.sp, FontWeight.Medium) }
        if (m != null) { Pole(sz.q, { sz.q = it }, if (tylko) "Wyszukaj przystanek" else "Wyszukaj linię lub przystanek", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp), fr, { Ikona("szukaj", 18.dp, k.muted) }); if (sz.q.text.isNotBlank()) Znalezione(s, m, sz.q.text, tylko) } } }

/** Wyniki wyszukiwarki linii i przystanków. */
@Composable
private fun Znalezione(s: Stan, m: Miasto, q: String, tylko: Boolean) { val k = Zi.k; val l by produceState<List<Hit>?>(null, q, m) { value = withContext(Dispatchers.Default) { m.search.find(q, tylko) } }
    val wybierz = { h: Hit -> s.szuflada.zamknij(); val r = h.route; if (r != null) { if (s.nav.sekcja == Sekcja.MAPA) s.mapaLinii(listOf(r.id)) else s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(r.id)) } else { val st = StopSel(h.stop!!, m.kod, listOfNotNull(h.pole), h.town); when (s.nav.sekcja) { Sekcja.ODJAZDY -> { s.wybranyDoOdjazdow = st.copy(poles = emptyList()); s.nav.okno = null }; Sekcja.MSIP -> { s.jazda.koniec(); s.msipPrzystanek = st.copy(poles = emptyList()); s.nav.okno = null }; Sekcja.MAPA -> s.mapaPrzystanku(st); else -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(st)) } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) { itemsIndexed(l.orEmpty()) { i, h -> val r = h.route
            Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) k.stripe else k.bg).dotyk { wybierz(h) }.heightIn(min = 48.dp).padding(16.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (r != null) { Znak(r, m.pal, 32.dp); T(r.ends.joinToString(" – "), Modifier.weight(1f), max = 2) } else { Box(Modifier.width(32.dp), Alignment.Center) { Ikona("slupek", 18.dp, k.muted) }; T(h.stop!! + (h.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f)); h.pole?.let { Slupek(it) } } } }
        if (l?.isEmpty() == true) item { T("Brak wyników", Modifier.padding(16.dp), color = k.muted) } } }

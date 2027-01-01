package io.github.plazel.zbiorkominfo

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/** Układ sekcji wybrany przez użytkownika: na dolnym pasku (najwyżej [MAX]), w panelu „Więcej” i ukryte – w kolejności. */
class UkladPaska(val pasek: List<Sekcja>, val wiecej: List<Sekcja>, val ukryte: List<Sekcja>) {
    val grupy get() = listOf(pasek, wiecej, ukryte)
    fun zapis() = grupy.joinToString("|") { g -> g.joinToString(",") { it.name } }
    fun tylko(f: (Sekcja) -> Boolean) = UkladPaska(pasek.filter(f), wiecej.filter(f), ukryte.filter(f))
    /** zmiana widocznego układu; sekcje teraz niedostępne (wyłączone, bez konta) zostają w swoich grupach */
    fun zmieniony(n: UkladPaska): UkladPaska { val w = n.grupy.flatten().toSet(); val r = grupy.map { g -> g.filter { it !in w } }; return UkladPaska(n.pasek + r[0], n.wiecej + r[1], n.ukryte + r[2]).wGranicach() }
    /** nadmiar z paska przechodzi na początek okna „Więcej” */
    fun wGranicach() = if (pasek.size <= MAX) this else UkladPaska(pasek.take(MAX), pasek.drop(MAX) + wiecej, ukryte)
    companion object { /** z lupą i „Więcej” – pięć elementów */ const val MAX = 3
        val DOMYSLNY = UkladPaska(Sekcja.entries.filter { it.pasek }, Sekcja.entries.filter { !it.pasek }, emptyList()).wGranicach()
        /** kierowca ma mKomputer na początku paska */ private val KIEROWCY = UkladPaska(listOf(Sekcja.MKOMPUTER) + DOMYSLNY.pasek, DOMYSLNY.wiecej - Sekcja.MKOMPUTER, emptyList()).wGranicach()
        fun domyslny(kierowca: Boolean) = if (kierowca) KIEROWCY else DOMYSLNY
        /** zapisany układ; sekcje, których w nim nie ma (nowe w tej wersji), na końcu okna „Więcej” */
        fun z(t: String, kierowca: Boolean = false): UkladPaska { if (t.isEmpty()) return domyslny(kierowca); if (kierowca && Sekcja.MKOMPUTER.name !in t) return z(Sekcja.MKOMPUTER.name + (if (t.startsWith("|")) "" else ",") + t); val byly = HashSet<Sekcja>(); val g = t.split('|').map { x -> x.split(',').mapNotNull { n -> Sekcja.entries.firstOrNull { it.name == n && byly.add(it) } } }; return UkladPaska(g.getOrElse(0) { emptyList() }, g.getOrElse(1) { emptyList() } + Sekcja.entries.filter { it !in byly }.filter { x -> g.getOrElse(2) { emptyList() }.none { it == x } }, g.getOrElse(2) { emptyList() }).wGranicach() } } }

/** Jeden przycisk paska: ikona i podpis; taki sam na dolnym pasku, na pasku z boku i w oknie „Więcej”. */
@Composable
fun PozycjaPaska(ikona: String, tytul: String, on: Boolean, m: Modifier, bok: Boolean = false, kropka: Boolean = false, podpis: Podpis = Podpis(false, 11.2f), /** podświetlenie rysuje sam pasek */ tlo: Boolean = true, /** stały kolor ikony i podpisu (lupa) */ barwa: Color? = null, f: (() -> Unit)?) { val k = Zi.k; /* nazwa z dwóch wyrazów – w dwóch wierszach, także po przetłumaczeniu */ val wiersze = if (' ' in tr(tytul)) 2 else 1; val dwa = wiersze > 1 && !bok; val kolor by animateColorAsState(barwa ?: if (on) Color.White else k.railFg, tween(160), label = "przycisk")
    Column(m.rog(12.dp).drawBehind { if (on && tlo) zaznaczenie(k, 0f, size.width, bok) }.then(if (f != null) Modifier.dotyk(tlo = Color.White.copy(alpha = .12f)) { f() }.semantics { selected = on } else Modifier).padding(1.dp, if (bok) 13.dp else if (wiersze > 1) 3.dp else 8.dp, 1.dp, if (bok) 13.dp else if (wiersze > 1) POD_KRESKE else 8.dp), Arrangement.spacedBy(if (dwa) 1.dp else 3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Box { Ikona(ikona, 21.dp, kolor, bg = k.rail); if (kropka) Spacer(Modifier.align(Alignment.TopEnd).offset(4.dp, (-2).dp).size(6.dp).background(k.accent, CircleShape)) }; T(tytul, if (dwa) Modifier.wrapContentHeight(unbounded = true) else Modifier, size = podpis.sp.sp, w = FontWeight.Medium, waski = podpis.waski, color = kolor, max = if (bok) 2 else wiersze, soft = bok || wiersze > 1, align = TextAlign.Center, lh = if (dwa) LH2 else 1.2f, zwarte = dwa) } }
/** dwuwierszowy podpis kończy się nad kolorową kreską zaznaczenia (3 dp, 2,5 dp od dołu); wysokość dwóch wierszy razem z odstępem pod nimi musi się zmieścić w [PASEK] */ private val POD_KRESKE = 7.dp; private const val LH2 = 1.05f

private fun DrawScope.zaznaczenie(k: Kolory, x: Float, w: Float, bok: Boolean = false) { val z = 2.5.dp.toPx(); val g = 3.dp.toPx(); drawRoundRect(k.railOn, Offset(x + z, z), Size(w - 2 * z, size.height - 2 * z), CornerRadius(10.dp.toPx())); val o = CornerRadius(g); if (bok) drawRoundRect(k.accent, Offset(x + z, size.height * .3f), Size(g, size.height * .4f), o) else drawRoundRect(k.accent, Offset(x + w * .3f, size.height - z - g), Size(w * .4f, g), o) }

/** krój podpisów na pasku: jeden dla wszystkich przycisków, dobrany do najdłuższego wyrazu */
class Podpis(val waski: Boolean, val sp: Float)
@Composable
fun podpisDla(l: List<String>, szer: Dp, najw: Float = 12f): Podpis { val tm = rememberTextMeasurer(); val g = LocalDensity.current; val px = with(g) { (szer - 3.dp).toPx() }
    val napisy = l.map(::tr); return remember(napisy, px, g, najw) { val w = napisy.flatMap { it.split(' ') }; fun miesci(p: Podpis) = w.all { tm.measure(it, TextStyle(fontSize = p.sp.sp, fontWeight = FontWeight.Medium, fontFamily = if (p.waski) RobotoWaski else Roboto), softWrap = false).size.width <= px } && (napisy.none { ' ' in it } || with(g) { p.sp.sp.toPx() * 2 * LH2 <= 25.5.dp.toPx() }) // (przy dużej czcionce telefonu dwa wiersze nie mogą być wyższe niż miejsce nad kreską)
        (listOf(Podpis(false, najw), Podpis(false, 11.2f)) + (0..20).map { Podpis(true, 11.8f - it * .3f) }).let { x -> x.firstOrNull(::miesci) ?: x.last() } } }

/** środki [n] przycisków paska i szerokość jednego (piksele): lupa zawsze dokładnie na środku, przyciski po obu jej stronach tej samej szerokości */
fun srodkiPaska(n: Int, szer: Float, lupa: Float): Pair<List<Float>, Float> { val pol = (n + 1) / 2; val bok = (szer - lupa) / 2; val w = bok / pol; fun strona(x0: Float, ile: Int): List<Float> { val g = (bok - ile * w) / (ile + 1); return List(ile) { x0 + g * (it + 1) + w * (it + .5f) } }; return strona(0f, pol) + strona((szer + lupa) / 2, n - pol) to w }

/** pięć kolumn okna „Więcej” – dokładnie nad pozycjami pełnego paska, środkowa nad lupą: środki i szerokość przycisku */
fun kolumnyWiecej(szer: Dp): Pair<List<Dp>, Dp> { val (s, w) = srodkiPaska(UkladPaska.MAX + 1, szer.value, LUPA.value); val pol = s.size / 2; return (s.take(pol) + szer.value / 2 + s.drop(pol)).map { it.dp } to minOf(w, (LUPA.value + w) / 2).dp }

/** Przyciski dolnego paska z obu stron lupy. */
@Composable
private fun RzadPaska(l: List<Sekcja>, modifier: Modifier, lupa: @Composable (Podpis) -> Unit, przycisk: @Composable (Sekcja?, Modifier, Podpis) -> Unit) = BoxWithConstraints(modifier) { val x = l + null; val pol = (x.size + 1) / 2; val w = (maxWidth - LUPA) / 2 / pol; val podpis = podpisDla(l.map { it.tytul } + "Więcej" + "Szukaj", minOf(w, LUPA))
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) { val strona: @Composable RowScope.(List<Sekcja?>) -> Unit = { q -> Row(Modifier.weight(1f), Arrangement.SpaceEvenly) { q.forEach { przycisk(it, Modifier.width(w).fillMaxHeight(), podpis) } } }
        strona(x.take(pol)); Box(Modifier.width(LUPA), Alignment.Center) { lupa(podpis) }; strona(x.drop(pol)) } }
private val LUPA = 56.dp; /** wysokość dolnego paska */ val PASEK = 58.dp

/** szerokość paska z boku */ val PASEK_BOKU = 92.dp
/** wszystko, co ma być na pasku z boku, po kolei: sekcje, wiadomości i na końcu ustawienia */
fun naBoku(s: Stan): List<Funkcja> = s.uklad.tylko(s::jest).let { it.pasek + it.wiecej }.map { funkcja(s, it) } + dodatkowe(s)
/** Ile pozycji mieści się na pasku z boku o wysokości [wys] (bez miejsca na lupę i „Więcej”); pasek nigdy się nie przewija. Gdy mieszczą się wszystkie, „Więcej” nie ma. */
@Composable
fun ileNaBoku(s: Stan, wys: Dp): Int { val l = naBoku(s); val tm = rememberTextMeasurer(); val g = LocalDensity.current
    val w = (l.map { it.tytul } + "Więcej").map(::tr).let { n -> remember(n, g) { n.map { t -> with(g) { 50.dp + tm.measure(t, TextStyle(fontSize = 11.2f.sp, lineHeight = 11.2f.sp * 1.2f, fontWeight = FontWeight.Medium, fontFamily = Roboto), maxLines = 2, constraints = androidx.compose.ui.unit.Constraints(maxWidth = (PASEK_BOKU - 2.dp).roundToPx())).size.height.toDp() + .5.dp } } } }
    var wolne = wys - 76.dp; if (w.dropLast(1).fold(0.dp) { a, b -> a + b } <= wolne) return l.size; wolne -= w.last(); var n = 0; while (n < l.size && w[n] <= wolne) { wolne -= w[n]; n++ }; return n.coerceAtMost(l.size - 1) }

/** Sekcje na dole ekranu, a na szerokim ekranie z lewej. */
@Composable
fun PasekSekcji(s: Stan, bok: Boolean, /** na pasku z boku: ile pozycji się mieści, reszta jest pod „Więcej” ([ileNaBoku]) */ ile: Int = 0) { val k = Zi.k; val nav = s.nav; val u = s.uklad.tylko(s::jest); val ust = { nav.ustawienia() }; val nowa = s.aktualizator.nowa != null
    if (bok) Column(Modifier.fillMaxHeight().background(k.rail).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)).width(PASEK_BOKU)) {
        PrzyciskSzukania(s, Modifier.fillMaxWidth(), true)
        val l = naBoku(s); val reszta = l.drop(ile); (if (reszta.isEmpty()) l.dropLast(1) else l.take(ile)).forEach { p -> PozycjaPaska(p.ikona, p.tytul, p.on && !s.wiecej, Modifier.fillMaxWidth(), true, p.kropka) { s.wiecej = false; p.f() } }; Spacer(Modifier.weight(1f))
        if (reszta.isEmpty()) PozycjaPaska("ustawienia", "Ustawienia", nav.okno is Ekran.Ustawienia, Modifier.fillMaxWidth(), true, nowa, f = ust)
        else PozycjaPaska("wiecej", "Więcej", s.wiecej || reszta.any { it.on }, Modifier.fillMaxWidth(), true, reszta.any { it.kropka }) { s.wiecej = !s.wiecej } }
    else { val p = u.pasek; val c = LocalContext.current; val z = rememberCoroutineScope(); val g = LocalDensity.current; var szer by remember { mutableIntStateOf(0) }; val sr = remember(p.size, szer, g) { srodkiPaska(p.size + 1, szer.toFloat(), with(g) { LUPA.toPx() }) }
        // zaznaczenie jedzie razem z palcem, a po puszczeniu i po dotknięciu przycisku samo sunie na jego miejsce
        val akt = if (s.wiecej || nav.okno == Ekran.Wiadomosci || nav.okno == null && nav.sekcja !in p) p.size else if (nav.okno == null) p.indexOf(nav.sekcja) else -1; val x = remember { Animatable(-1f) }; var ciagnie by remember { mutableStateOf(false) }
        LaunchedEffect(akt, sr, ciagnie) { if (!ciagnie && akt >= 0 && szer > 0) { if (x.value < 0) x.snapTo(sr.first[akt]) else x.animateTo(sr.first[akt], tween(PRZESUW, easing = FastOutSlowInEasing)) } }
        val gest = remember { GestPaska() }; val prog = with(g) { 24.dp.toPx() }; val pc by rememberUpdatedState(p); val sc by rememberUpdatedState(sr.first); val ak by rememberUpdatedState(akt)
        /* ostatnia pozycja to „Więcej”: panel nad sekcją, która była otwarta; powrót palca go chowa */ val otworz = { i: Int -> gest.i = i; tik(c); s.wiecej = i == pc.size; if (i < pc.size && (pc[i] != nav.sekcja || nav.okno != null)) nav.wybierz(pc[i]) }
        val przesun = rememberDraggableState { d -> if (pc.isEmpty() || sc.size <= pc.size) return@rememberDraggableState; gest.dx += d; val poz = (gest.od + gest.dx).coerceIn(sc[0], sc[pc.size]); z.launch { x.snapTo(poz) }; val i = sc.indices.minBy { Math.abs(sc[it] - poz) }; if (i != gest.i) otworz(i) }
        RzadPaska(p, Modifier.fillMaxWidth().background(k.rail).windowInsetsPadding(WindowInsets.navigationBars).height(PASEK).onSizeChanged { szer = it.width }.drawBehind { if (akt >= 0 && x.value >= 0) zaznaczenie(k, x.value - sr.second / 2, sr.second) }
            .draggable(przesun, Orientation.Horizontal, onDragStarted = { ciagnie = true; gest.dx = 0f; gest.i = if (ak >= 0) ak else pc.size; gest.i0 = gest.i; gest.od = sc.getOrElse(gest.i) { 0f } }, onDragStopped = {
                // krótkie machnięcie, za krótkie, żeby dojechać do sąsiedniego przycisku, też przechodzi o jeden
                if (gest.i == gest.i0 && Math.abs(gest.dx) > prog) (gest.i + if (gest.dx > 0) 1 else -1).let { if (it in 0..pc.size) otworz(it) }; ciagnie = false }), { podpis -> PrzyciskSzukania(s, Modifier.fillMaxWidth().fillMaxHeight(), podpis = podpis) }) { q, m, podpis ->
            if (q != null) PozycjaPaska(q.ikona, q.tytul, akt >= 0 && p.getOrNull(akt) == q, m, podpis = podpis, tlo = false) { s.wiecej = false; nav.wybierz(q) }
            else PozycjaPaska("wiecej", "Więcej", akt == p.size, m, kropka = s.konta.nowe > 0 || nowa, podpis = podpis, tlo = false) { s.wiecej = !s.wiecej } } } }
private class GestPaska { var od = 0f; var dx = 0f; var i = 0; var i0 = 0 }
/** czas przesuwania zaznaczenia na pasku i ekranów sekcji */ const val PRZESUW = 260

private val GRUPA = 44.dp; private val WIERSZ_P = 50.dp
private sealed interface Element { val klucz: String; class Grupa(val nr: Int, val t: String) : Element { override val klucz get() = "g$nr" }; class Pozycja(val x: Sekcja) : Element { override val klucz get() = x.name } }

/** Dolny pasek po swojemu: sekcje przeciągane uchwytem między paskiem, oknem „Więcej” i ukrytymi. Na szerokim ekranie pasek jest z boku: grupy są dwie, a to, co się na nim nie mieści, samo przechodzi do „Więcej”. */
@Composable
fun UstawieniaPaska(s: Stan, bok: Boolean, naglowek: @Composable () -> Unit) { val k = Zi.k; val z = rememberCoroutineScope(); val st = rememberLazyListState(); val dr = LocalHapticFeedback.current; val u = s.uklad.tylko(s::jest); val granica = remember { u.pasek.size }
    fun lista(u: UkladPaska): List<Element> { val g = if (bok) listOf("Na pasku" to u.pasek + u.wiecej, "Ukryte" to u.ukryte) else listOf("Na pasku" to u.pasek, "W menu „Więcej”" to u.wiecej, "Ukryte" to u.ukryte); return g.flatMapIndexed { i, (t, l) -> listOf(Element.Grupa(i, t)) + l.map { Element.Pozycja(it) } } }
    fun uklad(l: List<Element>): UkladPaska { val g = Array(3) { ArrayList<Sekcja>() }; var i = 0; l.forEach { if (it is Element.Grupa) i = it.nr else g[i].add((it as Element.Pozycja).x) }; return if (bok) UkladPaska(g[0].take(granica), g[0].drop(granica), g[1]) else UkladPaska(g[0], g[1], g[2]) }
    var l by remember(s.uklad.zapis()) { mutableStateOf(lista(u)) }; var niesie by remember { mutableStateOf<String?>(null) }; val dy = remember { Animatable(0f) }; val palec = remember { floatArrayOf(0f) }; val trzyma = remember { booleanArrayOf(false) }; /** droga samego palca, bez przewijania listy */ val droga = remember { floatArrayOf(0f) }; val g = LocalDensity.current
    fun wys(e: Element) = with(g) { (if (e is Element.Grupa) GRUPA else WIERSZ_P).toPx() }
    /** pusty pasek nie ma sensu: ostatnia sekcja na nim zostaje; na pełnym pasku zostaje sekcja właśnie przeniesiona ([kl]), a schodzi z niego poprzednia */
    fun zapisz(n: List<Element>, kl: String) { val q = uklad(n).let { q -> if (bok || q.pasek.size <= UkladPaska.MAX) q else q.pasek.last { it.name != kl }.let { x -> UkladPaska(q.pasek - x, listOf(x) + q.wiecej, q.ukryte) } }; if (q.pasek.isEmpty()) l = lista(u) else { val w = s.uklad.zmieniony(q); s.ustawUklad(w); l = lista(w.tylko(s::jest)) } }
    fun zamien(a: Int, b: Int): List<Element> = l.toMutableList().apply { add(b, removeAt(a)) }
    /** Wiersze mają stałe wysokości, więc miejsce wynika z samej drogi palca – bez pytania listy o układ, który po zamianie jest jeszcze dawny. */
    fun przesun(kl: String, d: Float) { palec[0] += d; while (true) { val a = l.indexOfFirst { it.klucz == kl }; if (a < 0) return; val b = if (palec[0] > 0) a + 1 else a - 1; if (b !in 1 until l.size) break; val h = wys(l[b]); if (Math.abs(palec[0]) <= h * .6f) break
            // lista trzyma się pierwszego widocznego wiersza: gdy to on zmienia miejsce, przewinęłaby się razem z nim
            if (st.firstVisibleItemIndex - 1 in minOf(a, b)..maxOf(a, b)) st.requestScrollToItem(st.firstVisibleItemIndex, st.firstVisibleItemScrollOffset)
            l = zamien(a, b); palec[0] += if (b > a) -h else h; dr.performHapticFeedback(HapticFeedbackType.SegmentTick) }; z.launch { dy.snapTo(palec[0]) } }
    fun odloz(kl: String) { zapisz(l, kl); z.launch { dy.animateTo(0f, tween(120)); niesie = null } }
    // gest uchwytu żyje dłużej niż jeden układ (po zapisie lista jest nowa) – zawsze przez bieżące funkcje, inaczej drugie przeciągnięcie zmienia dawną listę
    val ruch by rememberUpdatedState { kl: String, d: Float -> przesun(kl, d) }; val koniec by rememberUpdatedState { kl: String -> odloz(kl) }; val teraz by rememberUpdatedState(l)
    // lista dłuższa niż ekran przewija się sama, gdy niesiony wiersz jest przy krawędzi
    if (niesie != null) LaunchedEffect(Unit) { val h = with(g) { WIERSZ_P.toPx() }; while (true) { withFrameNanos { }; val kl = niesie ?: break; val w = st.layoutInfo; if (w.visibleItemsInfo.any { v -> teraz.getOrNull(v.index - 1)?.let { it.klucz != v.key } == true }) continue; val ja = w.visibleItemsInfo.firstOrNull { it.key == kl } ?: continue
        val y = ja.offset + palec[0]; val v = when { droga[0] < -h / 2 && y < w.viewportStartOffset + h / 2 -> -h / 9; droga[0] > h / 2 && y + h > w.viewportEndOffset - h / 2 -> h / 9; else -> 0f }; if (v != 0f && trzyma[0]) { val o = st.dispatchRawDelta(v); if (o != 0f) ruch(kl, o) } } }
    LazyColumn(Modifier.fillMaxSize().semantics { contentDescription = "Układ paska" }, st, PaddingValues(bottom = 28.dp)) { item("naglowek") { Column { naglowek(); if (!bok) { val p = uklad(l).pasek.take(UkladPaska.MAX); RzadPaska(p, Modifier.padding(16.dp, 4.dp, 16.dp, 6.dp).fillMaxWidth().height(58.dp).rog().background(k.rail), { q -> Lupa(true, Modifier.fillMaxWidth().fillMaxHeight(), podpis = q) }) { x, m, podpis -> PozycjaPaska(x?.ikona ?: "wiecej", x?.tytul ?: "Więcej", x == p.firstOrNull(), m, podpis = podpis, f = null) } } } }
        items(l, { it.klucz }) { e -> val ten = niesie == e.klucz
            if (e is Element.Grupa) Column((if (niesie != null) Modifier.animateItem() else Modifier).widthIn(max = 640.dp).padding(horizontal = 16.dp).fillMaxWidth().height(GRUPA), Arrangement.Bottom) { T(e.t, Modifier.semantics { heading() }.padding(bottom = 7.dp), 15.5.sp, FontWeight.Medium); Kreska() }
            else { val x = (e as Element.Pozycja).x; val i = l.indexOf(e); Row((if (ten) Modifier.zIndex(1f).graphicsLayer { translationY = dy.value } else Modifier.animateItem()).widthIn(max = 640.dp).padding(horizontal = 16.dp).fillMaxWidth().height(WIERSZ_P).background(if (ten) k.panel else k.bg).semantics(true) { customActions = listOfNotNull(if (i > 1) CustomAccessibilityAction(tr("Przenieś wyżej")) { zapisz(zamien(i, i - 1), x.name); true } else null, if (i < l.size - 1) CustomAccessibilityAction(tr("Przenieś niżej")) { zapisz(zamien(i, i + 1), x.name); true } else null) }.padding(start = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Ikona(x.ikona, 22.dp, bg = if (ten) k.panel else k.bg); T(x.tytul, Modifier.weight(1f), 16.sp, max = 1)
                Box(Modifier.size(50.dp).pointerInput(x, bok) { detectDragGestures({ trzyma[0] = true; droga[0] = 0f; palec[0] = 0f; niesie = x.name; z.launch { dy.snapTo(0f) }; dr.performHapticFeedback(HapticFeedbackType.LongPress) }, { trzyma[0] = false; koniec(x.name) }, { trzyma[0] = false; koniec(x.name) }) { ch, d -> ch.consume(); droga[0] += d.y; ruch(x.name, d.y) } }.semantics { contentDescription = "Przenieś: ${x.tytul}" }, Alignment.Center) { Ikona("uchwyt", 20.dp, k.muted) } } } }
        if (s.uklad.zapis() != UkladPaska.domyslny(s.kierowca).zapis()) item("domyslny") { PrzyciskT("Przywróć domyślny układ", Modifier.padding(16.dp, 24.dp, 16.dp, 0.dp).widthIn(max = 640.dp).fillMaxWidth(), glowny = false) { s.ustawUklad(UkladPaska.domyslny(s.kierowca)) } } } }

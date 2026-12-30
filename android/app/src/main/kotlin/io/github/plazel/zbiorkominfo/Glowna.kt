package io.github.plazel.zbiorkominfo

import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import android.graphics.Color as AColor
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.rememberLifecycleOwner
import io.github.plazel.zbiorkominfo.core.StopSel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class Glowna : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); if (savedInstanceState == null) otworz(intent)
        setContent { val s = stan; val dark = when (s.motyw) { "ciemny" -> true; "jasny" -> false; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { enableEdgeToEdge(if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT), SystemBarStyle.dark(AColor.TRANSPARENT)) }
            Styl(dark, s.konta.akcent) { Skala { Powloka(s) } } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); otworz(i) }
    /** wejście z powiadomienia */
    private fun otworz(i: Intent?) { val co = i?.getStringExtra("co") ?: return; i.removeExtra("co"); val s = stan; val m = i.getStringExtra("m"); if (m != null && m != s.kod) s.wybierz(m)
        when (co) { "msip" -> if (s.jazda.k != null) { s.nav.okno = null; if (s.nav.sekcja != Sekcja.MSIP) s.nav.wybierz(Sekcja.MSIP) }; "przystanek" -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(StopSel(i.getStringExtra("s") ?: return, m ?: return, town = i.getStringExtra("c")?.ifEmpty { null }))); "linia" -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(i.getStringExtra("l") ?: return)) } }
    override fun onStart() { super.onStart(); stan.widac.value = true }
    override fun onStop() { stan.widac.value = false; super.onStop() }
    override fun onResume() { super.onResume(); stan.aktualizator.poZgodzie(); stan.aktualizator.poOknie(); stan.powrot() }
}

/** Duży tablet: wszystko nieco większe (urządzenie trzyma się dalej od oczu niż telefon). */
@Composable
fun Skala(tresc: @Composable () -> Unit) = BoxWithConstraints { val d = LocalDensity.current; val f = if (minOf(maxWidth, maxHeight) >= 700.dp) (maxOf(maxWidth, maxHeight).value / 1100f).coerceIn(1.05f, 1.3f) else 1f; CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale), content = tresc) }

/** Treść sekcji i pasek sekcji – na dole, a na szerokim ekranie z lewej. Bez paska górnego: cofanie jest systemowe, reszta w szufladzie wysuwanej z lewej. */
@Composable
fun Powloka(s: Stan) { val nav = s.nav; val cofa = remember { Animatable(0f) }; val z = rememberCoroutineScope(); val ime = WindowInsets.isImeVisible
    PredictiveBackHandler(nav.mozeWstecz && s.kod != null && !s.szuflada.otwarta) { p -> try { p.collect { cofa.snapTo(it.progress) }; nav.wstecz(); cofa.snapTo(0f) } catch (e: CancellationException) { z.launch { cofa.animateTo(0f, tween(120)) }; throw e } }
    ZSzuflada(s) { BoxWithConstraints(Modifier.fillMaxSize().background(Zi.k.bg)) { val szeroki = maxWidth >= 640.dp
        // gest cofania odsuwa ekran razem z palcem (tylko przesunięcie warstwy – bez liczenia układu)
        val srodek: @Composable (Modifier) -> Unit = { m -> Box(m.graphicsLayer { val c = cofa.value; if (c > 0 && !(nav.okno == null && nav.sekcja == Sekcja.MAPA)) { translationX = c * 40.dp.toPx(); alpha = 1f - c * .35f } }) { Sekcje(s) } }
        if (szeroki) Row(Modifier.fillMaxSize()) { if (s.kod != null) PasekSekcji(s, true); srodek(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom + WindowInsetsSides.End))) }
        else Column(Modifier.fillMaxSize()) { srodek(Modifier.weight(1f).fillMaxWidth().then(if (ime) Modifier.imePadding() else Modifier)); if (!ime && s.kod != null) PasekSekcji(s, false) } } }
    s.przypomnij?.let { (b, t) -> s.miasto?.let { m -> OknoPrzypomnienia(s, m, b, t) { s.przypomnij = null } } }; if (s.wiecej) OknoWiecej(s); OknaKonta(s); if (s.konta.konto?.tymczasowe != true && !s.konta.okno) OknoAktualizacji(s); CoCzas(60000, s) { s.konta.odswiez() }
}

@Composable
private fun Sekcje(s: Stan) { val nav = s.nav; val holder = rememberSaveableStateHolder(); val e = nav.okno; val widMapa = e == null && nav.sekcja == Sekcja.MAPA && s.miasto != null && (nav.ekran == null || nav.ekran is Ekran.Kurs); val brzegi = Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    // mapa po pierwszym otwarciu zostaje w pamięci (zatrzymana i nierysowana, gdy jej nie widać) – powrót do niej jest natychmiastowy
    var byla by remember(s.kod) { mutableStateOf(false) }; if (widMapa) byla = true; var jeszcze by remember { mutableStateOf(false) }; LaunchedEffect(widMapa) { if (!widMapa) kotlinx.coroutines.delay(220); jeszcze = widMapa }
    if (byla) key(s.kod) { CompositionLocalProvider(LocalLifecycleOwner provides rememberLifecycleOwner(maxLifecycle = if (widMapa) Lifecycle.State.RESUMED else Lifecycle.State.CREATED)) { Box(Modifier.fillMaxSize().layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { if (widMapa || jeszcze) p.place(0, 0) } }) { Mapa(s, widMapa) } } }
    val klucz = if (widMapa) "mapa" else if (e != null) "okno-$e" else "${nav.sekcja}-${nav.stos.size}-${nav.ekran}-${s.kod}"
    AnimatedContent(klucz, transitionSpec = { val r = nav.ruch; if (r == 0 || targetState == "mapa" || initialState == "mapa") fadeIn(tween(140)) togetherWith fadeOut(tween(80)) else (fadeIn(tween(170)) + slideInHorizontally(tween(210, easing = FastOutSlowInEasing)) { it / 9 * r }) togetherWith (fadeOut(tween(90)) + slideOutHorizontally(tween(210)) { -it / 14 * r }) }, label = "ekran") { k ->
        if (k != "mapa") Box(Modifier.fillMaxSize().background(Zi.k.bg).then(brzegi)) { holder.SaveableStateProvider(k) { if (k == klucz) Tresc(s, e, nav.sekcja, nav.ekran) else Spacer(Modifier.fillMaxSize()) } } else Spacer(Modifier.fillMaxSize()) } }

@Composable
private fun Tresc(s: Stan, okno: Ekran?, sek: Sekcja, e: Ekran?) {
    if (okno == Ekran.Miasta || s.kod == null) { WyborMiasta(s); return }; if (okno == Ekran.Wiadomosci) { Wiadomosci(s); return }; if (okno == Ekran.Ustawienia) { Ustawienia(s); return }; if (okno == Ekran.Pamiec) { Pamiec(s); return }; if (okno == Ekran.Powiadomienia) { PowiadomieniaEkran(s); return }
    val m = s.miasto; if (m == null) { if (s.brak) { val ponow = { s.kod?.let { s.wczytaj(it) }; Unit }; PoPowrocieSieci(ponow); Pusto("Brak połączenia z internetem", "Rozkłady tego miasta nie są jeszcze zapisane w telefonie.", "uwaga") { PrzyciskT("Spróbuj ponownie", onClick = ponow) } } else Wczytywanie(); return }
    when (e) { is Ekran.Linia -> StronaLinii(s, m, e); is Ekran.Rozklad -> RozkladPrzystanku(s, m, e); is Ekran.Przystanek -> StronaPrzystanku(s, m, e.st); is Ekran.Kurs -> {}
        else -> when (sek) { Sekcja.HOME -> Home(s, m); Sekcja.ROZKLADY -> ListaLinii(s, m); Sekcja.ODJAZDY -> Odjazdy(s, m); Sekcja.MSIP -> MsipEkran(s, m); Sekcja.POLACZENIA -> Polaczenia(s, m); Sekcja.AKTUALNOSCI -> Aktualnosci(s, m); Sekcja.TAKTY -> TaktyEkran(s, m); Sekcja.TABLICA -> TablicaKierunkowa(s); Sekcja.MAPA -> {} } }
}

@Composable
fun Logo(size: Float = 19f) = T(buildAnnotatedString { append("Z"); withStyle(SpanStyle(Zi.k.accent)) { append("I") } }, Modifier.semantics { contentDescription = "ZbiorkomInfo" }, size.sp, FontWeight.Bold)

@Composable
private fun PasekSekcji(s: Stan, bok: Boolean) { val k = Zi.k
    @Composable fun poz(ikona: String, tytul: String, on: Boolean, m: Modifier, kropka: Boolean = false, f: () -> Unit) {
        Column(m.background(if (on) k.railOn else Color.Transparent).drawBehind { if (on) { val g = 3.dp.toPx(); if (bok) drawRect(k.accent, Offset.Zero, Size(g, size.height)) else drawRect(k.accent, Offset(size.width * .2f, 0f), Size(size.width * .6f, g)) } }.dotyk(tlo = Color.White.copy(alpha = .12f)) { f() }.semantics { selected = on }.padding(1.dp, if (bok) 12.dp else 8.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Box { Ikona(ikona, 21.dp, if (on) Color.White else k.railFg, bg = k.rail); if (kropka) Spacer(Modifier.align(Alignment.TopEnd).offset(4.dp, (-2).dp).size(6.dp).background(k.accent)) }; T(tytul, size = 11.2.sp, w = FontWeight.Medium, color = if (on) Color.White else k.railFg, max = if (bok) 2 else 1, soft = bok, align = TextAlign.Center, lh = 1.2f) } }
    val L = s.sekcje
    @Composable fun sek(x: Sekcja, m: Modifier) = poz(x.ikona, x.tytul, s.nav.sekcja == x && s.nav.okno == null, m) { s.nav.wybierz(x) }
    if (bok) Column(Modifier.fillMaxHeight().background(k.rail).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)).width(92.dp).verticalScroll(rememberScrollState())) { L.forEach { sek(it, Modifier.fillMaxWidth()) } }
    else { val P = L.filter { it.pasek }; val dr = LocalHapticFeedback.current; var szer by remember { mutableIntStateOf(1) }; var na by remember { mutableStateOf<Int?>(null) }; val gest = remember { floatArrayOf(0f, 0f) }
        // przeciągnięcie palcem po pasku przełącza kolejne sekcje: pierwsza po 24 dp, każda następna po szerokości jednej ikony; zaznaczenie idzie za palcem, sekcja otwiera się po puszczeniu
        val prog = with(LocalDensity.current) { 24.dp.toPx() }; val pc by rememberUpdatedState(P); val przesun = rememberDraggableState { d -> gest[0] += d; val n = if (Math.abs(gest[0]) < prog) 0 else ((Math.abs(gest[0]) - prog) / (szer / (pc.size + 1f))).toInt() + 1; val x = (gest[1].toInt() + if (gest[0] > 0) n else -n).coerceIn(0, pc.size - 1); if (n > 0 || na != null) { if (x != (na ?: gest[1].toInt())) dr.performHapticFeedback(HapticFeedbackType.SegmentTick); na = x } }
        Row(Modifier.fillMaxWidth().background(k.rail).windowInsetsPadding(WindowInsets.navigationBars).height(58.dp).onSizeChanged { szer = it.width }.draggable(przesun, Orientation.Horizontal, onDragStarted = { gest[0] = 0f; na = null; gest[1] = pc.indexOf(s.nav.sekcja).let { if (it < 0) pc.size else it }.toFloat() }, onDragStopped = { na?.let { i -> val x = pc[i]; if (x != s.nav.sekcja || s.nav.okno != null) s.nav.wybierz(x) }; na = null })) {
            P.forEachIndexed { i, x -> poz(x.ikona, x.tytul, na?.let { it == i } ?: (s.nav.sekcja == x && s.nav.okno == null), Modifier.weight(1f).fillMaxHeight()) { s.nav.wybierz(x) } }
            poz("wiecej", "Więcej", na == null && (s.wiecej || !s.nav.sekcja.pasek && s.nav.okno == null || s.nav.okno == Ekran.Wiadomosci), Modifier.weight(1f).fillMaxHeight(), s.konta.nowe > 0) { s.wiecej = true } } }
}

package io.github.plazel.zbiorkominfo

import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.ui.unit.IntOffset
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
        setContent { val s = stan; val mk = s.widacMk; val dark = when (s.motyw) { "ciemny" -> true; "jasny" -> false; else -> isSystemInDarkTheme() }.let { if (mk) s.motywMk(it) else it }
            // ikony systemu na dole: jasne na ciemnym pasku sekcji, ciemne tam, gdzie paska nie ma (ustawienia, szeroki ekran, wybór pierwszego miasta)
            val dol = !dark && (s.kod == null || s.nav.okno is Ekran.Ustawienia || mk && s.komputer.pelny || LocalConfiguration.current.screenWidthDp >= 640); fun styl(ciemny: Boolean) = if (ciemny) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, 0x66000000)
            LaunchedEffect(dark, dol) { enableEdgeToEdge(styl(dark), styl(!dol)) }
            val pelny = mk && s.komputer.pelny; LaunchedEffect(pelny) { androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).run { systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE; val co = androidx.core.view.WindowInsetsCompat.Type.systemBars(); if (pelny) hide(co) else show(co) } }
            Styl(dark, if (mk) s.akcentMk() else s.konta.akcent) { Skala { Powloka(s) } } }
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); otworz(i) }
    /** wejście z powiadomienia */
    private fun otworz(i: Intent?) { val co = i?.getStringExtra("co") ?: return; i.removeExtra("co"); val s = stan; val m = i.getStringExtra("m"); if (m != null && m != s.kod) s.wybierz(m)
        when (co) { "msip" -> if (s.jazda.k != null) { s.nav.okno = null; if (s.nav.sekcja != Sekcja.MSIP) s.nav.wybierz(Sekcja.MSIP) }; "mkomputer" -> if (s.jest(Sekcja.MKOMPUTER)) { s.nav.okno = null; if (s.nav.sekcja != Sekcja.MKOMPUTER) s.nav.wybierz(Sekcja.MKOMPUTER) }; "przystanek" -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Przystanek(StopSel(i.getStringExtra("s") ?: return, m ?: return, town = i.getStringExtra("c")?.ifEmpty { null }))); "linia" -> s.nav.idzW(Sekcja.ROZKLADY, Ekran.Linia(i.getStringExtra("l") ?: return)) } }
    override fun onStart() { super.onStart(); stan.widac.value = true }
    override fun onStop() { stan.widac.value = false; super.onStop() }
    override fun onResume() { super.onResume(); stan.aktualizator.poZgodzie(); stan.aktualizator.poOknie(); stan.powrot() }
}

/** Duży tablet: wszystko nieco większe (urządzenie trzyma się dalej od oczu niż telefon). */
@Composable
fun Skala(tresc: @Composable () -> Unit) = BoxWithConstraints { val d = LocalDensity.current; val f = if (minOf(maxWidth, maxHeight) >= 700.dp) (maxOf(maxWidth, maxHeight).value / 1100f).coerceIn(1.05f, 1.3f) else 1f; CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale), content = tresc) }

/** Treść sekcji i pasek sekcji – na dole, a na szerokim ekranie z lewej; w ustawieniach paska nie ma. Bez paska górnego: cofanie jest systemowe, a wyszukiwarkę otwiera okrągła lupa na środku paska (Szukaj.kt). */
@Composable
fun Powloka(s: Stan) { val jt = androidx.compose.ui.platform.LocalConfiguration.current.locales; LaunchedEffect(jt) { s.jezykTelefonu(jt) }; val nav = s.nav; val cofa = remember { Animatable(0f) }; val z = rememberCoroutineScope()
    // klawiatura wyszukiwarki przykrywa ekran, ale go nie ściska – układ pod nią się nie zmienia
    val klaw = WindowInsets.isImeVisible; var szuka by remember { mutableStateOf(false) }; if (s.szukanie.otwarte && !szuka) szuka = true; LaunchedEffect(klaw, s.szukanie.otwarte) { if (!klaw && !s.szukanie.otwarte) szuka = false }; val ime = klaw && !szuka
    PredictiveBackHandler(nav.mozeWstecz && s.kod != null) { p -> try { p.collect { cofa.snapTo(it.progress) }; nav.wstecz(); cofa.snapTo(0f) } catch (e: CancellationException) { z.launch { cofa.animateTo(0f, tween(120)) }; throw e } }
    // ruch palca w bok po wierszu nie jest jego dotknięciem – przejmuje go cały ekran i nic nie robi
    BoxWithConstraints(Modifier.fillMaxSize().background(Zi.k.bg).draggable(rememberDraggableState { }, Orientation.Horizontal)) { val szeroki = maxWidth >= 640.dp
        // gest cofania odsuwa ekran razem z palcem (tylko przesunięcie warstwy – bez liczenia układu)
        val srodek: @Composable (Modifier) -> Unit = { m -> Box(m.graphicsLayer { val c = cofa.value; if (c > 0 && !(nav.okno == null && nav.sekcja == Sekcja.MAPA)) { translationX = c * 40.dp.toPx(); alpha = 1f - c * .35f } }) { Sekcje(s, szeroki) } }; val pasek = s.kod != null && nav.okno !is Ekran.Ustawienia && !(s.widacMk && s.komputer.pelny)
        val dn = LocalDensity.current; val ile = if (szeroki && pasek) ileNaBoku(s, maxHeight - with(dn) { WindowInsets.systemBars.union(WindowInsets.displayCutout).let { (it.getTop(dn) + it.getBottom(dn)).toDp() } }) else 0
        if (szeroki) Row(Modifier.fillMaxSize()) { if (pasek) PasekSekcji(s, true, ile); srodek(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding((if (ime) WindowInsets.navigationBars.union(WindowInsets.ime) else WindowInsets.navigationBars).only(WindowInsetsSides.Bottom + WindowInsetsSides.End))) }
        else Column(Modifier.fillMaxSize()) { srodek(Modifier.weight(1f).fillMaxWidth().then(if (ime) Modifier.imePadding() else if (!pasek) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier)); if (!ime && pasek) PasekSekcji(s, false) }; if (pasek) { if (szeroki) OknoWiecejBok(s, naBoku(s).drop(ile)) else OknoWiecej(s) } else LaunchedEffect(Unit) { s.wiecej = false }; OknoSzukania(s, szeroki); PodgladNadTablica(s) }
    if (PRZYPOMNIENIA_ODJAZDU) s.przypomnij?.let { (b, t) -> s.miasto?.let { m -> OknoPrzypomnienia(s, m, b, t) { s.przypomnij = null } } }; OknaKonta(s); if (s.konta.konto?.tymczasowe != true && !s.konta.okno) { OknoAktualizacji(s); if (s.aktualizator.s is Aktualizator.S.Nic) OknoInnegoMiasta(s) }; LaunchedEffect(s.miasto) { s.inneMiasto.sprawdz() }; CoCzas(60000, s) { s.konta.odswiez() }
}

@Composable
private fun Sekcje(s: Stan, szeroki: Boolean) { val nav = s.nav; val holder = rememberSaveableStateHolder(); val e = nav.okno; val widMapa = e == null && nav.sekcja == Sekcja.MAPA && s.miasto != null && (nav.ekran == null || nav.ekran is Ekran.Kurs); val brzegi = Modifier.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    // mapa po pierwszym otwarciu zostaje w pamięci (zatrzymana i nierysowana, gdy jej nie widać) – powrót do niej jest natychmiastowy
    var byla by remember(s.kod) { mutableStateOf(false) }; if (widMapa) byla = true; var jeszcze by remember { mutableStateOf(false) }; LaunchedEffect(widMapa) { if (!widMapa) kotlinx.coroutines.delay(PRZESUW + 60L); jeszcze = widMapa }
    if (byla) key(s.kod) { CompositionLocalProvider(LocalLifecycleOwner provides rememberLifecycleOwner(maxLifecycle = if (widMapa) Lifecycle.State.RESUMED else Lifecycle.State.CREATED)) { Box(Modifier.fillMaxSize().layout { m, c -> val p = m.measure(c); layout(p.width, p.height) { if (widMapa || jeszcze) p.place(0, 0) } }) { Mapa(s, widMapa) } } }
    val klucz = if (widMapa) "mapa" else if (e != null) (if (szeroki && e is Ekran.Ustawienia) "okno-ustawienia" else "okno-$e") else "${nav.sekcja}-${nav.stos.size}-${nav.ekran}-${s.kod}"
    val widok = Widok(klucz, e, nav.sekcja, nav.ekran, s.kod); val kol = s.uklad.tylko(s::jest).let { it.pasek + it.wiecej }
    AnimatedContent(widok, contentKey = { it.klucz }, transitionSpec = { val r = nav.ruch; val a = initialState; val b = targetState
        // sekcja wybrana na pasku: oba ekrany przesuwają się w bok; mapa leży pod spodem i jest tylko odsłaniana albo przykrywana
        if (nav.zPaska && !szeroki && a.sekcja != b.sekcja && a.okno == null && b.okno == null) { val w = if (kol.indexOf(b.sekcja) > kol.indexOf(a.sekcja)) 1 else -1; val t = tween<IntOffset>(PRZESUW, easing = FastOutSlowInEasing); (if (b.klucz == "mapa") EnterTransition.None else slideInHorizontally(t) { it * w }) togetherWith (if (a.klucz == "mapa") ExitTransition.None else slideOutHorizontally(t) { -it * w }) }
        else if (r == 0 || b.klucz == "mapa" || a.klucz == "mapa") fadeIn(tween(140)) togetherWith fadeOut(tween(80)) else (fadeIn(tween(170)) + slideInHorizontally(tween(210, easing = FastOutSlowInEasing)) { it / 9 * r }) togetherWith (fadeOut(tween(90)) + slideOutHorizontally(tween(210)) { -it / 14 * r }) }, label = "ekran") { w ->
        if (w.klucz != "mapa") Box(Modifier.fillMaxSize().background(Zi.k.bg).then(brzegi)) { holder.SaveableStateProvider(w.klucz) { if (w.kod == s.kod) Tresc(s, w.okno, w.sekcja, w.ekran) else Spacer(Modifier.fillMaxSize()) } } else Spacer(Modifier.fillMaxSize()) } }
/** to, co jest na ekranie – ekran odchodzący rysuje się do końca przejścia */
private class Widok(val klucz: String, val okno: Ekran?, val sekcja: Sekcja, val ekran: Ekran?, val kod: String?) { override fun equals(other: Any?) = other is Widok && other.klucz == klucz && other.ekran == ekran && other.okno == okno; override fun hashCode() = klucz.hashCode() }

@Composable
private fun Tresc(s: Stan, okno: Ekran?, sek: Sekcja, e: Ekran?) {
    if (okno == Ekran.Miasta || s.kod == null) { WyborMiasta(s); return }; if (okno == Ekran.Wiadomosci) { Wiadomosci(s); return }; if (okno is Ekran.Ustawienia) { Ustawienia(s, okno.dzial); return }
    val m = s.miasto; if (m == null) { if (s.brak) { val ponow = { s.kod?.let { s.wczytaj(it) }; Unit }; PoPowrocieSieci(ponow); Srodek { Pusto("Brak połączenia z internetem", "Rozkłady tego miasta nie są jeszcze zapisane w telefonie.", "uwaga") { PrzyciskT("Spróbuj ponownie", onClick = ponow) } } } else Srodek { Wczytywanie() }; return }
    when (e) { is Ekran.Linia -> StronaLinii(s, m, e); is Ekran.Rozklad -> RozkladPrzystanku(s, m, e); is Ekran.Przystanek -> StronaPrzystanku(s, m, e.st); is Ekran.Brygady -> BrygadyLinii(s, m, e); is Ekran.Lacznie -> StronaLaczenia(s, m, e); is Ekran.RozkladLacznie -> RozkladLaczenia(s, m, e); Ekran.OpcjeLaczen -> OpcjeLaczen(s, m); is Ekran.Kurs -> {}
        else -> when (sek) { Sekcja.HOME -> Home(s, m); Sekcja.ROZKLADY -> ListaLinii(s, m); Sekcja.ODJAZDY -> Odjazdy(s, m); Sekcja.MSIP -> MsipEkran(s, m); Sekcja.MKOMPUTER -> MkomputerEkran(s, m); Sekcja.POLACZENIA -> Polaczenia(s, m); Sekcja.AKTUALNOSCI -> Aktualnosci(s, m); Sekcja.TAKTY -> TaktyEkran(s, m); Sekcja.TABLICA -> TablicaKierunkowa(s); Sekcja.MAPA -> {} } }
}

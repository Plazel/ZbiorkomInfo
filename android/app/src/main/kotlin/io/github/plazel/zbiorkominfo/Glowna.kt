package io.github.plazel.zbiorkominfo

import android.graphics.Color as AColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import io.github.plazel.zbiorkominfo.core.Cities

class Glowna : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { val s = stan; val dark = when (s.motyw) { "ciemny" -> true; "jasny" -> false; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) { enableEdgeToEdge(if (dark) SystemBarStyle.dark(AColor.TRANSPARENT) else SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT), SystemBarStyle.dark(AColor.TRANSPARENT)) }
            Styl(dark) { Powloka(s) } }
    }
    override fun onResume() { super.onResume(); stan.aktualizator.poZgodzie(); stan.aktualizator.poOknie(); stan.powrot() }
}

/** Pasek górny, treść sekcji i pasek sekcji – na dole, a na szerokim ekranie z lewej. */
@Composable
fun Powloka(s: Stan) = BoxWithConstraints(Modifier.fillMaxSize().background(Zi.k.bg)) {
    val nav = s.nav; val szeroki = maxWidth >= 640.dp; BackHandler(nav.mozeWstecz) { nav.wstecz() }
    val holder = rememberSaveableStateHolder(); val ime = WindowInsets.isImeVisible
    val srodek: @Composable (Modifier) -> Unit = { m -> Column(m) { PasekGorny(s)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val e = nav.okno; val klucz = when { e != null -> "okno-$e"; else -> "${nav.sekcja}-${nav.stos.size}-${nav.ekran?.let { if (it is Ekran.Kurs) "kurs" + System.identityHashCode(it) else it.toString() }}-${s.kod}" }
            // ta sama mapa pod okienkami i widokiem kursu – bez wczytywania od nowa
            val mapa = e == null && nav.sekcja == Sekcja.MAPA
            AnimatedContent(if (mapa) "mapa" else klucz, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) }, label = "ekran") { k ->
                holder.SaveableStateProvider(k) { if (k == "mapa") Mapa(s) else if (k == klucz) Tresc(s, e, nav.sekcja, nav.ekran) else Spacer(Modifier.fillMaxSize()) } }
        } } }
    if (szeroki) Row(Modifier.fillMaxSize()) { PasekSekcji(s, true); srodek(Modifier.weight(1f).fillMaxHeight().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom + WindowInsetsSides.End))) }
    else Column(Modifier.fillMaxSize()) { srodek(Modifier.weight(1f).fillMaxWidth().then(if (ime) Modifier.imePadding() else Modifier)); if (!ime) PasekSekcji(s, false) }
    OknoAktualizacji(s)
}

@Composable
private fun Tresc(s: Stan, okno: Ekran?, sek: Sekcja, e: Ekran?) {
    if (okno == Ekran.Miasta) { WyborMiasta(s); return }; if (okno == Ekran.Ustawienia) { Ustawienia(s); return }
    val m = s.miasto; if (m == null) { if (s.brak) Pusto("Brak połączenia z internetem", "Rozkłady tego miasta nie są jeszcze zapisane w telefonie.", "uwaga") { PrzyciskT("Spróbuj ponownie") { s.kod?.let { s.wczytaj(it) } } } else Wczytywanie(); return }
    if (okno == Ekran.Szukaj) { Szukaj(s, m); return }
    when (e) { is Ekran.Linia -> StronaLinii(s, m, e); is Ekran.Rozklad -> RozkladPrzystanku(s, m, e); is Ekran.Przystanek -> StronaPrzystanku(s, m, e.st); is Ekran.Kurs -> Mapa(s)
        else -> when (sek) { Sekcja.ROZKLADY -> ListaLinii(s, m); Sekcja.ODJAZDY -> Odjazdy(s, m); Sekcja.POLACZENIA -> Polaczenia(s, m); Sekcja.AKTUALNOSCI -> Aktualnosci(s, m); Sekcja.MAPA -> Mapa(s) } }
}

@Composable
private fun PasekGorny(s: Stan) { val k = Zi.k; val nav = s.nav; var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().background(k.bg).drawBehind { drawRect(k.line, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }.windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).height(52.dp).padding(start = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Przycisk("wstecz", "Wstecz", enabled = nav.mozeWstecz && s.kod != null) { nav.wstecz() }
        Row(Modifier.weight(1f).fillMaxHeight().dotyk("Zmień miasto") { nav.okno = if (nav.okno == Ekran.Miasta) null else Ekran.Miasta }.padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Logo(); T(s.kod?.let { Cities.name(it) } ?: "ZbiorkomInfo", Modifier.weight(1f), 16.5.sp, max = 1) }
        if (s.miasto != null && nav.sekcja != Sekcja.POLACZENIA) Przycisk("szukaj", if (nav.sekcja == Sekcja.ODJAZDY) "Wyszukaj przystanek" else "Szukaj linii lub przystanku", on = nav.okno == Ekran.Szukaj) { nav.okno = if (nav.okno == Ekran.Szukaj) null else Ekran.Szukaj }
        Box { Przycisk("wiecej", "Więcej") { menu = !menu }; if (s.aktualizator.nowa != null) Spacer(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).background(k.accent)); if (menu) Menu(s) { menu = false } }
    }
}

@Composable
fun Logo(size: Float = 19f) = T(buildAnnotatedString { append("Z"); withStyle(SpanStyle(Zi.k.accent)) { append("I") } }, Modifier.semantics { contentDescription = "ZbiorkomInfo" }, size.sp, FontWeight.Bold)

@Composable
private fun Menu(s: Stan, zamknij: () -> Unit) = Popup(Alignment.TopEnd, IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 48.dp.roundToPx() }), zamknij, PopupProperties(focusable = true)) { val k = Zi.k; val uri = LocalUriHandler.current
    @Composable fun poz(ik: String, t: String, kropka: Boolean = false, f: () -> Unit) = Row(Modifier.fillMaxWidth().dotyk(onClick = f).padding(14.dp, 13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Ikona(ik, 20.dp); T(t, Modifier.weight(1f)); if (kropka) Spacer(Modifier.size(8.dp).background(k.accent)) }
    Column(Modifier.width(248.dp).background(k.bg).ramka(k.line).padding(1.dp)) {
        poz("motyw", if (k.dark) "Motyw jasny" else "Motyw ciemny") { s.motyw = if (k.dark) "jasny" else "ciemny" }
        poz("ustawienia", "Ustawienia") { zamknij(); s.nav.okno = Ekran.Ustawienia }
        poz("aktualizuj", "Aktualizacja aplikacji", s.aktualizator.nowa != null) { zamknij(); s.aktualizator.sprawdz() }
        poz("okno", "Strona ZbiorkomInfo") { zamknij(); runCatching { uri.openUri("https://plazel.github.io/ZbiorkomInfo/" + (s.kod?.let { "?miasto=$it" } ?: "")) } }
    } }

@Composable
private fun PasekSekcji(s: Stan, bok: Boolean) { val k = Zi.k; val nowe = s.alerty.any { it.info }
    val poz: @Composable (Sekcja, Modifier) -> Unit = { x, m -> val on = s.nav.sekcja == x && s.nav.okno == null
        Column(m.background(if (on) k.railOn else Color.Transparent).drawBehind { if (on) { val g = 3.dp.toPx(); if (bok) drawRect(k.accent, Offset.Zero, Size(g, size.height)) else drawRect(k.accent, Offset(size.width * .2f, 0f), Size(size.width * .6f, g)) } }.dotyk(tlo = Color.White.copy(alpha = .12f)) { s.nav.wybierz(x) }.semantics { selected = on }.padding(2.dp, if (bok) 12.dp else 8.dp), Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Ikona(x.ikona, 21.dp, if (on) Color.White else k.railFg, bg = k.rail); T(x.tytul, size = 11.2.sp, w = FontWeight.Medium, color = if (on) Color.White else k.railFg, max = 1, soft = false) } }
    val L = Sekcja.entries.filter { it != Sekcja.AKTUALNOSCI || nowe || s.alertyBrak || s.nav.sekcja == it }
    if (bok) Column(Modifier.fillMaxHeight().background(k.rail).windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)).width(92.dp).verticalScroll(rememberScrollState())) { L.forEach { poz(it, Modifier.fillMaxWidth()) } }
    else Row(Modifier.fillMaxWidth().background(k.rail).windowInsetsPadding(WindowInsets.navigationBars).height(58.dp)) { L.forEach { poz(it, Modifier.weight(1f).fillMaxHeight()) } }
}

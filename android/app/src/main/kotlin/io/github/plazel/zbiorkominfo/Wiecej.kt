package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private class Funkcja(val ikona: String, val tytul: String, val on: Boolean, val kropka: Boolean = false, val f: () -> Unit)

/** „Więcej” z dolnego paska: zawsze ciemne okno w kolorach paska na środku ekranu; przyciski tej samej wielkości co na pasku, po trzy w rzędzie. */
@Composable
fun OknoWiecej(s: Stan) { val nav = s.nav; val k = Zi.k; val zamknij = { s.wiecej = false }
    val l = s.uklad.tylko(s::jest).wiecej.map { x -> Funkcja(x.ikona, x.tytul, nav.sekcja == x && nav.okno == null) { nav.wybierz(x) } } + (if (s.konta.wiadomosci.isNotEmpty()) listOf(Funkcja("wiadomosci", "Wiadomości", nav.okno == Ekran.Wiadomosci, s.konta.nowe > 0) { nav.okno = Ekran.Wiadomosci }) else emptyList()) + Funkcja("ustawienia", "Ustawienia", false, s.aktualizator.nowa != null) { nav.ustawienia() }
    Dialog(zamknij, DialogProperties(usePlatformDefaultWidth = false)) { BoxWithConstraints(Modifier.padding(16.dp)) { val w = with(LocalDensity.current) { s.szerPrzycisku.toDp() }.coerceIn(50.dp, (maxWidth - 28.dp) / 3); val podpis = podpisDla(l.map { it.tytul }, w)
        Column(Modifier.rog(Rog.okno).background(k.rail).ramka(k.railOn, r = Rog.okno).semantics { paneTitle = "Więcej" }.verticalScroll(rememberScrollState()).padding(10.dp), Arrangement.spacedBy(4.dp)) {
            l.chunked(3).forEach { q -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { q.forEach { x -> PozycjaPaska(x.ikona, x.tytul, x.on, Modifier.size(w, 58.dp), kropka = x.kropka, wiersze = if (' ' in x.tytul) 2 else 1, podpis = podpis) { zamknij(); x.f() } } } } } } } }

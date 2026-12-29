package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private class Funkcja(val ikona: String, val tytul: String, val on: Boolean, val kropka: Boolean = false, val f: () -> Unit)

/** „Więcej” z dolnego paska: zawsze ciemne okno w kolorach paska na środku ekranu z funkcjami, które nie mieszczą się na pasku (kwadraty po trzy w rzędzie). */
@Composable
fun OknoWiecej(s: Stan) { val nav = s.nav; val k = Zi.k; val zamknij = { s.wiecej = false }
    val l = s.sekcje.filter { !it.pasek }.map { x -> Funkcja(x.ikona, x.tytul, nav.sekcja == x && nav.okno == null) { nav.wybierz(x) } } + (if (s.konta.wiadomosci.isNotEmpty()) listOf(Funkcja("wiadomosci", "Wiadomości", nav.okno == Ekran.Wiadomosci, s.konta.nowe > 0) { nav.okno = Ekran.Wiadomosci }) else emptyList())
    Dialog(zamknij, DialogProperties(usePlatformDefaultWidth = false)) { Column(Modifier.padding(16.dp).widthIn(max = 372.dp).fillMaxWidth().background(k.rail).ramka(k.railOn).semantics { paneTitle = "Więcej" }.verticalScroll(rememberScrollState()).padding(14.dp), Arrangement.spacedBy(8.dp)) {
        l.chunked(3).forEach { w -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { w.forEach { x -> val kol = if (x.on) Color.White else k.railFg; val tlo = if (x.on) Color(0xFF3A3A3A) else k.railOn
            Box(Modifier.weight(1f).aspectRatio(1f).background(tlo).drawBehind { if (x.on) drawRect(k.accent, Offset(size.width * .2f, 0f), Size(size.width * .6f, 3.dp.toPx())) }.dotyk(tlo = Color.White.copy(alpha = .12f)) { zamknij(); x.f() }.semantics { selected = x.on }) { Column(Modifier.fillMaxSize().padding(4.dp), Arrangement.spacedBy(9.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Ikona(x.ikona, 30.dp, kol, bg = tlo); T(x.tytul, size = 13.sp, w = FontWeight.Medium, color = kol, align = TextAlign.Center, max = 2, lh = 1.2f) }
                if (x.kropka) Spacer(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).background(k.accent)) } }; repeat(3 - w.size) { Spacer(Modifier.weight(1f)) } } } } } }

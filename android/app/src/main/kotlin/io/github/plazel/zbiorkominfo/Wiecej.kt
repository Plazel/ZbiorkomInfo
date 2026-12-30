package io.github.plazel.zbiorkominfo

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private class Funkcja(val ikona: String, val tytul: String, val on: Boolean, val kropka: Boolean = false, val f: () -> Unit)

/** „Więcej” z dolnego paska: zawsze ciemny panel na całą szerokość, wysuwany tuż nad paskiem; duże przyciski po trzy w rzędzie. Chowa go ponowne dotknięcie „Więcej”, dotknięcie obok, przeciągnięcie w dół i cofnięcie. */
@Composable
fun OknoWiecej(s: Stan) { val nav = s.nav; val k = Zi.k; val z = rememberCoroutineScope(); val x = remember { Animatable(0f) }; val dy = remember { Animatable(0f) }; var h by remember { mutableIntStateOf(0) }
    LaunchedEffect(s.wiecej) { if (s.wiecej) dy.snapTo(0f); x.animateTo(if (s.wiecej) 1f else 0f, tween(if (s.wiecej) 230 else 160, easing = FastOutSlowInEasing)) }; val widac by remember { derivedStateOf { x.value > 0f } }; if (!s.wiecej && !widac) return
    val zamknij = { s.wiecej = false }; BackHandler(s.wiecej) { zamknij() }
    val l = s.uklad.tylko(s::jest).wiecej.map { q -> Funkcja(q.ikona, q.tytul, nav.sekcja == q && nav.okno == null) { nav.wybierz(q) } } + (if (s.konta.wiadomosci.isNotEmpty()) listOf(Funkcja("wiadomosci", "Wiadomości", nav.okno == Ekran.Wiadomosci, s.konta.nowe > 0) { nav.okno = Ekran.Wiadomosci }) else emptyList()) + Funkcja("ustawienia", "Ustawienia", false, s.aktualizator.nowa != null) { nav.ustawienia() }
    Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = PASEK).fillMaxSize().clipToBounds().drawBehind { drawRect(Color.Black, alpha = .42f * x.value) }.pointerInput(Unit) { detectTapGestures { zamknij() } }, Alignment.BottomCenter) { val prog = with(LocalDensity.current) { 48.dp.toPx() }; val rog = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        BoxWithConstraints(Modifier.graphicsLayer { translationY = (1f - x.value) * h + dy.value }.onSizeChanged { h = it.height }.fillMaxWidth().clip(rog).background(k.rail).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = "Więcej" }
            .draggable(rememberDraggableState { d -> z.launch { dy.snapTo((dy.value + d).coerceAtLeast(0f)) } }, Orientation.Vertical, onDragStopped = { v -> if (dy.value > prog || v > 8 * prog) zamknij() else z.launch { dy.animateTo(0f, tween(140)) } })) { val w = minOf(maxWidth - 20.dp, 520.dp); val kaf = (w - 12.dp) / 3; val podpis = podpisDla(l.map { it.tytul }, kaf - 8.dp, 13.6f)
            Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Box(Modifier.height(20.dp), Alignment.Center) { Spacer(Modifier.size(34.dp, 4.dp).rog(2.dp).background(k.railFg.copy(alpha = .4f))) }
                val prz = rememberScrollState() // (przewijanie, które nie ma czego przewijać, zabierałoby gest ściągania panelu)
                Column(Modifier.verticalScroll(prz, enabled = prz.maxValue in 1 until Int.MAX_VALUE), Arrangement.spacedBy(6.dp)) { l.chunked(3).forEach { q -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { q.forEach { p -> PozycjaPaska(p.ikona, p.tytul, p.on, Modifier.size(kaf, 86.dp), kropka = p.kropka, wiersze = if (' ' in p.tytul) 2 else 1, podpis = podpis, ic = 28.dp) { zamknij(); p.f() } } } } } } } } }

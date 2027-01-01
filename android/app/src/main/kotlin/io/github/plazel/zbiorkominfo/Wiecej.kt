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

class Funkcja(val ikona: String, val tytul: String, val on: Boolean, val kropka: Boolean = false, val f: () -> Unit)
fun funkcja(s: Stan, q: Sekcja) = s.nav.let { nav -> Funkcja(q.ikona, q.tytul, nav.sekcja == q && nav.okno == null) { nav.wybierz(q) } }
/** poza sekcjami: wiadomości (gdy są) i ustawienia */
fun dodatkowe(s: Stan) = s.nav.let { nav -> (if (WIADOMOSCI_SA && s.konta.wiadomosci.isNotEmpty()) listOf(Funkcja("wiadomosci", "Wiadomości", nav.okno == Ekran.Wiadomosci, s.konta.nowe > 0) { nav.okno = Ekran.Wiadomosci }) else emptyList()) + Funkcja("ustawienia", "Ustawienia", false, s.aktualizator.nowa != null) { nav.ustawienia() } }

/** „Więcej” z paska z boku (tablet): ciemny panel wysuwany zza paska przy jego dole, z tym, co się na pasku nie mieści ([l]); przyciski takie same jak na pasku. Chowa go ponowne dotknięcie „Więcej”, dotknięcie obok i cofnięcie. */
@Composable
fun OknoWiecejBok(s: Stan, l: List<Funkcja>) { val k = Zi.k; val x = remember { Animatable(0f) }; LaunchedEffect(l.isEmpty()) { if (l.isEmpty()) s.wiecej = false }
    LaunchedEffect(s.wiecej) { x.animateTo(if (s.wiecej) 1f else 0f, tween(if (s.wiecej) 230 else 160, easing = FastOutSlowInEasing)) }; val widac by remember { derivedStateOf { x.value > 0f } }; if (l.isEmpty() || !s.wiecej && !widac) return
    val zamknij = { s.wiecej = false }; BackHandler(s.wiecej) { zamknij() }
    Box(Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start)).padding(start = PASEK_BOKU).fillMaxSize().clipToBounds().drawBehind { drawRect(Color.Black, alpha = .42f * x.value) }.pointerInput(Unit) { detectTapGestures { zamknij() } }, Alignment.BottomStart) { val rog = RoundedCornerShape(topEnd = 18.dp)
        Column(Modifier.graphicsLayer { translationX = (x.value - 1f) * size.width }.clip(rog).background(k.rail).pointerInput(Unit) { detectTapGestures { } }.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom)).verticalScroll(rememberScrollState()).padding(6.dp).semantics { paneTitle = "Więcej" }) {
            l.chunked(if (l.size <= 4) 2 else 3).forEach { q -> Row { q.forEach { p -> PozycjaPaska(p.ikona, p.tytul, p.on, Modifier.width(PASEK_BOKU), true, p.kropka) { zamknij(); p.f() } } } } } } }

/** „Więcej” z dolnego paska: zawsze ciemny panel na całą szerokość, wysuwany tuż nad paskiem; przyciski takie same jak na pasku i w tych samych kolumnach – pięć w rzędzie, bo lupa też jest jedną z pozycji. Chowa go ponowne dotknięcie „Więcej”, dotknięcie obok, przeciągnięcie w dół i cofnięcie. */
@Composable
fun OknoWiecej(s: Stan) { val k = Zi.k; val z = rememberCoroutineScope(); val x = remember { Animatable(0f) }; val dy = remember { Animatable(0f) }; var h by remember { mutableIntStateOf(0) }
    LaunchedEffect(s.wiecej) { if (s.wiecej) dy.snapTo(0f); x.animateTo(if (s.wiecej) 1f else 0f, tween(if (s.wiecej) 230 else 160, easing = FastOutSlowInEasing)) }; val widac by remember { derivedStateOf { x.value > 0f } }; if (!s.wiecej && !widac) return
    val zamknij = { s.wiecej = false }; BackHandler(s.wiecej) { zamknij() }
    val l = s.uklad.tylko(s::jest).wiecej.map { funkcja(s, it) } + dodatkowe(s)
    Box(Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = PASEK).fillMaxSize().clipToBounds().drawBehind { drawRect(Color.Black, alpha = .42f * x.value) }.pointerInput(Unit) { detectTapGestures { zamknij() } }, Alignment.BottomCenter) { val prog = with(LocalDensity.current) { 48.dp.toPx() }; val rog = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        BoxWithConstraints(Modifier.graphicsLayer { translationY = (1f - x.value) * h + dy.value }.onSizeChanged { h = it.height }.fillMaxWidth().clip(rog).background(k.rail).pointerInput(Unit) { detectTapGestures { } }.semantics { paneTitle = "Więcej" }
            .draggable(rememberDraggableState { d -> z.launch { dy.snapTo((dy.value + d).coerceAtLeast(0f)) } }, Orientation.Vertical, onDragStopped = { v -> if (dy.value > prog || v > 8 * prog) zamknij() else z.launch { dy.animateTo(0f, tween(140)) } })) { val (sr, kaf) = kolumnyWiecej(maxWidth); val podpis = podpisDla(l.map { it.tytul }, kaf)
            Column(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) { Box(Modifier.height(20.dp), Alignment.Center) { Spacer(Modifier.size(34.dp, 4.dp).rog(2.dp).background(k.railFg.copy(alpha = .4f))) }
                val prz = rememberScrollState() // (przewijanie, które nie ma czego przewijać, zabierałoby gest ściągania panelu)
                Column(Modifier.verticalScroll(prz, enabled = prz.maxValue in 1 until Int.MAX_VALUE), Arrangement.spacedBy(4.dp)) { l.chunked(sr.size).forEach { q -> Box(Modifier.fillMaxWidth().height(PASEK)) { q.forEachIndexed { i, p -> PozycjaPaska(p.ikona, p.tytul, p.on, Modifier.offset(x = sr[i] - kaf / 2).size(kaf, PASEK), kropka = p.kropka, podpis = podpis) { zamknij(); p.f() } } } } } } } } }

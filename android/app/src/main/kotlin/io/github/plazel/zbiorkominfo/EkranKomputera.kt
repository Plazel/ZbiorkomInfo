package io.github.plazel.zbiorkominfo

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonParser
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Panele otwierane w miejscu mapki i przystanków; [wyzej] – panel, do którego wraca cofnięcie. */
enum class PanelMk(val tytul: String, val wyzej: PanelMk? = null) { MENU("Menu"), WIADOMOSCI("Wiadomości od administratora"), KOMUNIKATY("Komunikaty specjalne"), TRASA("Zmiana trasy", MENU), KRANIEC("Zmiana trasy ze zmianą krańca", TRASA), OBJAZD4("Zmiana trasy ze zmianą krańca i obsługą wszystkich przystanków", TRASA), OBJAZD5("Zmiana trasy bez zmiany krańca", TRASA),
    POJAZD("Pojazd", MENU), USTAWIENIA("Ustawienia", MENU), ZAPOWIEDZI("Zapowiedzi", USTAWIENIA), WYGLAD("Wygląd", USTAWIENIA) }

/** mKomputer jest na ekranie (bez okna nad nim): od tego zależy motyw, kolor i pełny ekran */
val Stan.widacMk get() = nav.okno == null && nav.sekcja == Sekcja.MKOMPUTER && nav.ekran == null && miasto != null
fun Stan.motywMk(dark: Boolean) = when (komputer.wyglad.motyw) { "light" -> false; "dark" -> true; else -> dark }
fun Stan.akcentMk(): Color? = komputer.wyglad.akcent.let { a -> val b = komputer.b; val m = komputer.m; if (a == "line") (if (b != null && m != null) kolorHex(kolorNaMapie(b.r, m.pal)) else konta.akcent) else if (a.startsWith("#")) kolorHex(a) else konta.akcent }
/** napis na tle w kolorze akcentu */ internal fun naTle(c: Color) = if (c.luminance() > .5f) Color.Black else Color.White

@Composable
fun MkomputerEkran(s: Stan, m: Miasto) = Box(Modifier.fillMaxSize().semantics { paneTitle = "mKomputer" }) { val q = s.komputer; val b = q.b; val wid = LocalView.current
    LaunchedEffect(m) { q.wroc(m); withContext(Dispatchers.Default) { q.rozgrzej(m) } }; CoCzas(15000, s) { s.konta.odswiezMk() }; LaunchedEffect(s.konta.konto?.mk) { q.trasyZmienione() }
    DisposableEffect(wid) { wid.keepScreenOn = true; onDispose { wid.keepScreenOn = false } }
    val km = q.m; if (b == null || km == null) WyborMk(s, m, q) else JazdaMk(s, km, q, b); q.bezGlosu?.let { BrakGlosu(it, { q.bezGlosu = null }) { q.mowa.zwolnij() } } }

/** duży przycisk mKomputera w kolorze akcentu: ikona, a na kafelkach menu także podpis; [on] = false – jasny (opcja wyłączona) */
@Composable
private fun PrzyciskMk(ikona: String, opis: String, modifier: Modifier = Modifier, podpis: String? = null, on: Boolean = true, enabled: Boolean = true, nowe: Int = 0, ic: Dp = 26.dp, naIkonie: (@Composable BoxScope.(Color) -> Unit)? = null, f: () -> Unit) { val k = Zi.k; val fg = if (!enabled) k.muted.copy(alpha = .5f) else if (on) naTle(k.accent) else k.fg
    Box(modifier.rog().background(if (on && enabled) k.accent else k.panel).dotyk(null, enabled, tlo = Color.Black.copy(alpha = .22f), onClick = f).semantics { contentDescription = opis + if (nowe > 0) ", nowe: $nowe" else "" }, Alignment.Center) {
        Column(Modifier.padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) { Box { Ikona(ikona, ic, fg); naIkonie?.invoke(this, fg) }; if (podpis != null) T(podpis, size = 13.5.sp, w = FontWeight.Medium, color = fg, align = TextAlign.Center, max = 2, lh = 1.2f) }
        if (nowe > 0) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).rog(Rog.maly).background(Color(0xFFC62828)).padding(5.dp, 1.dp)) { T("$nowe", size = 11.5.sp, w = FontWeight.Bold, color = Color.White, lh = 1.2f) } } }

// ---- wybór kursu

private class Pasuje(val linie: List<Route> = emptyList(), val br: List<Pair<Route, PlanBrygad.Brygada>> = emptyList(), val info: String? = null)
private val LB = Regex("^([A-Za-z0-9-]+?)\\s*[/.-]\\s*(\\w+)$")
/** wpisany numer: linie o takim początku albo brygada („8/3”) */
private fun Miasto.pasuje(t0: String): Pasuje { val t = t0.trim(); if (t.isEmpty()) return Pasuje(); val linie = ix.routes.filter { inCity(it, kod) }; val l = linie.filter { it.n.startsWith(t, true) }.sortedWith(compareBy<Route> { it.n.length }.thenBy(Natural) { it.n }).take(12); if (l.isNotEmpty()) return Pasuje(l)
    val g = LB.find(t) ?: return Pasuje(info = "Nie ma takiej linii."); val r = linie.firstOrNull { it.n.equals(g.groupValues[1], true) } ?: return Pasuje(info = "Nie ma takiej linii."); if (r.op !in PlanBrygad.ZRODLA) return Pasuje(info = "Przewoźnik tej linii nie udostępnia brygad.")
    val p = runCatching { brygady(r, clock.today()) }.getOrNull() ?: return Pasuje(info = "Brak danych o brygadach na dziś."); val b = p.szukaj(r.n, g.groupValues[2]) ?: return Pasuje(info = "Nie ma takiej brygady dziś."); return Pasuje(br = listOf(r to b)) }

@Composable
private fun WyborMk(s: Stan, m: Miasto, q: Komputer) = BoxWithConstraints(Modifier.fillMaxSize()) { val poziom = maxWidth > maxHeight; val lin = q.linia?.takeIf { m.ix.byId[it.id] != null }; val br = q.brygada; val dzis = m.clock.today(); var bezBr by rememberSaveable(lin?.id) { mutableStateOf(false) }
    val brygady by liczone(m, lin?.id, dzis) { lin?.let { m.brygady(it, dzis)?.linii(it.n) }.orEmpty() }; val lb = brygady?.getOrNull(); val wolno = q.ust.free; val krok = if (lin == null) 0 else if (br != null) 2 else if (lb == null) -1 else if (lb.isNotEmpty() && !bezBr) 1 else 2
    val wstecz = { if (br != null) { q.brygada = null; if ('/' in q.wpis) q.linia = null } else if (krok == 2 && bezBr) bezBr = false else q.linia = null }; BackHandler(lin != null) { wstecz() }
    val tresc: @Composable (Modifier) -> Unit = { mod -> Column(mod) { when (krok) { 0 -> WynikiLinii(m, q); 1 -> Brygady(q, lb.orEmpty(), wolno) { bezBr = true }; 2 -> if (br != null) KursyBrygady(m, q, br) else KursyLinii(m, q, lin!!); else -> Wczytywanie() } } }
    val naglowek: @Composable () -> Unit = { Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp).heightIn(min = 56.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { if (lin != null && br == null) Znak(lin, m.pal, 34.dp, stale = lin.n.length <= 4); Tytul(when { lin == null -> "mKomputer"; br != null -> "Brygada ${br.nazwa}"; krok == 1 -> "Wybierz brygadę"; else -> "Wybierz kurs" }, Modifier.weight(1f)); Przycisk(if (q.pelny) "pelny0" else "pelny", "Pełny ekran", on = q.pelny) { q.pelny = !q.pelny } } }
    if (poziom) Row(Modifier.fillMaxSize()) { Column(Modifier.weight(1.15f).fillMaxHeight()) { naglowek(); tresc(Modifier.weight(1f)) }; Spacer(Modifier.width(1.dp).fillMaxHeight().background(Zi.k.line)); Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp), Alignment.Center) { Column(Modifier.widthIn(max = 380.dp), Arrangement.spacedBy(8.dp)) { PoleNumeru(q); Klawiatura(q) } } }
    else Column(Modifier.fillMaxSize()) { naglowek(); if (lin != null) Box(Modifier.padding(16.dp, 0.dp, 16.dp, 10.dp)) { PoleNumeru(q) }; tresc(Modifier.weight(1f)); if (lin == null) Column(Modifier.padding(16.dp, 8.dp, 16.dp, 12.dp).widthIn(max = 420.dp).align(Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) { PoleNumeru(q); Klawiatura(q) } } }

@Composable
private fun PoleNumeru(q: Komputer) { val k = Zi.k; Box(Modifier.fillMaxWidth().height(52.dp).rog().background(k.bg).ramka(if (q.linia == null) k.accent else k.line, if (q.linia == null) 2.dp else 1.dp).then(if (q.linia != null) Modifier.dotyk("Zmień numer") { q.linia = null; q.brygada = null } else Modifier).semantics { contentDescription = if (q.wpis.isEmpty()) "Linia lub brygada" else "Numer linii lub brygady: ${q.wpis}" }, Alignment.Center) { if (q.wpis.isEmpty()) T("Linia lub brygada", size = 17.sp, color = k.muted) else T(q.wpis, size = 22.sp, w = FontWeight.Bold) } }

/** klawisze ekranowe: duże, do obsługi w pojeździe */
@Composable
private fun Klawiatura(q: Komputer) { val k = Zi.k; var abc by rememberSaveable { mutableStateOf(false) }; val o = 5.dp
    fun pisz(t: String) { q.linia = null; q.brygada = null; q.wpis = t.take(10) }
    @Composable fun RowScope.klawisz(t: String?, ikona: String?, opis: String, g: Boolean, f: () -> Unit) = Box(Modifier.weight(1f).height(if (abc) 46.dp else 54.dp).rog().background(if (g) k.accent else k.panel).dotyk(opis, tlo = Color.Black.copy(alpha = .2f), onClick = f).semantics { contentDescription = opis }, Alignment.Center) { val c = if (g) naTle(k.accent) else k.fg; if (ikona != null) Ikona(ikona, 26.dp, c) else T(t!!, size = if (abc && !g) 18.sp else 22.sp, w = FontWeight.Bold, color = c) }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(o)) { (if (abc) listOf("1234567890", "QWERTYUIOP", "ASDFGHJKL/", "ZXCVBNM-") else listOf("123", "456", "789", "-0/")).forEach { w -> Row(horizontalArrangement = Arrangement.spacedBy(if (abc) 3.dp else o)) { w.forEach { z -> klawisz("$z", null, "$z", false) { pisz(q.wpis + z) } } } }
        Row(horizontalArrangement = Arrangement.spacedBy(o)) { klawisz(if (abc) "123" else "ABC", null, if (abc) "Cyfry" else "Litery", true) { abc = !abc }; klawisz(null, "usun", "Wyczyść", true) { pisz("") }; klawisz(null, "cofnij", "Usuń znak", true) { pisz(q.wpis.dropLast(1)) } } } }

/** wiersz do wyboru: szare tło, duże pole dotyku; najbliższy – z paskiem w kolorze akcentu */
@Composable
private fun WierszMk(modifier: Modifier = Modifier, przygas: Boolean = false, blisko: Boolean = false, tresc: @Composable RowScope.() -> Unit, f: () -> Unit) { val k = Zi.k; Row(modifier.padding(horizontal = 16.dp, vertical = 2.dp).fillMaxWidth().rog().background(k.panel).drawBehind { if (blisko) drawRect(k.accent, Offset.Zero, Size(4.dp.toPx(), size.height)) }.dotyk(onClick = f).heightIn(min = 54.dp).graphicsLayer { alpha = if (przygas) .5f else 1f }.padding(14.dp, 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically, tresc) }

@Composable
private fun WynikiLinii(m: Miasto, q: Komputer) { val w by liczone(m, q.wpis) { m.pasuje(q.wpis) }; var ost by remember { mutableStateOf(Pasuje()) }; w?.getOrNull()?.let { ost = it }; val x = if (q.wpis.isBlank()) Pasuje() else ost
    if (x.info != null) Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { T(x.info, size = 16.sp, w = FontWeight.Medium, align = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    LazyColumn(Modifier.fillMaxSize()) { items(x.linie, { it.id }) { r -> WierszMk(tresc = { Znak(r, m.pal, 36.dp, stale = r.n.length <= 4); T(r.ends.distinct().joinToString(" – "), Modifier.weight(1f), 16.sp, max = 2); Ikona("prawo", 15.dp, Zi.k.muted) }) { q.wpis = r.n; q.brygada = null; q.linia = r } }
        items(x.br) { (r, b) -> WierszMk(tresc = { Znak(r, m.pal, 36.dp, stale = r.n.length <= 4); T("Brygada ${b.nazwa}", Modifier.weight(1f), 16.sp, FontWeight.Medium); T(godziny(b), size = 16.sp); Ikona("prawo", 15.dp, Zi.k.muted) }) { q.linia = r; q.brygada = b } } } }
private fun godziny(b: PlanBrygad.Brygada) = BoardTime.clock(b.od.toDouble()) + " – " + BoardTime.clock(b.do_.toDouble())

@Composable
private fun Brygady(q: Komputer, l: List<PlanBrygad.Brygada>, wolno: Boolean, bez: () -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) { val k = Zi.k; val n = (maxWidth / 124.dp).toInt().coerceIn(2, 6)
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { items(l.chunked(n)) { w -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { w.forEach { b -> Column(Modifier.weight(1f).rog().background(k.panel).dotyk { q.brygada = b }.padding(6.dp, 11.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) { T(b.nazwa, size = 18.sp, w = FontWeight.Bold, max = 1); T(godziny(b), size = 14.sp, max = 1) } }; repeat(n - w.size) { Spacer(Modifier.weight(1f)) } } }
        if (wolno) item { PrzyciskT("Kursy bez brygady", Modifier.padding(top = 10.dp).fillMaxWidth(), glowny = false, onClick = bez) } } }

/** lista od razu przewinięta do najbliższego kursu */
@Composable
private fun ListaKursow(ile: Int, blisko: Int, klucz: Any?, tresc: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) { val st = rememberLazyListState(); val pol = with(LocalDensity.current) { (maxHeight / 2 - 40.dp).roundToPx() }; LaunchedEffect(klucz, ile) { if (blisko > 0) st.scrollToItem(blisko, -pol) }; LazyColumn(Modifier.fillMaxSize(), st, PaddingValues(bottom = 20.dp), content = tresc) }

@Composable
private fun KursyLinii(m: Miasto, q: Komputer, r: Route) { val l by liczone(m, r.id) { val x = Bieg.kursyDnia(m.bo, r); if (x.isEmpty()) m.z.line(r); x }; val teraz = m.clock.nowM(); val w = l ?: return Wczytywanie(); if (w.isFailure) return Pusto("Brak połączenia z internetem", "Tego rozkładu nie ma jeszcze w telefonie.", "uwaga"); val k = w.getOrThrow(); if (k.isEmpty()) return Pusto("Brak kursów", "Linia nie kursuje dzisiaj.", "nav_tt")
    class E(val run: Run?, val cel: String); val e = remember(k) { k.groupBy { it.di }.flatMap { (_, x) -> listOf(E(null, m.tt.name(x[0].d, x[0].ps.last()))) + x.map { E(it, m.tt.name(it.d, it.ps.last())) } } }; val bl = e.indexOfFirst { it.run != null && it.run.t0 + it.run.off[0] >= teraz - 1 }
    ListaKursow(e.size, bl, r.id) { itemsIndexed(e) { i, x -> val run = x.run; if (run == null) T("Kierunek: ${x.cel}", Modifier.padding(16.dp, if (i == 0) 4.dp else 18.dp, 16.dp, 6.dp).semantics { heading() }, 15.5.sp, FontWeight.Medium) else { val t = (run.t0 + run.off[0]).toDouble(); WierszMk(przygas = t < teraz - 1, blisko = i == bl, tresc = { T(BoardTime.clock(t), Modifier.width(54.dp), 17.sp, FontWeight.Bold, max = 1); T("${m.tt.name(run.d, run.ps[0])} – ${x.cel}", Modifier.weight(1f), 15.5.sp, max = 2) }) { q.zacznij(m, run, null) } } } } }

@Composable
private fun KursyBrygady(m: Miasto, q: Komputer, b: PlanBrygad.Brygada) { val teraz = m.clock.nowM(); val z = rememberCoroutineScope(); var brak by remember(b) { mutableStateOf<PlanBrygad.KursB?>(null) }; val bl = b.kursy.indexOfFirst { it.przyj >= teraz - 1 }
    ListaKursow(b.kursy.size, bl, b.nazwa) { itemsIndexed(b.kursy) { i, t -> val r = m.poNumerze(t.linia); Column { WierszMk(przygas = t.przyj < teraz - 1, blisko = i == bl, tresc = { T(BoardTime.clock(t.od.toDouble()), Modifier.width(54.dp), 17.sp, FontWeight.Bold, max = 1); if (r != null) Znak(r, m.pal, 30.dp, stale = r.n.length <= 4) else T(t.linia, size = 15.sp, w = FontWeight.Bold); T("${t.z} – ${t.dokad}", Modifier.weight(1f), 15.5.sp, max = 2) }) { z.launch { val x = withContext(Dispatchers.IO) { runCatching { m.kursBrygady(t, m.clock.today()) }.getOrNull() }; if (x == null) brak = t else q.zacznij(m, x, b.nazwa) } }
        if (brak === t) Row(Modifier.padding(16.dp, 6.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) { Ikona("uwaga", 18.dp, Zi.k.alert); T("Tego kursu nie ma w rozkładzie linii.", size = 15.sp) } } } } }

// ---- jazda

@Composable
private fun JazdaMk(s: Stan, m: Miasto, q: Komputer, b: Bieg) = BoxWithConstraints(Modifier.fillMaxSize()) { val k = Zi.k; val c = LocalContext.current; val poziom = maxWidth > maxHeight || maxWidth >= 840.dp; val gs = (if (poziom) minOf(maxWidth * .024f, maxHeight * .046f).coerceIn(15.dp, 40.dp) else (maxWidth * .047f).coerceIn(16.dp, 30.dp)) * q.wyglad.skala; val dn = LocalDensity.current
    fun sz(f: Float) = with(dn) { (gs * f).toSp() }
    var teraz by remember(m) { mutableDoubleStateOf(m.clock.nowM()) }; CoCzas(500, m) { teraz = m.clock.nowM() }; val na = naTle(k.accent); val panel = q.panel
    val pow = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { KomputerWTle.sprawdz(s) }; val oPow = { if (Build.VERSION.SDK_INT >= 33 && !Powiadomienia.zgoda(c) && !s.prefs.getBoolean("pytanoPowMk", false)) { s.prefs.edit().putBoolean("pytanoPowMk", true).apply(); pow.launch(Manifest.permission.POST_NOTIFICATIONS) } else KomputerWTle.sprawdz(s) }
    val gps = zgodaNaPolozenie { oPow() }; val mik = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) q.mik(true) }; LaunchedEffect(Unit) { gps() }
    BackHandler(panel != null || q.pelny) { if (panel != null) q.panel = panel.wyzej else q.pelny = false }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(k.accent).padding(gs * .6f, gs * .4f), Arrangement.spacedBy(gs * .6f), Alignment.CenterVertically) { val okr = okragly(b.r) || b.r.t == "rail"; Box(Modifier.clip(if (okr) CircleShape else RoundedCornerShape(gs * 1.9f * Rog.ZNAK + 2.dp)).background(Color.White).padding(2.dp)) { Znak(b.r, m.pal, gs * 1.9f, stale = b.r.n.length <= 4) }
            T(q.cel(b).uppercase(), Modifier.weight(1f).semantics { heading(); contentDescription = "Kierunek: ${q.cel(b)}" }, sz(1.08f), FontWeight.Bold, na, max = 2, lh = 1.15f); if (q.zmienione) Ikona("objazd", gs * 1.4f, na, opis = "Zmiana trasy"); val nr = "${b.j + 1}/${b.last + 1}"; val d = m.clock.today().let { java.time.LocalDate.ofEpochDay(it.toLong()) }
            if (poziom) T(nr, Modifier.rog().ramka(na).padding(gs * .4f, gs * .2f).semantics { contentDescription = "Przystanek ${b.j + 1} z ${b.last + 1}" }, sz(.75f), FontWeight.Bold, na, max = 1); Column(horizontalAlignment = Alignment.End) { T(zegar(teraz), size = sz(.92f), w = FontWeight.Bold, color = na, max = 1, lh = 1.2f); T(if (poziom) "%02d.%02d.%d".format(d.dayOfMonth, d.monthValue, d.year) else nr, size = sz(if (poziom) .58f else .75f), w = FontWeight.Medium, color = na, max = 1, lh = 1.2f) } }
        Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(4.dp).background(k.line)) { Box(Modifier.fillMaxHeight().fillMaxWidth(if (b.last > 0) b.p / (2f * b.last) else 1f).background(k.accent)) }
        Box(Modifier.weight(1f).fillMaxWidth()) { if (panel != null) PanelKomputera(s, m, q, b, panel, { if (q.mikrofon) q.mik(false) else if (c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) q.mik(true) else mik.launch(Manifest.permission.RECORD_AUDIO) })
            else if (poziom) Row(Modifier.fillMaxSize()) { MapkaMk(m, q, b, teraz, Modifier.weight(1f).fillMaxHeight()); PrzystankiMk(q, b, gs, Modifier.weight(2f).fillMaxHeight()) }
            else BoxWithConstraints { val h = (maxHeight * .32f).coerceIn(110.dp, 420.dp); Column { MapkaMk(m, q, b, teraz, Modifier.fillMaxWidth().height(h)); PrzystankiMk(q, b, gs, Modifier.fillMaxWidth().weight(1f)) } } }
        Stopka(s, q, b, m, teraz, poziom, gps) } }

/** godzina z sekundami */ private fun zegar(t: Double): String { val x = Math.floorMod(Math.floor(t * 60).toInt(), 86400); return "%d:%02d:%02d".format(x / 3600, x / 60 % 60, x % 60) }

@Composable
private fun Stopka(s: Stan, q: Komputer, b: Bieg, m: Miasto, teraz: Double, poziom: Boolean, gps: () -> Unit) { val k = Zi.k; val c = LocalContext.current; val sp = teraz - b.t(b.j); val tlo = if (sp * 60 > 90) Color(0xFFC62828) else if (sp * 60 < -60) Color(0xFF1565C0) else k.panel; val fg = if (tlo == k.panel) k.fg else Color.White
    val dane: @Composable (Modifier) -> Unit = { mod -> Row(mod.fillMaxHeight().background(k.panel).padding(horizontal = 12.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { listOfNotNull("Brygada" to (b.brygada ?: "–"), "Kierowca" to (s.konta.konto?.o?.get("emp")?.takeIf { it.isJsonPrimitive }?.asString ?: "–"), q.pojazd.takeIf { it.isNotEmpty() }?.let { "Pojazd" to it }).forEach { (t, v) -> Column { T(t, size = 11.5.sp, color = k.muted, max = 1, lh = 1.2f); T(v, size = 16.sp, w = FontWeight.Bold, max = 1, lh = 1.2f) } } } }
    val opoz: @Composable () -> Unit = { Box(Modifier.widthIn(min = 96.dp).fillMaxHeight().background(tlo).padding(horizontal = 14.dp).semantics { contentDescription = (if (sp >= 0) "Opóźnienie " else "Przed czasem ") + Meldunek.spoznienie(sp).drop(1) }, Alignment.Center) { T(Meldunek.spoznienie(sp), size = 21.sp, w = FontWeight.Bold, color = fg, max = 1) } }
    val przyciski: @Composable (Modifier) -> Unit = { mod -> val panel = q.panel
        fun otworz(p: PanelMk) { q.panel = if (panel == p) null else p }
        PrzyciskMk("mk_menu", "Menu", mod) { otworz(PanelMk.MENU) }; if (WIADOMOSCI_SA) PrzyciskMk("wiadomosci", "Wiadomości od administratora", mod, nowe = s.konta.nowe) { otworz(PanelMk.WIADOMOSCI) }
        PrzyciskMk("mk_linia", "Zapowiedź linii i kierunku", mod, naIkonie = { f -> Box(Modifier.align(Alignment.BottomEnd).offset(5.dp, 4.dp).rog(3.dp).background(k.accent).ramka(f, 1.2.dp, 3.dp).padding(3.dp, 0.dp)) { T(b.r.n.takeIf { it.length <= 3 } ?: b.r.n.take(2), size = 8.5.sp, w = FontWeight.Bold, color = f, lh = 1.25f) } }) { q.zapowiedzLinie() }
        PrzyciskMk("mk_komunikat", "Komunikaty specjalne", mod, enabled = q.ust.spec) { otworz(PanelMk.KOMUNIKATY) }; if (q.mikrofon) PrzyciskMk("mikrofon", "Wyłącz mikrofon", mod) { q.mik(false) } }
    val sat: @Composable () -> Unit = { val ok = q.gpsOk(); var tip by remember { mutableStateOf(false) }; val op = if (ok) "GPS ±${Math.round(q.fix!!.dokl)} m" else "Brak sygnału GPS"; Box(Modifier.size(52.dp).semantics { contentDescription = op }.dotyk { if (!maZgode(c)) gps() else tip = true }, Alignment.Center) { Ikona("satelita", 24.dp); Box(Modifier.align(Alignment.BottomEnd).padding(9.dp).size(10.dp).clip(CircleShape).background(if (ok) Color(0xFF2E9E44) else Color(0xFFD32F2F))); if (tip) Podpowiedz(op) { tip = false } } }
    if (poziom) Row(Modifier.fillMaxWidth().padding(6.dp).height(54.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { przyciski(Modifier.width(62.dp).fillMaxHeight()); sat(); dane(Modifier.weight(1f)); opoz() }
    else Column(Modifier.fillMaxWidth().padding(6.dp), Arrangement.spacedBy(6.dp)) { Row(Modifier.height(46.dp), Arrangement.spacedBy(6.dp)) { dane(Modifier.weight(1f)); opoz() }; Row(Modifier.height(54.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { przyciski(Modifier.weight(1f).fillMaxHeight()); sat() } } }

/** najwięcej przystanków za obecnym albo następnym – jak na stronie (dawniej 8: na tablecie było ich za dużo) */ private const val MK_DALSZYCH = 4
/** Przystanki od najdalszego u góry: obecny albo następny większy, pod nim poprzedni. Minięcie przystanku przesuwa całą listę naraz. */
@Composable
private fun PrzystankiMk(q: Komputer, b: Bieg, gs: Dp, modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds().semantics { contentDescription = "Trasa kursu" }) { val k = Zi.k; val wiekszy = .4f; val n = (maxHeight / maxOf(gs * 2.35f, 44.dp) - 2 - wiekszy).toInt().coerceIn(1, MK_DALSZYCH); val h = maxHeight / (n + 2 + wiekszy); val dn = LocalDensity.current; val j = b.j
    // miejsce i wysokość wiersza zależą płynnie od [a] (obecny przystanek, w ruchu – ułamek), więc cała lista sunie razem, a powiększenie przechodzi z wiersza na wiersz
    val a = remember(b.ids) { Animatable(j.toFloat()) }; var ost by remember(b.ids) { mutableIntStateOf(j) }; LaunchedEffect(b.ids, j) { if (kotlin.math.abs(a.value - j) > n + 1) a.snapTo((j - (n + 1) * kotlin.math.sign(j - a.value)).toFloat()); a.animateTo(j.toFloat(), tween(750, easing = CubicBezierEasing(.22f, .8f, .24f, 1f))); ost = j }
    fun duzy(i: Int) = maxOf(0f, 1 - kotlin.math.abs(i - a.value))
    fun dol(i: Int): Float { val x = a.value; val c = kotlin.math.floor(x).toInt(); return n + 1 + wiekszy - (i - x) - wiekszy * (if (i <= c) 0f else if (i == c + 1) 1 - (x - c) else 1f) }
    fun sz(f: Float) = with(dn) { (gs * f).toSp() }
    val ciemny = lerp(k.accent, Color.Black, .2f); val ox = gs * 1.05f
    Box(Modifier.fillMaxSize()) { for (i in minOf(b.last, maxOf(j, minOf(ost, j + n + 1)) + n + 1) downTo maxOf(0, minOf(j, maxOf(ost, j - n - 1)) - 1)) key(i) { val ten = i == j; val byl = i < j; val s = b.st[i]; val fg = if (ten) naTle(ciemny) else if (byl) k.muted else k.fg; val t = BoardTime.clock(b.t(i))
        Row(Modifier.layout { m, w -> val wys = (h.toPx() * (1 + wiekszy * duzy(i))).roundToInt(); val p = m.measure(androidx.compose.ui.unit.Constraints.fixed(w.maxWidth, wys)); layout(w.maxWidth, w.maxHeight) { p.place(0, (dol(i) * h.toPx()).roundToInt() - wys) } }.padding(start = 3.dp, end = 3.dp, bottom = 3.dp).background(if (ten) ciemny else if (byl) k.bg else k.panel).dotyk { q.dotknij(i) }.semantics { contentDescription = "$t ${s.name}" + (if (ten) if (b.stoi) ", obecny przystanek" else ", następny przystanek" else ""); selected = ten }.drawBehind { val x = ox.toPx(); val g = gs.toPx() * .24f; val sr = size.height / 2; val z = 3.dp.toPx(); val przed = if (byl) k.grey else k.accent
            if (i < b.last) drawRect(if (byl) k.grey else k.accent, Offset(x - g / 2, -z), Size(g, sr + z)); if (i > 0) drawRect(if (i <= j) k.grey else k.accent, Offset(x - g / 2, sr), Size(g, size.height - sr + z))
            val r = gs.toPx() * if (ten) .42f else .32f; drawCircle(Color(0xFF14171A), r + 1.8.dp.toPx() + r * .2f, Offset(x, sr)); drawCircle(Color.White, r, Offset(x, sr)) }.padding(start = ox + gs * .85f, end = 10.dp), Arrangement.spacedBy(gs * .45f), Alignment.CenterVertically) {
            T(t, size = sz(if (ten) .98f else .82f), color = fg, max = 1); T(s.name.uppercase(), Modifier.weight(1f, false), sz(if (ten) 1.02f else if (byl) .74f else .84f), if (byl) FontWeight.Normal else FontWeight.Bold, fg, max = 2, lh = 1.12f); if (!byl && b.ids[i] in b.zadanie) Ikona("zadanie", gs * .9f, fg, opis = "Na żądanie"); Spacer(Modifier.weight(.001f)); s.pole?.takeIf { it.isNotEmpty() }?.let { Slupek(it, b.r.t == "rail", fg, gs.value * .72f) } } } } }

// ---- panele

@Composable
private fun PanelKomputera(s: Stan, m: Miasto, q: Komputer, b: Bieg, p: PanelMk, mik: () -> Unit) = Column(Modifier.fillMaxSize().background(Zi.k.bg).semantics { paneTitle = p.tytul }) { val k = Zi.k
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) { T(p.tytul, Modifier.weight(1f).semantics { heading() }, 18.sp, FontWeight.Bold, max = 3); Przycisk("zamknij", "Zamknij", size = 48.dp) { q.panel = p.wyzej } }
    @Composable fun lista(tresc: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 16.dp), content = tresc)
    @Composable fun pod(t: String) = T(t, Modifier.padding(16.dp, 14.dp, 16.dp, 8.dp), 15.5.sp, FontWeight.Medium)
    when (p) { PanelMk.MENU -> { val u = q.ust; class Kaf(val ik: String, val t: String, val on: Boolean = true, val f: () -> Unit)
            Kafelki(listOfNotNull(Kaf("mk_zmien", "Zmień kurs") { q.zmienKurs() }, Kaf("mk_koniec", "Wymelduj") { q.wymelduj() }, if (u.mic) Kaf("mikrofon", "Mikrofon", q.mikrofon) { q.panel = null; mik() } else null, if (u.spec) Kaf("mk_komunikat", "Komunikaty specjalne") { q.panel = PanelMk.KOMUNIKATY } else null, Kaf("objazd", "Zmiana trasy") { q.panel = PanelMk.TRASA }, if (u.voice) Kaf(if (q.glos) "glos" else "glos0", if (q.glos) "Zapowiedzi: wł." else "Zapowiedzi: wył.", q.glos) { q.przelaczGlos() } else null, Kaf(if (q.pelny) "pelny0" else "pelny", "Pełny ekran", q.pelny) { q.pelny = !q.pelny; q.panel = null }, Kaf("mk_pojazd", "Pojazd") { q.panel = PanelMk.POJAZD }, Kaf("ustawienia", "Ustawienia") { q.panel = PanelMk.USTAWIENIA }).map { x -> { mo: Modifier -> PrzyciskMk(x.ik, x.t, mo, x.t, x.on, f = x.f) } }) }
        PanelMk.USTAWIENIA -> Kafelki(listOf({ mo -> PrzyciskMk("glos", "Zapowiedzi", mo, "Zapowiedzi") { q.panel = PanelMk.ZAPOWIEDZI } }, { mo -> PrzyciskMk("wyglad", "Wygląd", mo, "Wygląd") { q.panel = PanelMk.WYGLAD } }))
        PanelMk.WIADOMOSCI -> TrescWiadomosci(s)
        PanelMk.KOMUNIKATY -> lista { q.ust.komunikaty.forEach { t -> WierszMk(tresc = { T(q.tresc(t), Modifier.weight(1f), 16.sp) }) { q.komunikat(t); q.panel = null } } }
        PanelMk.TRASA -> lista { val adm = q.trasaAdm; listOf(1 to "Zmiana trasy", 2 to PanelMk.KRANIEC.tytul, 4 to PanelMk.OBJAZD4.tytul, 5 to PanelMk.OBJAZD5.tytul, 3 to "Zmiana trasy ze zmianą zapowiedzi").forEach { (nr, t) -> if (nr == 3 && adm == null) return@forEach; val on = q.zmiana?.k == nr
            WierszMk(Modifier.semantics { selected = on }, blisko = on, tresc = { Box(Modifier.size(22.dp).rog(Rog.maly).background(if (on) k.accent else k.bg).ramka(if (on) k.accent else k.grey, 1.5.dp, Rog.maly), Alignment.Center) { if (on) Ikona("zaznacz", 14.dp, naTle(k.accent)) }; Column(Modifier.weight(1f)) { T(t, size = 16.sp, w = if (on) FontWeight.Medium else FontWeight.Normal); if (on) q.zmiana?.kraniec?.let { T("Nowy kraniec: $it", size = 15.sp) } } }) { if (on) q.zmienTrase(null) else when (nr) { 2 -> q.panel = PanelMk.KRANIEC; 4 -> q.panel = PanelMk.OBJAZD4; 5 -> q.panel = PanelMk.OBJAZD5; else -> q.zmienTrase(ZmianaTrasy(nr)) } } } }
        PanelMk.KRANIEC -> { val x = b.orig ?: b; val l = remember(x.ids) { val z = x.st[0]; m.ix.stops.values.filter { Math.abs(it.lat - z.lat) < .3 && Math.abs(it.lon - z.lon) < .5 && it.name.isNotEmpty() }.map { it.name }.distinct().sortedWith(PO_POLSKU) }; Wyszukaj(l, "Przystanek") { q.zmienTrase(ZmianaTrasy(2, it)); q.panel = PanelMk.TRASA } }
        PanelMk.OBJAZD4, PanelMk.OBJAZD5 -> Objazd(m, q, b.orig ?: b, b, p == PanelMk.OBJAZD4)
        PanelMk.POJAZD -> Column(Modifier.padding(16.dp, 4.dp).widthIn(max = 420.dp), Arrangement.spacedBy(8.dp)) { var v by remember { mutableStateOf(TextFieldValue(q.pojazd)) }; val f = LocalFocusManager.current; T("Numer pojazdu", size = 15.5.sp, w = FontWeight.Medium); PoleT(v, { if (it.text.length <= 12) { v = it; q.pojazd = it.text } }, "Numer pojazdu", Modifier.fillMaxWidth(), KeyboardType.Number); PrzyciskT("Gotowe", Modifier.fillMaxWidth()) { f.clearFocus(); q.panel = null } }
        PanelMk.ZAPOWIEDZI -> lista { val u = q.ust; if (!u.ann) Row(Modifier.padding(16.dp, 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { Ikona("info", 20.dp); T("Ustawienia zapowiedzi określa administrator.", size = 15.5.sp) }
            fun wart(l: List<Pair<String, String>>, x: String) = l.firstOrNull { it.first == x }?.second ?: x
            val gl = listOf("m" to "Męski", "f" to "Żeński"); val gg = remember { gongi() }; val je = remember { listOf("auto" to "Według miasta") + MkUstawienia.JEZYKI.map { it to nazwaJezyka(it) } }
            if (u.ann) { val mo = Modifier.padding(horizontal = 16.dp); pod("Głos"); Wybor(gl, q.zap("voice"), mo) { q.ustawZap("voice", it) }; pod("Język zapowiedzi"); Lista(je.map { it.second }, wart(je, q.zap("lang")), mo.fillMaxWidth(), "Język zapowiedzi") { n -> q.ustawZap("lang", je.first { it.second == n }.first) }; pod("Gong"); Lista(gg.map { it.second }, wart(gg, q.zap("gong")), mo.fillMaxWidth(), "Gong") { n -> q.ustawZap("gong", gg.first { it.second == n }.first) } }
            else { Wartosc("Głos", wart(gl, q.zap("voice"))); Kreska(); Wartosc("Język zapowiedzi", wart(je, q.zap("lang"))); Kreska(); Wartosc("Gong", wart(gg, q.zap("gong"))) }; Spacer(Modifier.height(10.dp)); val an = "Dworce, stacje i lotnisko także po angielsku"; if (MK_ADM) Wartosc(an, if (u.en) "Tak" else "Nie") else { val jz = remember { MkUstawienia.JEZYKI.map { it to nazwaJezyka(it) } }; Przelacznik(an, u.en) { q.ustawZap("en", it.toString()) }; pod("Drugi język"); Lista(jz.map { it.second }, wart(jz, u.l2 ?: "en"), Modifier.padding(horizontal = 16.dp).fillMaxWidth(), "Drugi język") { n -> q.ustawZap("l2", jz.first { it.second == n }.first) } } }
        PanelMk.WYGLAD -> lista { val w = q.wyglad; val mo = Modifier.padding(horizontal = 16.dp); pod("Motyw"); Wybor(listOf("page" to "Jak aplikacja", "light" to "Jasny", "dark" to "Ciemny"), w.motyw, mo) { q.wyglad = w.z("th", it) }; pod("Wielkość tekstu"); Wybor(listOf("s" to "Mniejsza", "m" to "Standardowa", "l" to "Większa"), w.tekst, mo) { q.wyglad = w.z("sz", it) }; pod("Kolor akcentu")
            AKCENTY.forEach { (v, t) -> Row(Modifier.fillMaxWidth().background(if (w.akcent == v) k.panel else k.bg).dotyk(role = Role.RadioButton) { q.wyglad = w.z("ac", v) }.semantics { selected = w.akcent == v }.heightIn(min = 48.dp).padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { Box(Modifier.size(22.dp).background(if (v.startsWith("#")) kolorHex(v) else if (v == "line") kolorHex(kolorNaMapie(b.r, m.pal)) else s.konta.akcent ?: k.accent)); T(t, Modifier.weight(1f), 16.sp, if (w.akcent == v) FontWeight.Medium else FontWeight.Normal); if (w.akcent == v) Ikona("zaznacz", 17.dp) } } } } }

private val AKCENTY = listOf("mode" to "Kolor trybu", "line" to "Kolor linii", "#2e7d32" to "Zielony", "#1565c0" to "Niebieski", "#c62828" to "Czerwony", "#ef6c00" to "Pomarańczowy", "#6a1b9a" to "Fioletowy", "#37474f" to "Grafitowy")
private val PO_POLSKU: Comparator<String> = java.text.Collator.getInstance(java.util.Locale.forLanguageTag("pl")).let { c -> Comparator { a, b -> c.compare(a, b) } }
fun nazwaJezyka(l: String) = java.util.Locale.forLanguageTag(l).getDisplayLanguage(java.util.Locale.forLanguageTag("pl")).replaceFirstChar { it.uppercase() }

/** kafelki w równych rzędach */
@Composable
private fun Kafelki(l: List<@Composable (Modifier) -> Unit>) = BoxWithConstraints(Modifier.fillMaxSize()) { val n = (maxWidth / 112.dp).toInt().coerceIn(2, 5); val w = (l.size + n - 1) / n; val h = ((maxHeight - 12.dp) / w - 6.dp).coerceIn(74.dp, 108.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp), Arrangement.spacedBy(6.dp)) { l.chunked(n).forEach { x -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { x.forEach { it(Modifier.weight(1f).height(h)) }; repeat(n - x.size) { Spacer(Modifier.weight(1f)) } } }; Spacer(Modifier.height(6.dp)) } }

/** pole i lista zawężana wpisywanym tekstem: najpierw nazwy, które się od niego zaczynają */
@Composable
private fun Wyszukaj(l: List<String>, opis: String, wlasne: Boolean = false, wybierz: (String) -> Unit) = Column { var v by remember { mutableStateOf(TextFieldValue()) }; val f = fold(v.text.trim()); val w = remember(l, f) { if (f.isEmpty()) l else l.filter { f in fold(it) }.sortedBy { if (fold(it).startsWith(f)) 0 else 1 } }.let { x -> if (wlasne && f.isNotEmpty() && x.none { fold(it) == f }) x + v.text.trim() else x }
    Box(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp)) { Pole(v, { v = it }, opis, akcja = { w.firstOrNull()?.let(wybierz) }) }; LazyColumn(Modifier.fillMaxSize()) { items(w.take(300)) { t -> WierszMk(tresc = { T(t, Modifier.weight(1f), 16.sp, max = 2) }) { wybierz(t) } } } }

/** Objazd po ulicach: początek, ulice i nowy kraniec albo miejsce powrotu; przystanki wyznacza sieć połączeń. */
@Composable
private fun Objazd(m: Miasto, q: Komputer, x: Bieg, b: Bieg, kraniec: Boolean) { val k = Zi.k; val z = rememberCoroutineScope(); val k0 = remember(x.ids) { x.ids.indexOf(b.ids[b.j]).coerceIn(0, x.last - 1) }; var a by remember { mutableIntStateOf(k0) }; var ulice by remember { mutableStateOf(emptyList<String>()) }; var cel by remember { mutableStateOf<String?>(null) }; var powrot by remember { mutableStateOf<Int?>(null) }; var pole by remember { mutableStateOf<String?>(null) }
    val g = if (m.kod in TRI_CITIES) "tri" else m.kod; val siec by liczone(m, x.r.id) { if (g !in SiecPolaczen.OBSZARY) null else { fun plik(n: String) = m.z.file(n)?.let { JsonParser.parseString(String(it, Charsets.UTF_8)).asJsonObject }
        val u = if (g == "tri") plik("ulice_tri.json") else null; plik("net_$g.json")?.let { SiecPolaczen(it, m.ix, SiecPolaczen.rodzaj(x.r), u) to u?.entrySet()?.mapNotNull { e -> e.value.takeIf { it.isJsonPrimitive }?.asString?.ifEmpty { null } }.orEmpty().distinct().sortedWith(PO_POLSKU) }?.takeIf { !it.first.pusta } } }
    BackHandler(pole != null) { pole = null }; val sp = siec; val sn = sp?.getOrNull(); if (sp == null) return Wczytywanie(); if (sn == null) return if (sp.isFailure) Pusto("Brak połączenia z internetem", ikona = "uwaga") else Pusto("Brak sieci połączeń dla tego miasta", ikona = "uwaga")
    when (pole) { "a" -> LazyColumn(Modifier.fillMaxSize()) { items((k0 until x.last).toList()) { i -> WierszMk(blisko = i == a, tresc = { T(x.st[i].name, Modifier.weight(1f), 16.sp) }) { a = i; if ((powrot ?: x.last + 1) <= i) powrot = null; if (cel != null && cel !in sn.first.osiagalne(x.ids[i])) cel = null; pole = null } } }
        "p" -> LazyColumn(Modifier.fillMaxSize()) { items((a + 1..x.last).toList()) { i -> WierszMk(blisko = i == powrot, tresc = { T(x.st[i].name, Modifier.weight(1f), 16.sp) }) { powrot = i; pole = null } } }
        "u" -> Wyszukaj(sn.second, "Ulica", true) { if (it !in ulice) ulice = ulice + it; pole = null }
        "k" -> { val o by liczone(x.ids, a) { sn.first.osiagalne(x.ids[a]) }; o?.getOrNull()?.let { l -> Wyszukaj(l, "Przystanek") { cel = it; pole = null } } ?: Wczytywanie() }
        else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { Wartosc("Początek objazdu", x.st[a].name) { pole = "a" }; Kreska(); ulice.forEach { u -> Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) { T("Ulica", size = 16.sp); T(u, Modifier.weight(1f), 16.sp, color = k.muted, align = TextAlign.End, max = 2); Przycisk("zamknij", "Usuń ulicę: $u", ic = 14.dp) { ulice = ulice - u } }; Kreska() }; Wartosc(if (ulice.isEmpty()) "Ulica" else "Następna ulica", "–") { pole = "u" }; Kreska()
            if (kraniec) Wartosc("Nowy kraniec", cel ?: "–") { pole = "k" } else Wartosc("Powrót na trasę", powrot?.let { x.st[it].name } ?: "–") { pole = "p" }; Kreska()
            if (if (kraniec) cel != null else powrot != null && ulice.isNotEmpty()) PrzyciskZeStanem("Zastosuj", "Trwa wyznaczanie trasy", Modifier.padding(16.dp).widthIn(max = 420.dp)) { val ps = withContext(Dispatchers.Default) { runCatching { sn.first.objazd(x, a, ulice, cel.takeIf { kraniec }, powrot.takeIf { !kraniec }) }.getOrNull() }; if (ps == null) "Nie udało się wyznaczyć trasy" to false else { q.zmienTrase(ZmianaTrasy(if (kraniec) 4 else 5, cel.takeIf { kraniec }, ps, ulice)); if (q.zmiana == null) "Nie udało się wyznaczyć trasy" to false else { q.panel = PanelMk.TRASA; "Zmieniono trasę" to true } } } } } }

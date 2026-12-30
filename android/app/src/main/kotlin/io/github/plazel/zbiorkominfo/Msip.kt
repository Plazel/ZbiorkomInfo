package io.github.plazel.zbiorkominfo

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** mSIP: wybór kursu z najbliższego przystanku, potem wyświetlacz jak w pojeździe – kierunek, kolejne przystanki, przesiadki, zapowiedzi. */
@Composable
fun MsipEkran(s: Stan, m: Miasto) = Box(Modifier.fillMaxSize().semantics { paneTitle = "mSIP" }) { val j = s.jazda.k; if (j == null) WyborKursu(s, m) else Wyswietlacz(s, s.jazda.m ?: m, j); if (s.jazda.bezGlosu) BrakGlosu("pl", { s.jazda.bezGlosu = false }) { s.jazda.mowa.zwolnij() } }

/** otwarcie mSIP z wybranym kursem (mapa, tablica) */
fun Stan.msip(m: Miasto, run: Run) { jazda.zacznij(m, run); nav.idzW(Sekcja.MSIP, null) }

@Composable
fun BrakGlosu(l: String, zamknij: () -> Unit, zwolnij: () -> Unit) { val c = LocalContext.current; val jez = remember(l) { java.util.Locale.forLanguageTag(l).getDisplayLanguage(java.util.Locale.forLanguageTag("pl")) }
    Okno(zamknij) { T(if (l == "pl") "Brak polskiego głosu" else "Brak głosu do zapowiedzi", size = 17.sp, w = FontWeight.Bold); T(if (l == "pl") "Zapowiedzi czyta głos zapisany w telefonie. W tym telefonie nie ma polskiego głosu – można go pobrać w ustawieniach syntezatora mowy." else "Zapowiedzi czyta głos zapisany w telefonie. Brakuje w nim języka: $jez. Głos można pobrać w ustawieniach syntezatora mowy."); Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.spacedBy(10.dp, Alignment.End)) { PrzyciskT("Zamknij", glowny = false, onClick = zamknij)
        PrzyciskT("Pobierz głos") { zamknij(); zwolnij(); if (runCatching { c.startActivity(Glos.instalacja().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) runCatching { c.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } } } } }

// ---- wybór kursu

private class Grupa(val st: StopSel, val m: Int?, val l: List<Przewodnik.Wybor>)

@Composable
private fun WyborKursu(s: Stan, m: Miasto) { val c = LocalContext.current; val k = Zi.k; val p = remember(m) { Przewodnik(m.live) }; var zgoda by remember { mutableStateOf(maZgode(c)) }; var blad by remember { mutableStateOf<String?>(null) }; var tu by remember(m.kod) { mutableStateOf<Polozenie?>(null) }; var ust by remember { mutableStateOf(false) }
    val wybrany = s.msipPrzystanek?.takeIf { it.city == m.kod }; var szukam by remember { mutableStateOf(true) }; var l by remember(m.kod, wybrany) { mutableStateOf<List<Grupa>?>(null) }; val prosba = zgodaNaPolozenie { zgoda = it; blad = if (it) null else "Aplikacja nie ma dostępu do położenia" }
    if (zgoda && wybrany == null) { val o = androidx.lifecycle.compose.LocalLifecycleOwner.current; LaunchedEffect(m.kod, blad) { if (blad != null) return@LaunchedEffect; if (!wlaczoneGps(c)) { blad = "Lokalizacja w telefonie jest wyłączona"; return@LaunchedEffect }
            launch { kotlinx.coroutines.delay(20000); if (tu == null) blad = "Nie udało się ustalić położenia" }
            o.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) { polozenia(c, 3000).collect { x -> val q = tu; if (q == null || distM(q.lat, q.lon, x.lat, x.lon) > 25) tu = x } } } }
    CoCzas(20000, m, wybrany, tu) { val x = tu; if (wybrany == null && x == null) return@CoCzas; szukam = true
        val r = withContext(Dispatchers.IO) { runCatching { if (wybrany != null) listOf(Grupa(wybrany, null, p.doWyboru(wybrany, 6, 3))) else { val b = m.search.near(x!!.lat, x.lon, 400.0, 6); b.take(1).map { Grupa(it.first, it.second, p.doWyboru(it.first, 6, 3)) } + b.drop(1).filter { it.second <= 300 }.take(3).map { Grupa(it.first, it.second, p.doWyboru(it.first, 4, 0)) } } }.getOrNull() }
        if (r != null) l = r; szukam = false; if (wybrany == null && r.isNullOrEmpty() && x != null) s.inneMiasto.jest(x) }
    Column(Modifier.fillMaxSize()) { Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp, 6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Tytul("Wybierz kurs", Modifier.weight(1f)); Przycisk("namierz", "Najbliższy przystanek", on = wybrany == null && tu != null) { s.msipPrzystanek = null; blad = null; prosba() }; Przycisk("ustawienia", "Ustawienia mSIP") { ust = true } }
        val g = l; val pelne = g?.filter { it.l.isNotEmpty() }
        when { wybrany == null && (!zgoda || blad != null) -> Srodek(Modifier.weight(1f)) { Pusto(blad ?: "Odjazdy z najbliższego przystanku", ikona = if (blad != null) "uwaga" else "namierz") { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { PrzyciskT(if (zgoda) "Spróbuj ponownie" else "Najbliższy") { if (zgoda && !wlaczoneGps(c)) runCatching { c.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }; blad = null; prosba() }; PrzyciskT("Wyszukaj", glowny = false) { s.szukanie.otworz() } } } }
            g == null -> Srodek(Modifier.weight(1f)) { Trwa(if (wybrany == null && tu == null) "Trwa ustalanie położenia" else "Trwa wczytywanie odjazdów") }
            g.isEmpty() -> Srodek(Modifier.weight(1f)) { Pusto("Nie znaleziono przystanku w pobliżu", ikona = "uwaga") { PrzyciskT("Wyszukaj", glowny = false) { s.szukanie.otworz() } } }
            pelne.isNullOrEmpty() -> Srodek(Modifier.weight(1f)) { Pusto("Brak odjazdów", g.first().st.name, "nav_guide") }
            else -> Powieksz(Modifier.weight(1f)) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) { pelne.forEach { x -> item { Row(Modifier.fillMaxWidth().padding(16.dp, 14.dp, 16.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) { T(x.st.name + (x.st.town?.let { " (" + Cities.name(it) + ")" } ?: ""), Modifier.weight(1f, false).semantics { heading() }, 17.sp, FontWeight.Bold, max = 2); x.m?.let { T("$it m", size = 13.5.sp, color = k.muted) } } }
                itemsIndexed(x.l) { i, w -> WierszWyboru(w, m, i % 2 == 0) { w.b.run?.let { s.jazda.zacznij(m, it) } } } } } } } }
    if (ust) UstawieniaMsipOkno(s) { ust = false } }

@Composable
private fun WierszWyboru(w: Przewodnik.Wybor, m: Miasto, pas: Boolean, f: () -> Unit) { val k = Zi.k; val b = w.b; val kol = if (w.byl) k.muted else k.fg; val inna = Math.round(w.t) != Math.round(b.sch)
    Row(Modifier.fillMaxWidth().background(if (pas) k.stripe else k.bg).dotyk(onClick = f).heightIn(min = 50.dp).padding(16.dp, 6.dp, 14.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.width(46.dp)) { if (inna) BasicText(BoardTime.clock(b.sch), style = TextStyle(k.muted, 12.sp, fontFamily = Roboto, textDecoration = TextDecoration.LineThrough)); T(BoardTime.clock(w.t), size = 15.5.sp, w = FontWeight.Medium, color = kol, max = 1, lh = 1.2f) }
        Box(Modifier.width(40.dp)) { Znak(b.r, m.pal, 32.dp, przygas = w.byl, stale = b.r.n.length <= 4) }; T(b.head, Modifier.weight(1f), 15.5.sp, color = kol, max = 2); Slupek(b.pole, b.r.t == "rail") } }

// ---- wyświetlacz

@Composable
private fun Wyswietlacz(s: Stan, m: Miasto, j: Jazda) = BoxWithConstraints(Modifier.fillMaxSize()) { val q = s.jazda; val k = Zi.k; val p = q.przewodnik ?: return@BoxWithConstraints; val poziom = maxWidth > maxHeight || maxWidth >= 840.dp; val gs = if (poziom) minOf(maxWidth * .024f, maxHeight * .044f).coerceIn(15.dp, 40.dp) else (maxWidth * .048f).coerceIn(17.dp, 30.dp)
    val wid = LocalView.current; DisposableEffect(wid) { wid.keepScreenOn = true; onDispose { wid.keepScreenOn = false } }; var teraz by remember(m) { mutableDoubleStateOf(m.clock.nowM()) }; CoCzas(1000, m) { teraz = m.clock.nowM() }
    val hd = q.hd; val x = q.miejsce; val sp = maxOf(0.0, teraz - j.t(hd)); val przez = remember(j) { p.przez(j) }; var ust by remember { mutableStateOf(false) }; var wys by remember { mutableStateOf(false) }; var pg by remember(j.r.id, m) { mutableStateOf<Run?>(null) }; var gora by remember { mutableFloatStateOf(0f) }; val obj = objazdyLinii(s, m, j.run?.r)?.get(j.run?.di ?: -1); val pom = remember(obj, j) { if (obj == null) emptySet() else j.run?.ps.orEmpty0().let { ps -> ps.indices.filterTo(HashSet()) { ps[it] in obj.pominiete } } }
    androidx.activity.compose.BackHandler(!s.nav.zTresci) { q.koniec() }
    // zgoda na powiadomienia: raz, przy pierwszym kursie – bez niej jazda działa tylko przy włączonym ekranie
    val c = LocalContext.current; val pytaj = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { JazdaWTle.sprawdz(s) }
    LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33 && s.powJazda && !Powiadomienia.zgoda(c) && !s.prefs.getBoolean("pytanoPow", false)) { s.prefs.edit().putBoolean("pytanoPow", true).apply(); pytaj.launch(Manifest.permission.POST_NOTIFICATIONS) } }
    @Composable fun sz(f: Float) = with(LocalDensity.current) { (gs * f).toSp() }
    @Composable fun pole(t: String, w: String, wieksze: Boolean = false) = Column(horizontalAlignment = Alignment.End) { T(t.uppercase(), size = sz(.45f), w = FontWeight.Bold, color = k.muted, max = 1, lh = 1.2f); T(w, size = sz(if (wieksze) .95f else .8f), w = FontWeight.Bold, max = 1, lh = 1.2f) }
    val przyciski: @Composable (Modifier) -> Unit = { mod -> Row(mod, verticalAlignment = Alignment.CenterVertically) { Przycisk("lista", "Wybierz inny kurs") { q.koniec() }; Przycisk(if (q.glos) "glos" else "glos0", "Zapowiedzi głosowe", on = q.glos) { q.przelaczGlos() }; Przycisk("wysiadka", "Przypomnij o wysiadaniu", on = q.cel != null) { wys = true }; Przycisk("nav_map", "Pokaż pojazd na mapie") { j.run?.let { s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(it, q.poj)) } }; Przycisk("ustawienia", "Ustawienia mSIP") { ust = true } } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().background(k.boardHead).drawBehind { drawLine(k.line, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx()) }.padding(gs * .6f, gs * .38f), Arrangement.spacedBy(gs * .6f), Alignment.CenterVertically) { Znak(j.r, m.pal, gs * 1.95f)
            Column(Modifier.weight(1f)) { Row(horizontalArrangement = Arrangement.spacedBy(gs * .35f), verticalAlignment = Alignment.CenterVertically) { T("KIERUNEK", size = sz(.45f), w = FontWeight.Bold, color = k.muted, max = 1, lh = 1.2f); if (obj != null) { Ikona("objazd", gs * .6f, k.alert); T("ZMIANA TRASY", size = sz(.45f), w = FontWeight.Bold, color = k.alert, max = 1, lh = 1.2f); Beta(k.alert, sz(.34f)) } }; T(buildAnnotatedString { append(Przewodnik.naglowek(j.head)); if (przez != null) withStyle(SpanStyle(k.muted, sz(.55f), FontWeight.Medium)) { append("  przez $przez") } }, Modifier.semantics { heading() }, sz(1f), FontWeight.Bold, max = 2, lh = 1.2f) }
            if (hd < j.last) pole("Przyjazd", BoardTime.clock(j.t(j.last) + sp), true); if (poziom) { q.poj?.brigade?.takeIf { it.isNotEmpty() }?.let { pole("Brygada", it) }; q.poj?.label?.takeIf { it.isNotEmpty() }?.let { pole("Pojazd", it) } }; pole("Godzina", BoardTime.clock(teraz), true) }
        if (x == null) Column(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) { Kolko(46.dp); T("Trwa ustalanie położenia", w = FontWeight.Medium) }
        else if (poziom) Row(Modifier.weight(1f)) { Trasa(s, m, j, p, hd, x, teraz, sp, gs, true, pom, Modifier.weight(1f).fillMaxHeight()); Spacer(Modifier.width(2.dp).fillMaxHeight().background(k.line)); Column(Modifier.weight(1f).fillMaxHeight()) { Przesiadki(s, m, j, p, hd, sp, gs, Modifier.weight(1f), pg) { pg = it }; Kreska(); przyciski(Modifier.align(Alignment.End)) } }
        else { Trasa(s, m, j, p, hd, x, teraz, sp, gs, false, pom, Modifier.fillMaxWidth().weight(1.1f)); Spacer(Modifier.fillMaxWidth().height(2.dp).background(k.line)); Przesiadki(s, m, j, p, hd, sp, gs, Modifier.weight(1f).onGloballyPositioned { gora = it.positionInParent().y }, pg) { pg = it } }
        if (!poziom || x == null) { Kreska(); przyciski(Modifier.align(Alignment.CenterHorizontally).padding(vertical = 2.dp)) } }
    // podgląd kursu przesiadkowego: nad listą (albo obok niej), żeby palec go nie zasłaniał
    androidx.activity.compose.BackHandler(pg != null) { pg = null }
    pg?.let { r -> val hP = if (poziom || gora <= 0f) maxHeight else with(LocalDensity.current) { gora.toDp() }; Spacer(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .42f))); Box(Modifier.fillMaxWidth(if (poziom) .5f else 1f).height(hP).padding(10.dp), Alignment.Center) { PodgladKursu(s, m, r, hP - 20.dp) } }
    if (ust) UstawieniaMsipOkno(s) { ust = false }; if (wys) Wysiadanie(s, j, hd, sp) { wys = false } }

private fun IntArray?.orEmpty0() = this ?: IntArray(0)

/** Kolejne przystanki: aktualny na dole, następne nad nim; po ruszeniu lista zjeżdża o jeden przystanek. */
@Composable
private fun Trasa(s: Stan, m: Miasto, j: Jazda, p: Przewodnik, hd: Int, x: Postep.Miejsce, teraz: Double, sp: Double, gs: Dp, poziom: Boolean, /** przystanki pominięte z powodu objazdu */ pom: Set<Int>, modifier: Modifier) = BoxWithConstraints(modifier.clipToBounds().background(Zi.k.bg)) { val k = Zi.k; val lin = remember(j) { mutableStateMapOf<Int, List<Route>>() }; val zn = s.msipLinie
    LaunchedEffect(j, hd, zn) { if (zn) for (i in hd..minOf(j.last, hd + 6)) if (i !in lin) lin[i] = withContext(Dispatchers.IO) { runCatching { p.linie(j, i, j.t(i) + sp) }.getOrDefault(emptyList()) } }
    val hN = gs * (if (zn) 4.1f else 3.2f); val hR0 = gs * (if (zn) 2.75f else 1.95f); val ile = ((maxHeight - hN) / hR0).toInt().coerceIn(1, if (poziom) 5 else 6); val hR = ((maxHeight - hN) / ile).coerceAtLeast(hR0 * .8f); val rail = j.r.t == "rail"
    val ruch = remember(j) { Animatable(0f) }; val ost = remember(j) { intArrayOf(hd) }; if (hd != ost[0]) { val d = hd - ost[0]; LaunchedEffect(hd) { ost[0] = hd; if (d in 1..2) { ruch.snapTo(-d.toFloat()); ruch.animateTo(0f, tween(600, easing = CubicBezierEasing(.3f, .7f, .2f, 1f))) } } }
    @Composable fun sz(f: Float) = with(LocalDensity.current) { (gs * f).toSp() }
    @Composable fun wiersz(i: Int, on: Boolean) { val h = if (on) hN else hR; val tx = j.t(i) + sp - teraz; val nazwa = j.st[i].name; val l = lin[i].orEmpty()
        val opis = if (!on) null else if (i == j.last) (if (rail) "Stacja końcowa" else "Przystanek końcowy") else if (x.cur != null) (if (rail) "Stacja" else "Przystanek") else if (rail) "Następna stacja" else "Następny przystanek"
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(h).offset(y = if (on) 0.dp else -(hN + hR * (i - hd - 1))).graphicsLayer { translationY = ruch.value * hR.toPx() }.drawBehind { val cx = (gs * 4.15f).toPx(); val cy = size.height / 2; val w = (gs * .34f).toPx(); val gora = if (i == j.last) cy else -1f; val dol = if (on) cy else size.height + 1; if (gora < dol) drawLine(k.fg, Offset(cx, gora), Offset(cx, dol), w); val r = (gs * if (on) .52f else .39f).toPx(); drawCircle(k.bg, r, Offset(cx, cy)); drawCircle(k.fg, r, Offset(cx, cy), style = Stroke((gs * .2f).toPx())) }
            .semantics(true) { if (on) liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
            T(if (on && x.cur != null) "" else if (tx < 1) "< 1 min" else "${Math.round(tx)} min", Modifier.width(gs * 3.3f), sz(.72f), FontWeight.Medium, k.muted, max = 1, align = TextAlign.End); Spacer(Modifier.width(gs * 1.75f))
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(end = gs * .5f)) { val sz0 = maxWidth
                Row(Modifier.align(Alignment.CenterStart).fillMaxWidth(), Arrangement.spacedBy(gs * .3f), Alignment.CenterVertically) { T(nazwa, Modifier.weight(1f, false).semantics { if (i in pom) stateDescription = "nieobsługiwany w związku z objazdem" }, sz(if (on) 1.12f else .96f), FontWeight.Bold, if (i in pom) k.muted else k.fg, max = 1, lh = 1.2f, skresl = i in pom); if (i in j.zadanie) Ikona("zadanie", gs * .85f, k.fg, opis = "na żądanie"); if (s.jazda.cel == i) Ikona("wysiadka", gs * .85f, k.accent, opis = "tu wysiadasz") }
                if (opis != null) T(opis, Modifier.align(Alignment.CenterStart).offset(y = -gs * 1.05f), sz(.56f), FontWeight.Medium, k.muted, max = 1, lh = 1.2f)
                if (l.isNotEmpty()) { val b = gs * .82f; val ok = gs * .2f; val n = ((sz0 + ok) / (b + ok)).toInt(); val pok = if (l.size > n) l.take(maxOf(1, n - 1)) else l; Row(Modifier.align(Alignment.CenterStart).offset(y = gs * (if (on) 1.2f else 1.05f)), Arrangement.spacedBy(ok), Alignment.CenterVertically) { pok.forEach { Znak(it, m.pal, b, stale = it.n.length <= 4) }; if (pok.size < l.size) T("+${l.size - pok.size}", size = sz(.56f), w = FontWeight.Medium, color = k.muted, max = 1) } } } } }
    for (i in minOf(j.last, hd + ile + 1) downTo hd + 1) key(i) { wiersz(i, false) }; key("teraz") { wiersz(hd, true) } }

/** Odjazdy innych linii po dojeździe na najbliższy przystanek; przytrzymanie – podgląd, gdzie jest teraz pojazd ([podglad]; null – palec puszczony). Dotknięcie nic nie robi: wybrany kurs zostaje (wymaganie użytkownika 30.12.2026). */
@Composable
private fun Przesiadki(s: Stan, m: Miasto, j: Jazda, p: Przewodnik, hd: Int, sp: Double, gs: Dp, modifier: Modifier, /** kurs pokazany teraz w podglądzie */ pokazany: Run?, podglad: (Run?) -> Unit) { val k = Zi.k; val lista = rememberLazyListState(); var l by remember(j) { mutableStateOf<List<Przewodnik.Przesiadka>?>(null) }; var dla by remember(j) { mutableIntStateOf(-1) }; val spA by rememberUpdatedState(sp)
    CoCzas(20000, j, hd) { val r = withContext(Dispatchers.IO) { runCatching { p.przesiadki(j, hd, j.t(hd) + spA) }.getOrNull() }; if (r != null) { l = r; dla = hd } else if (l == null) l = emptyList() }
    @Composable fun sz(f: Float) = with(LocalDensity.current) { (gs * f).toSp() }
    val w = l
    Box(modifier.fillMaxWidth().background(k.bg), Alignment.Center) { if (w == null) Kolko() else if (w.isEmpty()) Column(Modifier.padding(gs), Arrangement.spacedBy(gs * .5f), Alignment.CenterHorizontally) { Ikona("info", 34.dp, k.muted); T("Brak innych odjazdów z przystanku w ciągu najbliższej godziny", size = sz(.72f), color = k.muted, align = TextAlign.Center) }
        else LazyColumn(Modifier.fillMaxSize().przytrzymaj({ o -> lista.layoutInfo.visibleItemsInfo.firstOrNull { o.y >= it.offset && o.y < it.offset + it.size }?.let { l?.getOrNull(it.index)?.b?.run } }, podglad), lista) { itemsIndexed(w) { i, x -> val b = x.b
            Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) k.stripe else k.bg).semantics(true) { b.run?.let { r -> onLongClick(tr("Pokaż pojazd na mapie")) { podglad(r.takeIf { it.key != pokazany?.key }); true } } }.heightIn(min = gs * 2f).padding(gs * .5f, gs * .22f), Arrangement.spacedBy(gs * .45f), Alignment.CenterVertically) { Box(Modifier.width(gs * 1.7f)) { Znak(b.r, m.pal, gs * 1.36f, stale = b.r.n.length <= 4) }
                Column(Modifier.weight(1f)) { T(b.head, size = sz(.76f), w = FontWeight.Medium, max = 2, lh = 1.2f); x.inny?.let { T(it, size = sz(.62f), color = k.muted, max = 1, lh = 1.2f) } }; Slupek(b.pole, b.r.t == "rail", size = gs.value * .68f); T(if (x.min < 1) "< 1 min" else "${x.min} min", Modifier.widthIn(min = gs * 2.9f), sz(.76f), FontWeight.Medium, align = TextAlign.End, max = 1) } } } } }

/** Przystanek, na którym pasażer wysiada: powiadomienie przychodzi po ruszeniu z poprzedniego. */
@Composable
private fun Wysiadanie(s: Stan, j: Jazda, hd: Int, sp: Double, zamknij: () -> Unit) { val k = Zi.k; val c = LocalContext.current; var czeka by remember { mutableStateOf<Int?>(null) }; val pytaj = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { czeka?.let { x -> s.jazda.wysiadam(x) }; zamknij() }
    val ust = { x: Int? -> if (x != null && Build.VERSION.SDK_INT >= 33 && !Powiadomienia.zgoda(c)) { czeka = x; pytaj.launch(Manifest.permission.POST_NOTIFICATIONS) } else { s.jazda.wysiadam(x); zamknij() } }
    Okno(zamknij) { Row(verticalAlignment = Alignment.CenterVertically) { T("Przypomnij o wysiadaniu", Modifier.weight(1f), 17.sp, FontWeight.Bold); Przycisk("zamknij", "Zamknij", size = 40.dp, ic = 17.dp, onClick = zamknij) }
        if (s.jazda.cel != null) PrzyciskT("Wyłącz przypomnienie", glowny = false) { ust(null) }
        LazyColumn(Modifier.weight(1f, false)) { items((minOf(hd + 1, j.last)..j.last).toList()) { i -> val on = s.jazda.cel == i; Row(Modifier.fillMaxWidth().background(if (on) k.fg else Color.Transparent).dotyk { ust(i) }.heightIn(min = 46.dp).padding(10.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { T(BoardTime.clock(j.t(i) + sp), Modifier.width(46.dp), 15.sp, FontWeight.Medium, if (on) k.bg else k.muted); T(j.st[i].name, Modifier.weight(1f), 15.5.sp, color = if (on) k.bg else k.fg, max = 2) } } } } }

// ---- ustawienia

@Composable
fun UstawieniaMsipOkno(s: Stan, zamknij: () -> Unit) = Okno(zamknij) { Row(verticalAlignment = Alignment.CenterVertically) { T("Ustawienia mSIP", Modifier.weight(1f), 17.sp, FontWeight.Bold); Przycisk("zamknij", "Zamknij", size = 40.dp, ic = 17.dp, onClick = zamknij) }; Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState())) { UstawieniaMsip(s) } }

/** gongi do wyboru – alfabetycznie, na początku brak */
fun gongi() = listOf("off" to "Brak") + (Glos.GONGI.map { it.key to it.value.first } + ("word" to "Przystanek")).sortedWith(compareBy(java.text.Collator.getInstance(java.util.Locale.forLanguageTag("pl"))) { it.second })

/** te same ustawienia co na stronie; głosy i gong wspólne z mKomputerem */
@Composable
fun UstawieniaMsip(s: Stan) { val q = s.jazda; val zywe = s.miasto?.live?.vehiclesLive == true; val prosba = zgodaNaPolozenie { if (it) { s.msipTelefon = true; q.zrodlo(); JazdaWTle.sprawdz(s) } }; val gongi = remember { gongi() }
    T("Głos", Modifier.padding(bottom = 8.dp), 15.5.sp, FontWeight.Medium); Wybor(listOf("m" to "Męski", "f" to "Żeński"), s.msipGlos) { s.msipGlos = it }
    T("Gong", Modifier.padding(top = 18.dp, bottom = 8.dp), 15.5.sp, FontWeight.Medium); Lista(gongi.map { it.second }, gongi.firstOrNull { it.first == s.msipGong }?.second ?: "Poznań", Modifier.fillMaxWidth(), "Gong") { n -> gongi.first { it.second == n }.first.let { x -> s.msipGong = x; if (x in Glos.GONGI) q.mowa.przygotuj("pl") { q.mowa.gong(x) } } }
    T("Położenie", Modifier.padding(top = 18.dp, bottom = 8.dp), 15.5.sp, FontWeight.Medium); Wybor(listOf(false to if (zywe) "Pozycja pojazdu" else "Rozkład", true to "Pozycja telefonu"), s.msipTelefon) { if (it) prosba() else { s.msipTelefon = false; q.zrodlo(); JazdaWTle.sprawdz(s) } }
    Spacer(Modifier.height(10.dp)); Przelacznik("Automatyczne odtwarzanie zapowiedzi", s.msipAuto) { s.msipAuto = it }; Kreska(); Przelacznik("Numery linii przy przystankach", s.msipLinie) { s.msipLinie = it }; Kreska(); Przelacznik("Dodatkowe komunikaty", s.msipDodatkowe) { s.msipDodatkowe = it } }

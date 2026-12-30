package io.github.plazel.zbiorkominfo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** plan brygad przewoźnika tej linii na dzień [d]; null – przewoźnik nie podaje brygad tego dnia */
fun Miasto.brygady(r: Route, d: Day): PlanBrygad? = PlanBrygad.ZRODLA[r.op]?.let { PlanBrygad.wczytaj(it, java.time.LocalDate.ofEpochDay(d.toLong()), z::file) }
/** kurs brygady w rozkładzie linii: ten sam początek i odjazd co do minuty (brygady i rozkłady bywają zaokrąglone różnie – do 1,6 min) */
fun Miasto.kursBrygady(k: PlanBrygad.KursB, d: Day): Run? { val r = poNumerze(k.linia) ?: return null; val l = z.line(r); return l.dirs.flatMapIndexed { di, x -> val p = x.planOn(d); (0 until p.size).map { Run(r, l, di, p.prof(it), p.t0(it)) } }.map { it to Math.abs(it.t0 + it.off[0] - k.od) + (if (tt.name(it.d, it.ps[0]) != k.z) .5 else 0.0) }.minByOrNull { it.second }?.takeIf { it.second <= 1.6 }?.first }
private fun ile(n: Int) = "$n " + if (n == 1) "kurs" else if (n % 10 in 2..4 && n % 100 !in 12..14) "kursy" else "kursów"
private fun ileB(n: Int) = "$n " + if (n == 1) "brygada" else if (n % 10 in 2..4 && n % 100 !in 12..14) "brygady" else "brygad"

/** Rozkład brygad linii: brygady wybranego dnia, po dotknięciu ich kursy – także na innych liniach. */
@Composable
fun BrygadyLinii(s: Stan, m: Miasto, e: Ekran.Brygady) { val r = m.ix.byId[e.id] ?: run { Pusto("Nie znaleziono linii"); return }; val k = Zi.k; val z = rememberCoroutineScope(); var wk by rememberSaveable(e.id) { mutableIntStateOf(0) }; var dz by rememberSaveable(e.id, wk) { mutableIntStateOf(-1) }; var pon by remember { mutableIntStateOf(0) }; var otw by rememberSaveable(e.id) { mutableStateOf<String?>(null) }
    val v by liczone(m, e.id, wk, pon) { val l = m.z.line(r); m.tt.cal.span(l.dirs, wk) to m.views.dni(l, wk) }; if (v?.isFailure == true) { BrakPolaczenia { pon++ }; return }; val w = v?.getOrNull(); val dni = w?.second.orEmpty(); val dzis = m.clock.today(); val i = (if (dz < 0) dni.indexOfFirst { dzis in it.dates }.coerceAtLeast(0) else dz).coerceIn(0, maxOf(0, dni.size - 1)); val daty = dni.getOrNull(i)?.let { x -> if (dzis in x.dates) listOf(dzis) + (x.dates - dzis) else x.dates.toList() }.orEmpty()
    // przewoźnik podaje brygady na kilka dni: bierzemy pierwszy dzień z tej kolumny, który je ma
    val b by liczone(m, e.id, daty, pon) { daty.firstNotNullOfOrNull { q -> m.brygady(r, q)?.linii(r.n)?.let { q to it } } }; val d = b?.getOrNull()?.first
    // pojazdy brygad na trasie – tylko dziś i tam, gdzie przewoźnik podaje numer brygady
    var poj by remember(m, e.id) { mutableStateOf<Map<String, Vehicle>>(emptyMap()) }; if (d == dzis && m.live.vehiclesLive) CoCzas(20000, m, e.id) { withContext(Dispatchers.IO) { runCatching { m.live.vehicles() }.getOrNull() }?.let { l -> poj = l.filter { it.brNr.isNotEmpty() }.associateBy { nb(it.line) + "/" + nb(it.brNr) } } }
    var brakKursu by remember(e.id, d) { mutableStateOf<PlanBrygad.KursB?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 28.dp)) {
        item { NaglowekLinii(m, r, r.ends.firstOrNull() ?: "", r.ends.lastOrNull() ?: ""); Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) { Przycisk("nav_tt", "Rozkład linii") { s.nav.wstecz() }; Tygodnie(w?.first) { wk = it }; Przycisk("nav_map", "Pokaż linię na mapie") { s.mapaLinii(listOf(r.id)) } }
            if (dni.isNotEmpty()) Zakladki(dni.map { Triple(m.views.nazwaDnia(it), if (dni.count { x -> x.t == it.t && !x.special } > 1 && !it.special) dmList(it.dates) else null, it.special) }, i) { dz = it } }
        val l = b?.getOrNull()?.second
        if (w == null || b == null) item { Wczytywanie() }
        else if (b?.isFailure == true) item { BrakPolaczenia { pon++ } }
        else if (l == null) item { Pusto("Brak danych o brygadach", if (daty.isEmpty()) "Linia nie kursuje w wybranym tygodniu." else "Przewoźnik nie podał brygad na ten dzień.") }
        else if (l.isEmpty()) item { Pusto("Linia nie kursuje tego dnia") }
        else { item { Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp)) { Podtytul(ileB(l.size), Modifier.weight(1f)); T(r.op, size = 14.7.sp, color = k.muted) } }
            itemsIndexed(l, { _, x -> x.nazwa + x.od }) { n, x -> val on = otw == x.nazwa; val v0 = poj[x.nazwa.split('/', '-').let { q -> if (q.size > 1) nb(q[q.size - 2].trim()) + "/" + nb(q.last()) else nb(r.n) + "/" + nb(x.nazwa) }]; val inne = x.kursy.map { it.linia }.distinct()
                Column(Modifier.fillMaxWidth().background(if (n % 2 == 0) k.stripe else k.bg)) {
                    Row(Modifier.fillMaxWidth().dotyk { otw = if (on) null else x.nazwa }.heightIn(min = 54.dp).padding(start = 12.dp, end = 4.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        T(x.nazwa, Modifier.widthIn(min = 58.dp), 16.5.sp, FontWeight.Bold, max = 1)
                        Column(Modifier.weight(1f).padding(vertical = 7.dp), Arrangement.spacedBy(3.dp)) { T("${BoardTime.clock(x.od.toDouble())} – ${BoardTime.clock(x.do_.toDouble())}", size = 15.5.sp, max = 1); if (inne.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { inne.mapNotNull { m.poNumerze(it) }.take(6).forEach { Znak(it, m.pal, 22.dp) } } }
                        T(ile(x.kursy.size), size = 15.sp, color = k.muted, max = 1); if (v0 != null) Przycisk("namierz", "Pokaż pojazd na mapie: ${v0.label}", size = 42.dp, ic = 20.dp) { s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(v0.run, v0)) } else Spacer(Modifier.width(2.dp)); Ikona(if (on) "gora" else "dol", 15.dp, k.muted, Modifier.padding(end = 8.dp)) }
                    if (on) x.kursy.forEach { t -> val lr = m.poNumerze(t.linia); val brak = brakKursu === t
                        Row(Modifier.fillMaxWidth().dotyk { z.launch { val q = withContext(Dispatchers.IO) { runCatching { m.kursBrygady(t, d!!) }.getOrNull() }; if (q == null) brakKursu = t else s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(q, null, dzien = d!!, brygada = x.nazwa)) } }.semantics { contentDescription = "Linia ${t.linia}, ${BoardTime.clock(t.od.toDouble())} ${t.z} – ${BoardTime.clock(t.przyj.toDouble())} ${t.dokad}" }.heightIn(min = 46.dp).padding(12.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            T(BoardTime.clock(t.od.toDouble()), Modifier.width(44.dp), 15.sp, FontWeight.Medium, max = 1); Box(Modifier.width(30.dp), Alignment.Center) { if (lr != null) Znak(lr, m.pal, 26.dp, stale = true) else T(t.linia, size = 14.sp, max = 1) }
                            Column(Modifier.weight(1f)) { T(t.z, size = 14.5.sp, color = k.muted, max = 1); T(t.dokad, size = 15.sp, max = 1); if (brak) T("Tego kursu nie ma w rozkładzie linii.", size = 14.5.sp, color = k.alert) }; T(BoardTime.clock(t.przyj.toDouble()), Modifier.width(44.dp), 15.sp, align = TextAlign.End, max = 1) } } } } }
        item { Zrodlo(listOf(r.op)) } } }
private val ZERA = Regex("^0+(?=\\w)"); private fun nb(x: String) = x.uppercase().replace(ZERA, "")

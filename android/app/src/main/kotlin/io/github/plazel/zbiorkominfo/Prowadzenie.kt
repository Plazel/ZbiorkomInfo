package io.github.plazel.zbiorkominfo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Jazda wybranym kursem (mSIP): miejsce na trasie, zapowiedzi, przypomnienie o wysiadaniu. Jedna na całą aplikację – trwa także przy otwartej innej sekcji,
 * a przy zgaszonym ekranie tylko wtedy, gdy działa powiadomienie o jeździe ([JazdaWTle]).
 */
class Prowadzenie(private val s: Stan) {
    var m by mutableStateOf<Miasto?>(null); private set
    var k by mutableStateOf<Jazda?>(null); private set
    var miejsce by mutableStateOf<Postep.Miejsce?>(null); private set
    /** pojazd tego kursu (numer, brygada) */ var poj by mutableStateOf<Vehicle?>(null); private set
    var glos by mutableStateOf(false); private set
    /** telefon nie ma głosu do zapowiedzi */ var bezGlosu by mutableStateOf(false)
    /** przystanek, na którym pasażer wysiada */ var cel by mutableStateOf<Int?>(null); private set
    val mowa = Glos(s.app)
    var przewodnik: Przewodnik? = null; private set
    /** kursy, z których użytkownik się przesiadał: cofnięcie wraca do poprzedniego */ private val przed = ArrayList<Jazda>()
    private var postep = Postep(); private var praca: Job? = null; private var gps: Job? = null; private var tel: Polozenie? = null; private var ost: Vehicle? = null; private var ostMs = 0L; private var pow = -1; private var dzien = 0

    /** przystanek, przy którym jest albo do którego jedzie */
    val hd: Int get() = k?.let { j -> miejsce?.let { minOf(j.last, it.cur ?: it.next) } } ?: 0
    /** o ile minut kurs jest później niż w rozkładzie na najbliższym przystanku */
    fun spoznienie(j: Jazda, teraz: Double) = maxOf(0.0, teraz - j.t(hd))

    fun zacznij(m: Miasto, run: Run, przesiadka: Boolean = false) { val j = Jazda.z(run, m.tt); val p = k; if (przesiadka && p != null) przed.add(p) else przed.clear(); start(m, j); if (s.msipAuto && !glos) przelaczGlos() }
    private fun start(m: Miasto, j: Jazda) { if (this.m !== m || przewodnik == null) przewodnik = Przewodnik(m.live); this.m = m; k = j; dzien = m.clock.today(); postep = Postep(); miejsce = null; poj = null; ost = null; cel = null; pow = -1; mowa.cisza(); JazdaWTle.sprawdz(s); petla(j, m) }
    /** cofnięcie: poprzedni kurs (sprzed przesiadki), a bez niego – wybór kursu */
    fun cofnij() { val p = przed.removeLastOrNull(); val x = m; if (p != null && x != null) start(x, p) else koniec() }
    fun koniec() { praca?.cancel(); gps?.cancel(); gps = null; tel = null; przed.clear(); k = null; miejsce = null; poj = null; cel = null; mowa.zwolnij(); glos = false; JazdaWTle.sprawdz(s) }

    fun przelaczGlos() { if (glos) { glos = false; mowa.cisza(); JazdaWTle.sprawdz(s); return }
        mowa.przygotuj("pl") { ok -> if (k == null) return@przygotuj; if (!ok) { bezGlosu = true; return@przygotuj }; glos = true; postep.odNowa(); JazdaWTle.sprawdz(s); val j = k; val x = m; if (j != null && x != null) s.zakres.launch { krok(j, x) } } }
    fun wysiadam(j: Int?) { cel = j; pow = -1; JazdaWTle.sprawdz(s) }
    /** źródło położenia zmienione w ustawieniach */ fun zrodlo() { postep.szukaj(); tel = null; gps?.cancel(); gps = null }

    private fun petla(j: Jazda, m: Miasto) { praca?.cancel(); praca = s.zakres.launch { while (k === j) { val d = dzien - m.clock.today(); if (d != 0) { dzien -= d; przed.replaceAll { it.przesun(d) }; k = j.przesun(d); petla(k!!, m); break }; if (s.widac.value || JazdaWTle.dziala) krok(j, m) else mowa.cisza(); if (JazdaWTle.dziala && !s.widac.value && skonczony(j, m)) { koniec(); break }; delay(4000) } } }
    /** pojazd dojechał do ostatniego przystanku: powiadomienie samo znika */
    private fun skonczony(j: Jazda, m: Miasto) = m.clock.nowM().let { t -> miejsce?.cur == j.last && t > j.t(j.last) + 1 || t > j.t(j.last) + 45 }
    private fun sluchajGps() { if (!s.msipTelefon || !maZgode(s.app)) return; if (gps?.isActive != true) gps = s.zakres.launch { polozenia(s.app, 2000).collect { tel = it } } }

    private suspend fun krok(j: Jazda, m: Miasto) { val run = j.run ?: return; sluchajGps()
        val t = withContext(Dispatchers.IO) { runCatching { m.live.track(run, poj?.id, if (m.live.vehiclesLive) m.live.vehicles() else null) }.getOrNull() }; if (k !== j) return
        val ms = System.currentTimeMillis(); t?.veh?.let { poj = it; ost = it; ostMs = ms }; val v = ost?.takeIf { ms - ostMs < 90000 }; val p = tel?.takeIf { s.msipTelefon && ms - it.kiedy < 20000 && it.dokl < 80 }
        val x = if (p != null) postep.krok(j.st, p.lat, p.lon, "telefon", 40.0) else if (v != null) postep.krok(j.st, v.lat, v.lon, "pojazd", 60.0, si = v.si, at = v.at) else wgPlanu(j, m.clock.nowM(), t?.times).let { (a, b) -> postep.krok(j.st, a, b, "plan", 40.0, wstecz = true) }
        miejsce = x; x.mow?.let { z -> if (glos) powiedz(j, z) }
        cel?.let { c -> if (x.cur == c || x.next > c) wysiadam(null) else if ((x.next == c || x.cur == c - 1) && pow != c) { pow = c; Powiadomienia.wysiadka(s.app, j, c, m.clock.nowM()) } }
        JazdaWTle.odswiez(s) }

    private fun powiedz(j: Jazda, z: Zapowiedz) { val g = s.msipGong; val o = OpcjeMowy("pl", s.msipDodatkowe, slowo = g == "word"); val p = przewodnik ?: return; val meski = s.msipGlos == "m"
        s.zakres.launch { val l = withContext(Dispatchers.IO) { runCatching { p.zapowiedz(j, z, o) }.getOrNull() }; if (l != null && glos && k === j) mowa.powiedz(l, g.takeIf { !z.next && it in Glos.GONGI }, meski) } }

    /** miejsce z rozkładu (z opóźnieniem, gdy je znać): na prostej między przystankami */
    private fun wgPlanu(j: Jazda, teraz: Double, godz: DoubleArray?): Pair<Double, Double> { val t = godz ?: DoubleArray(j.st.size) { j.t(it) }; val i = t.indexOfFirst { it > teraz }; val a = if (i < 0) j.last else i; if (i <= 0) return j.st[a].lat to j.st[a].lon
        val f = ((teraz - t[i - 1]) / maxOf(.1, t[i] - t[i - 1])).coerceIn(0.0, 1.0); val p = j.st[i - 1]; val q = j.st[i]; return p.lat + (q.lat - p.lat) * f to p.lon + (q.lon - p.lon) * f }
}

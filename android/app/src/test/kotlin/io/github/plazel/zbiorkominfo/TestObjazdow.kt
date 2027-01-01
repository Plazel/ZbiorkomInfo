package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Objazdy i kursy odwołane (BETA) na ekranach – z komunikatów próbnych, na prawdziwych rozkładach. Serwery jak w Zrzuty.kt; -Pzrzuty musi być podane (zapisuje ob_*.png). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestObjazdow {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private val zegar0 = ZEGAR; @org.junit.After fun przywroc() { ZEGAR = zegar0 }

    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class) @Test fun objazdy() {
        val kat = System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers(System.getProperty("zi.okno")?.ifEmpty { null } ?: "w390dp-h844dp-xhdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        // dzień roboczy, 10:00 – test liczy na kursy w ciągu najbliższych godzin, a uruchamiany bywa w nocy i w święta
        val str = java.time.ZoneId.of("Europe/Warsaw"); var dz = java.time.LocalDate.now(str); while (dz.dayOfWeek.value > 5 || dz.dayOfYear == 1 || dz.monthValue == 1 && dz.dayOfMonth == 6 || dz.monthValue == 12 && dz.dayOfMonth in 24..26) dz = dz.plusDays(1)
        val przes = dz.atTime(10, 0).atZone(str).toInstant().toEpochMilli() - System.currentTimeMillis(); ZEGAR = { Clock(ms = { System.currentTimeMillis() + przes }) }
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").putBoolean("pytanoPow", true).commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(System.getProperty("zi.motyw") == "ciemny") { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(15) } }
        fun czekajNa(ms: Long = 15000, co: () -> Boolean) { val k = System.currentTimeMillis() + ms; while (!co() && System.currentTimeMillis() < k) czekaj(100) }
        fun ile(x: SemanticsMatcher) = c.onAllNodes(x).fetchSemanticsNodes().size
        fun zdj(n: String) { czekaj(600); val l = c.onAllNodes(isRoot()); l[l.fetchSemanticsNodes().size - 1].captureRoboImage(File(kat, "ob_$n.png").path) }
        val pominiety = SemanticsMatcher("pominięty") { it.config.getOrElseNullable(SemanticsProperties.StateDescription) { null }?.startsWith("nieobsługiwany") == true }; val znak = hasContentDescription("Tymczasowa zmiana trasy", true)
        czekajNa(30000) { s.miasto != null }; czekajNa(9000) { !s.alertyBrak }; val m = s.miasto!!; s.bezWariantow = true
        // komunikat, z którego da się odczytać przystanki pominięte i dodane w kierunku 0
        val proby = listOf("113" to ("Niepołomicka" to "Rejtana, Barzychowskiej"), "195" to ("Cmentarz Łostowicki" to "Platynowa, Emaus"), "110" to ("Złota Karczma" to "Galeria Bałtycka, Terminal - Cargo"), "136" to ("Góralska" to "Podkarpacka, Galeria Bałtycka"), "3" to ("Chodowieckiego" to "Sternicza, Płocka"), "8" to ("Mickiewicza" to "Brama Żuławska, Helska"))
        fun komunikat(n: String, t: String) = Alert("Linia $n", t, "", listOf(n), null, null, false)
        val (r, al, o) = proby.firstNotNullOf { (n, x) -> val r = m.poNumerze(n) ?: return@firstNotNullOf null; val a = komunikat(n, "Z powodu remontu na ul. ${x.first} zmiana trasy linii $n. Na trasie objazdu obowiązują przystanki: ${x.second}."); m.objazdy.dla(r, m.z.line(r), "tri", listOf(a), m.clock.ms())?.get(0)?.takeIf { it.pominiete.isNotEmpty() && it.dodane.isNotEmpty() }?.let { Triple(r, a, it) } }
        val l = m.z.line(r); val d = l.dirs[0]; val nazwa = { si: Int -> m.tt.name(d, si) }; println("  linia ${r.n}: pominięte ${o.pominiete.map(nazwa)}, dodane ${o.dodane.map { m.ix.stops[it.id]?.name }}")
        // opcja wyłączona: sam komunikat, bez zmian w rozkładzie
        s.nav.wybierz(Sekcja.ROZKLADY); s.alerty = listOf(al); s.nav.idz(Ekran.Linia(r.id)); czekajNa { ile(hasText(nazwa(1))) > 0 }; czekaj(1200); assertEquals("domyślnie wyłączone", 0, ile(znak)); assertEquals(0, ile(pominiety))
        // włączenie w ustawieniach rozkładów, z dopiskiem BETA
        s.nav.ustawienia(Dzial.ROZKLADY); czekaj(1200); zdj("ustawienie"); assertTrue("dopisek BETA przy ustawieniu", ile(hasText("BETA")) > 0); zdj("ustawienie"); c.onNode(hasContentDescription("Pokazuj objazdy, wyłączone")).performClick(); czekaj(300); assertTrue(s.objazdy); s.nav.okno = null; czekaj(300); println("  komunikaty ${s.alerty.map { it.title }}, ekran ${s.nav.ekran}, zmiany ${m.objazdy.dla(r, l, m.komunikatyOd, s.alerty, m.clock.ms())?.keys}")
        czekajNa { ile(znak) > 0 }; assertEquals("znak zmiany trasy", 1, ile(znak)); przewinDo(c, hasText(nazwa(o.pominiete.min())), ::czekaj); czekaj(300); assertTrue("pominięte przekreślone", ile(pominiety) > 0); przewinDo(c, hasText(m.ix.stops[o.dodane[0].id]!!.name), ::czekaj); zdj("linia"); println("  ok rozkład linii")
        // przystanek pominięty: bez godzin; obsługiwany: z godzinami i zmianą na trasie; następny tydzień – zwykły
        s.nav.idz(Ekran.Rozklad(r.id, 0, o.pominiete.min())); czekajNa { ile(hasText("Przystanek nieobsługiwany w związku z objazdem")) > 0 }; assertEquals(1, ile(hasText("Przystanek nieobsługiwany w związku z objazdem"))); zdj("pominiety"); s.nav.wstecz(); czekaj()
        val si = d.pats[0].first { it !in o.pominiete }; s.nav.idz(Ekran.Rozklad(r.id, 0, si)); czekajNa { ile(znak) > 0 }; czekaj(); assertEquals(0, ile(hasText("Przystanek nieobsługiwany w związku z objazdem"))); assertTrue(ile(pominiety) > 0); assertTrue("przystanki objazdu na trasie", ile(hasText(m.ix.stops[o.dodane[0].id]!!.name)) > 0)
        val w = m.views.stop(l, 0, si, 0, r, true, false, null); val nast = w.columns.flatMap { it.rows }.flatMap { h -> h.cells.map { h.h to it } }.firstOrNull { it.second.next }
        if ((w.span?.mondays?.size ?: 1) > 1) { c.onNode(hasContentDescription("Następny tydzień")).performClick(); czekaj(1200); assertEquals("w następnym tygodniu rozkład jest zwykły", 0, ile(znak)); c.onNode(hasContentDescription("Poprzedni tydzień")).performClick(); czekajNa { ile(znak) > 0 } }
        // kurs odwołany: przekreślony, a wyróżniony jest następny
        if (nast != null) { val (h, x) = nast; val g = "%d:%02d".format(h % 24, x.min); val st = m.tt.stop(d, si); s.alerty = listOf(komunikat(r.n, "Odwołane kursy linii ${r.n} z przystanku ${st.name} o godz. $g.")); czekajNa { ile(hasContentDescription(", kurs odwołany", true)) > 0 }; assertEquals("$g odwołany", 1, ile(hasContentDescription("$g", true) and hasContentDescription(", kurs odwołany", true))); zdj("odwolany"); println("  ok odwołany $g z ${st.name}") }
        s.alerty = listOf(al); czekaj(300); s.nav.wstecz()
        // kurs na mapie i mSIP
        val kursy = m.bo.around(StopSel(nazwa(si), "gda"), m.clock.nowM() - 2, m.clock.nowM() + 700).filter { it.r.id == r.id && it.run?.di == 0 }.mapNotNull { it.run }; val run = kursy.first { x -> o.pominiete.count { it in x.ps } > 0 }
        s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(run, null)); czekajNa { ile(znak) > 0 }; assertEquals("znak w panelu kursu", 1, ile(znak)); zdj("kurs"); s.nav.wstecz(); czekaj()
        val teraz = m.clock.nowM(); s.msip(m, m.bo.around(StopSel(nazwa(d.pats[0].last { it !in o.pominiete && it != d.pats[0].last() }), "gda"), teraz - 60, teraz + 200).filter { it.r.id == r.id && it.run?.di == 0 }.mapNotNull { it.run }.minBy { Math.abs(it.t0 + it.off[it.ps.indexOf(o.pominiete.min()).coerceAtLeast(2) - 2] - teraz) }); czekaj(3000); czekajNa { ile(hasText("ZMIANA TRASY")) > 0 }; assertEquals(1, ile(hasText("ZMIANA TRASY"))); zdj("msip"); s.jazda.koniec(); println("  ok kurs i mSIP")
        // Połączenia: przejazd odwołanym kursem
        val a = nazwa(si); val b = nazwa(d.pats[0].last()); s.nav.wybierz(Sekcja.POLACZENIA); czekaj(); val p = s.pol; p.miejsce(0, m.miejscePrzystanku(a)); p.miejsce(1, m.miejscePrzystanku(b)); p.czas = 0 to (m.clock.nowM().toInt() + 5) % 1440; s.szukajPolaczen(m); czekajNa(30000) { p.wynik != null }
        val j = p.wynik!!.journeys.firstOrNull { q -> q.rides.any { it.run.d.stops.isNotEmpty() && it.run.t0 < 1440 } }; if (j != null && p.dzien == m.clock.today()) { val q = j.rides.first(); val tu = m.tt.stop(q.run.d, q.run.ps[q.from]); s.alerty = listOf(komunikat(q.run.r.n, "Odwołane kursy linii ${q.run.r.n} z przystanku ${tu.name} o godz. ${BoardTime.clock(q.dep.toDouble())}.")); czekajNa { ile(hasText("Kurs odwołany")) > 0 }; assertTrue("${q.run.r.n} ${BoardTime.clock(q.dep.toDouble())} z ${tu.name}", ile(hasText("Kurs odwołany")) > 0); zdj("polaczenia"); println("  ok Połączenia: ${q.run.r.n} o ${BoardTime.clock(q.dep.toDouble())}") }
        println("TestObjazdow: wszystko dobrze")
    }
}

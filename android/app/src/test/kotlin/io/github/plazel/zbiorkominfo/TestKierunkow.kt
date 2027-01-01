package io.github.plazel.zbiorkominfo

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId

/** Odjazdy podzielone na dwie tablice według kierunku słupków; wyłączenie w ustawieniach. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestKierunkow {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private val zegar0 = ZEGAR; @org.junit.After fun przywroc() { ZEGAR = zegar0 }
    private lateinit var s: Stan; private var od = 0L
    private fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { od += 10; org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(50); Thread.sleep(8) } }
    private fun az(ms: Long = 30000, f: () -> Boolean): Boolean { val t0 = System.currentTimeMillis(); while (!f() && System.currentTimeMillis() - t0 < ms) czekaj(100); return f() }
    private fun zdj(n: String) { val kat = System.getProperty("zi.zrzuty") ?: return; czekaj(600); val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(kat, "kier_$n.png").outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    private fun jest(t: String) = c.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()

    private fun proba(o: String, ciemny: Boolean, nazwa: String) { RuntimeEnvironment.setQualifiers(o); BEZ_MAPY = true; Slowa.telefon = "pl"; Feeds.RELAY = false
        od = java.time.LocalDate.now(ZoneId.of("Europe/Warsaw")).atTime(14, 20, 10).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); ZEGAR = { Clock(ms = { od }) }
        val app: Application = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().clear().putString("miasto", "gda").putBoolean("pytanoPow", true).commit(); s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(ciemny) { Powloka(s) } }; c.mainClock.autoAdvance = false; assertTrue("miasto", az { s.miasto != null }); val m = s.miasto!!
        // słupki według kierunku; każdy odjazd na dokładnie jednej tablicy
        val st = StopSel("Chałubińskiego", "gda"); val q = m.bo.sides(st)!!; assertEquals(listOf(listOf("01", "03"), listOf("02", "04")), listOf(q.a, q.b)); val t = m.clock.nowM(); val l = m.bo.around(st, t, t + 300); assertTrue(l.size > 20); l.forEach { assertEquals(it.pole in q.a, q.first(it)) }
        var ile = 0; m.bo.stopNames.forEach { n -> val x = m.bo.sides(StopSel(n, "gda")) ?: return@forEach; ile++; assertTrue("$n ${x.a} ${x.b}", x.a.isNotEmpty() && x.b.isNotEmpty() && x.a.none { it in x.b }) }; println("KIERUNKI podzielonych $ile z ${m.bo.stopNames.size}; " + listOf("Brama Wyżynna", "Dworzec Główny", "Gdańsk Główny", "Jelitkowo", "Oliwa", "Galeria Bałtycka").joinToString("; ") { n -> n + " " + m.bo.sides(StopSel(n, "gda"))?.let { "${it.a} | ${it.b}" } })
        s.nav.wybierz(Sekcja.ODJAZDY); s.wybranyDoOdjazdow = st; assertTrue("dwie tablice", az { jest("Chałubińskiego 01, 03") && jest("Chałubińskiego 02, 04") }); czekaj(1500); zdj(nazwa)
        val a = c.onNodeWithText("Chałubińskiego 01, 03").fetchSemanticsNode().boundsInRoot; val b = c.onNodeWithText("Chałubińskiego 02, 04").fetchSemanticsNode().boundsInRoot; if (o.startsWith("w1280")) assertEquals(a.top, b.top, .5f) else assertTrue(b.top > a.bottom + 100)
        s.kierunki = false; czekaj(800); assertFalse(jest("Chałubińskiego 01, 03")); zdj("${nazwa}_razem"); s.kierunki = true
        s.wybranyDoOdjazdow = StopSel("Jelitkowo", "gda"); czekaj(2500); zdj("${nazwa}_jelitkowo")
        s.nav.ustawienia(Dzial.ROZKLADY); czekaj(900); assertTrue(jest("Dziel odjazdy według kierunku")); zdj("${nazwa}_ustawienia") }

    @Test fun telefon() = proba("w390dp-h844dp-xhdpi", false, "jasny")
    @Test fun maly() = proba("w360dp-h640dp-xhdpi", true, "ciemny_maly")
    @Test fun tablet() = proba("w1280dp-h800dp-mdpi", false, "tablet")

    @Test fun ruch() { val r = Ruch(); assertNull(r.teraz(1f)); assertFalse(r.cel(54.35, 18.6, 1f)); assertTrue(r.cel(54.352, 18.6, 1f)); assertEquals(54.351, r.teraz(.5f)!!.first, 1e-9)
        assertTrue("nowy odczyt w trakcie ruchu – dalej z miejsca, w którym jest", r.cel(54.353, 18.6, .5f)); assertEquals(54.351, r.teraz(0f)!!.first, 1e-9); assertFalse("daleko – od razu", r.cel(54.45, 18.6, 1f)); assertEquals(54.45, r.teraz(0f)!!.first, 1e-9) }
}

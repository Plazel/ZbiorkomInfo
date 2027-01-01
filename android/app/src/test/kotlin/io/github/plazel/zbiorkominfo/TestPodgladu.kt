package io.github.plazel.zbiorkominfo

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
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

/** mSIP: przytrzymanie kursu na tablicy przesiadek pokazuje podgląd tylko do puszczenia palca, a dotknięcie nie zmienia prowadzonego kursu. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPodgladu {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private val zegar0 = ZEGAR; @org.junit.After fun przywroc() { ZEGAR = zegar0 }
    private lateinit var s: Stan; private var od = 0L; private var okno = ""
    private fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { od += 10; org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(50); Thread.sleep(8) } }
    private fun az(ms: Long = 30000, f: () -> Boolean): Boolean { val t0 = System.currentTimeMillis(); while (!f() && System.currentTimeMillis() - t0 < ms) czekaj(100); return f() }
    private fun zdj(n: String) { val kat = System.getProperty("zi.zrzuty") ?: return; czekaj(1500); val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(kat, "podglad_$n.png").outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    private fun widac() = c.onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.PaneTitle, "Podgląd kursu")).fetchSemanticsNodes().isNotEmpty()

    private fun proba(o: String, ciemny: Boolean, nazwa: String) { okno = o; RuntimeEnvironment.setQualifiers(o); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:8770"; Feeds.RELAY = false
        od = java.time.LocalDate.now(ZoneId.of("Europe/Warsaw")).atTime(14, 20, 10).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); ZEGAR = { Clock(ms = { od }) }
        val app: Application = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().clear().putString("miasto", "gda").putBoolean("pytanoPow", true).commit(); s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(ciemny) { Powloka(s) } }; c.mainClock.autoAdvance = false; assertTrue("miasto", az { s.miasto != null }); val m = s.miasto!!
        val t = m.clock.nowM(); val run = m.bo.around(StopSel("Brama Wyżynna", "gda"), t - 1, t + 60).first { it.r.n == "6" && it.run != null && it.k > 2 }.run!!; s.msip(m, run)
        val wiersze = SemanticsMatcher("wiersz przesiadki") { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnLongClick) { null }?.label == "Pokaż pojazd na mapie" }
        assertTrue("lista przesiadek", az { c.onAllNodes(wiersze).fetchSemanticsNodes().isNotEmpty() }); czekaj(); val l = c.onAllNodes(wiersze).fetchSemanticsNodes(); val p = l[minOf(1, l.size - 1)].boundsInRoot.center; val j = s.jazda.k!!
        // samo dotknięcie: ten sam kurs, bez podglądu
        c.onRoot().performTouchInput { click(p) }; czekaj(); assertTrue("dotknięcie nie zmienia kursu", s.jazda.k?.run?.key == j.run?.key); assertFalse(widac())
        repeat(2) { nr -> c.onRoot().performTouchInput { down(p) }; czekaj(900); assertTrue("przytrzymanie ${nr + 1}: jest podgląd", widac())
            // palec może się ruszyć – także poza wiersz – i lista nie przewija się pod nim
            c.onRoot().performTouchInput { moveTo(p + Offset(0f, 60f)) }; czekaj(200); c.onRoot().performTouchInput { moveTo(p + Offset(30f, -220f)) }; czekaj(300); assertTrue("palec poza wierszem: nadal podgląd", widac()); assertEquals("lista stoi", l[0].boundsInRoot.top, c.onAllNodes(wiersze).fetchSemanticsNodes()[0].boundsInRoot.top, .5f)
            if (nr == 0) { zdj(nazwa); val g = c.onNode(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.PaneTitle, "Podgląd kursu")).fetchSemanticsNode().boundsInRoot; assertFalse("okienko nie leży pod palcem: $g $p", g.contains(p)); assertTrue("całe na ekranie: $g", g.top >= 0 && g.left >= 0) }
            c.onRoot().performTouchInput { up() }; czekaj(200); assertFalse("po puszczeniu znika", widac()) }
        assertTrue("kurs bez zmian", s.jazda.k?.run?.key == j.run?.key)
        // zwykłe przewinięcie listy nie otwiera podglądu; „Wybierz inny kurs” wraca do wyboru kursu
        c.onRoot().performTouchInput { down(p); moveBy(Offset(0f, -60f)); moveBy(Offset(0f, -60f)) }; czekaj(900); assertFalse("przewijanie", widac()); c.onRoot().performTouchInput { up() }; czekaj()
        c.onNodeWithContentDescription("Wybierz inny kurs").performClick(); czekaj(); assertNull(s.jazda.k) }

    @Test fun telefon() = proba("w390dp-h844dp-xhdpi", false, "jasny")
    @Test fun ciemny() = proba("w360dp-h640dp-xhdpi", true, "ciemny_maly")
    @Test fun tablet() = proba("w1280dp-h800dp-mdpi", true, "tablet")

    /** między odczytami położenia pojazd na mapce podglądu sunie: obraz zmienia się w wielu kolejnych klatkach po trochu, a nie raz */
    @Test fun plynnie() { RuntimeEnvironment.setQualifiers("w390dp-h844dp-mdpi"); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:1"; Feeds.RELAY = false
        od = java.time.LocalDate.now(ZoneId.of("Europe/Warsaw")).atTime(14, 20, 10).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); ZEGAR = { Clock(ms = { od }) }
        val app: Application = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().clear().putString("miasto", "gda").putBoolean("pytanoPow", true).commit(); s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false; assertTrue("miasto", az { s.miasto != null }); val m = s.miasto!!; val t = m.clock.nowM()
        s.podejrzyj(m.bo.around(StopSel("Brama Wyżynna", "gda"), t - 1, t + 60).first { it.r.n == "6" && it.run != null && it.k > 2 && it.run!!.t0 < t - 5 }.run!!); assertTrue(az { widac() }); czekaj(4000); val g = c.onNode(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription, listOf("Położenie pojazdu na mapie"))).fetchSemanticsNode().boundsInRoot
        val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); fun obraz(): IntArray { c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; return IntArray(g.width.toInt() * g.height.toInt()).also { bm.getPixels(it, 0, g.width.toInt(), g.left.toInt(), g.top.toInt(), g.width.toInt(), g.height.toInt()) } }
        var ost = obraz(); val zmiany = ArrayList<Int>(); od += 20000; repeat(260) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(32); Thread.sleep(3); val o = obraz(); zmiany += o.indices.count { o[it] != ost[it] }; ost = o }
        println("PLYNNIE " + zmiany.filter { it > 0 }); assertTrue("klatek z ruchem: $zmiany", zmiany.count { it > 0 } >= 15) }

    /** gdzie jest pojazd: na przystanku (do 60 m), między przystankami, według numeru przystanku od przewoźnika */
    @Test fun miejsce() { fun st(i: Int) = Stop("$i", "P$i", "", 54.35 + i * .005, 18.6, "gda", false)
        val l = (0..4).map(::st)
        val run = Run(Route("1", "1", "bus", "", false, emptyList(), emptyList(), emptyList(), emptyList(), null, null, null, null, null, false, null), Line("1", "1", "bus", "", 0, emptySet(), emptyList(), false, emptyList()), 0, 0, 0)
        fun t(la: Double, next: Int, si: Int? = null, at: Boolean = false, poj: Boolean = true) = Live.Track(run, DoubleArray(5), next, if (poj) Vehicle("1", "", "1", "", la, 18.6, null, 0, si = si, at = at) else null, la, 18.6, null, null, poj).miejsce(l)
        assertEquals(2 to false, t(54.3575, 2)); assertEquals(1 to true, t(54.3551, 2)); assertEquals(2 to true, t(54.3599, 2)); assertEquals(0 to true, t(54.35, 0, poj = false)); assertEquals(4 to true, t(54.37, 4)); assertEquals(3 to true, t(54.3575, 2, 3, true)) }
}

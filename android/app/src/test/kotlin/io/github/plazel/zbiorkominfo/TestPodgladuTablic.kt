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

/** Przytrzymanie odjazdu na każdej tablicy. Osobne klasy – przy -Pwatki sprawdzane równolegle. */
abstract class PodgladTablic {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private val zegar0 = ZEGAR; @org.junit.After fun przywroc() { ZEGAR = zegar0 }
    private lateinit var s: Stan; private var od = 0L
    private fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { od += 10; org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(50); Thread.sleep(8) } }
    private fun az(ms: Long = 30000, f: () -> Boolean): Boolean { val t0 = System.currentTimeMillis(); while (!f() && System.currentTimeMillis() - t0 < ms) czekaj(100); return f() }
    private fun zdj(n: String) { val kat = System.getProperty("zi.zrzuty") ?: return; czekaj(1500); val w = c.activity.window.decorView; val bm = android.graphics.Bitmap.createBitmap(w.width, w.height, android.graphics.Bitmap.Config.ARGB_8888); c.runOnUiThread { w.draw(android.graphics.Canvas(bm)) }; File(kat, "podglad_$n.png").outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    private fun widac() = c.onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.PaneTitle, "Podgląd kursu")).fetchSemanticsNodes().isNotEmpty()

    /** tablice odjazdów (Odjazdy, Home, strona przystanku, okienko przystanku na mapie): przytrzymanie – ten sam podgląd do puszczenia palca, bez okna przypomnienia; dotknięcie dalej otwiera kurs */
    protected fun tablice(o: String, ciemny: Boolean, nazwa: String) { RuntimeEnvironment.setQualifiers(o); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:8770"; Feeds.RELAY = false
        od = java.time.LocalDate.now(ZoneId.of("Europe/Warsaw")).atTime(14, 20, 10).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); ZEGAR = { Clock(ms = { od }) }
        val app: Application = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().clear().putString("miasto", "gda").putBoolean("pytanoPow", true).putString("przypomnienia", """[{"i":100,"m":"gda","r":"x","n":"2","h":"Oliwa","s":"Brama Wyżynna","p":"01","t":${od + 3600000},"t0":${od + 3600000},"w":5}]""").commit(); s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(ciemny) { Powloka(s) } }; c.mainClock.autoAdvance = false; assertTrue("miasto", az { s.miasto != null }); val m = s.miasto!!; val st = StopSel("Brama Wyżynna", "gda"); val gdy = m.ix.stops.values.first { it.name == "Brama Wyżynna" }.let { Polozenie(it.lat, it.lon, 10f, od) }
        val wiersze = SemanticsMatcher("odjazd") { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnLongClick) { null }?.label == "Pokaż pojazd na mapie" }
        val okno = SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.PaneTitle, "Podgląd kursu"); val ekran = c.onRoot().fetchSemanticsNode().boundsInRoot
        var wSrodku = 0 // ile razy brzeg ekranu nie przesuwał okienka
        for (gdzie in listOf("odjazdy", "home", "przystanek", "mapa")) { when (gdzie) { "odjazdy" -> { s.wybranyDoOdjazdow = st; s.nav.wybierz(Sekcja.ODJAZDY) }; "home" -> { s.okolica.dla("gda"); kotlinx.coroutines.runBlocking { s.okolica.ustaw(m, gdy) }; s.nav.wybierz(Sekcja.HOME) }; "przystanek" -> { s.nav.wybierz(Sekcja.ROZKLADY); s.nav.idz(Ekran.Przystanek(st)) }; else -> s.mapaPrzystanku(st) }
            czekaj(1500); assertTrue("$gdzie: lista", az { c.onAllNodes(wiersze).fetchSemanticsNodes().size > 2 }); czekaj(1500); val l = c.onAllNodes(wiersze).fetchSemanticsNodes().filter { it.boundsInRoot.height > 20 && it.boundsInRoot.bottom < ekran.bottom - 8 }; val sek = s.nav.sekcja; val ekr = s.nav.ekran
            for ((nr, w) in listOf(l.first(), l[l.size / 2], l.last()).withIndex()) { val p = w.boundsInRoot.center; val gora = w.boundsInRoot.top; val opis = w.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.Text) { null }.orEmpty().map { it.text }
                c.onRoot().performTouchInput { down(p) }; czekaj(900); assertTrue("$gdzie/$nr: podgląd", widac()); val g = c.onNode(okno).fetchSemanticsNode().boundsInRoot; val mg = 10 * c.density.density; val wr = w.boundsInRoot; val cel = wr.center.y.coerceIn(ekran.top + mg + g.height / 2, ekran.bottom - mg - g.height / 2); assertEquals("$gdzie/$nr: środek na środku wiersza $g $wr", cel, g.center.y, 2f); if (cel == wr.center.y) wSrodku++; assertEquals("$gdzie/$nr: w poziomie", wr.center.x.coerceIn(ekran.left + mg + g.width / 2, maxOf(ekran.left + mg + g.width / 2, ekran.right - mg - g.width / 2)), g.center.x, 14f); assertTrue("$gdzie/$nr: na ekranie $g $ekran", g.top >= 0 && g.left >= 0 && g.bottom <= ekran.bottom && g.right <= ekran.right)
                // kurs spod palca, a nie z sąsiedniego wiersza
                val r = s.podglad!!.run; assertTrue("$gdzie/$nr: ten kurs ${r.r.n} $opis", r.r.n in opis && m.tt.name(r.d, r.ps.last()).let { h -> opis.any { it == h || it.startsWith(h) || h.startsWith(it) } })
                c.onRoot().performTouchInput { moveTo(p + Offset(20f, 90f)) }; czekaj(200); c.onRoot().performTouchInput { moveTo(p + Offset(-20f, -120f)) }; czekaj(200); assertTrue("$gdzie/$nr: po ruchu", widac()); assertEquals("$gdzie/$nr: lista stoi", gora, c.onAllNodes(wiersze).fetchSemanticsNodes().minOf { Math.abs(it.boundsInRoot.top - gora) } + gora, .5f)
                zdj("${nazwa}_${gdzie}_$nr"); c.onRoot().performTouchInput { up() }; czekaj(300); assertFalse("$gdzie/$nr: znika", widac()); assertNull("$gdzie: bez przypomnienia", s.przypomnij); assertEquals("$gdzie: ten sam ekran", sek to ekr, s.nav.sekcja to s.nav.ekran) }
            c.onRoot().performTouchInput { click(l.first().boundsInRoot.center) }; czekaj(600); assertTrue("$gdzie: dotknięcie otwiera kurs: ${s.nav.sekcja} ${s.nav.ekran} ${s.nav.okno} ${s.podglad}", s.nav.ekran is Ekran.Kurs); assertFalse(widac())
            czekaj(900); if (gdzie != "mapa") { assertTrue("$gdzie: panel kursu", c.onAllNodesWithContentDescription("Otwórz w mSIP").fetchSemanticsNodes().isNotEmpty()); assertEquals("$gdzie: dzwonek", PRZYPOMNIENIA_ODJAZDU, c.onAllNodesWithContentDescription("Przypomnij o odjeździe").fetchSemanticsNodes().isNotEmpty()) } }
        assertTrue("dokładnie na wierszu: $wSrodku", wSrodku > 0)
        if (!PRZYPOMNIENIA_ODJAZDU) { // zapisane w poprzedniej wersji znikają po aktualizacji
            assertEquals(1, s.przypomnienia.l.size); s.przypomnienia.przywroc(); assertTrue(s.przypomnienia.l.isEmpty()); assertEquals("[]", app.getSharedPreferences("zi", 0).getString("przypomnienia", null)) }
        s.nav.ustawienia(Dzial.POWIADOMIENIA); czekaj(900); assertTrue(c.onAllNodesWithText("Dźwięki i wibracje").fetchSemanticsNodes().isNotEmpty()); assertEquals(PRZYPOMNIENIA_ODJAZDU, c.onAllNodesWithText("Przypomnienie: ile minut przed odjazdem").fetchSemanticsNodes().isNotEmpty()); zdj("${nazwa}_ustawienia") }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPodgladuTablicTelefon : PodgladTablic() { @Test fun tablice() = tablice("w390dp-h844dp-xhdpi", false, "tab") }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPodgladuTablicMaly : PodgladTablic() { @Test fun tablice() = tablice("w360dp-h640dp-xhdpi", true, "tabmaly") }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPodgladuTablicTablet : PodgladTablic() { @Test fun tablice() = tablice("w1280dp-h800dp-mdpi", false, "tabtablet") }

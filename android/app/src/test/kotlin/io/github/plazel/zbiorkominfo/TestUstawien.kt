package io.github.plazel.zbiorkominfo

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.plazel.zbiorkominfo.core.*
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Ustawienia: podział na działy, „Dla nerdów” z wyszarzonymi opcjami, układ szeroki. Serwery: t/android/konta.mjs i python3 -m http.server 8765; -Pzrzuty=KATALOG [-Pokno=w1280dp-h800dp-mdpi]. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestUstawien {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()

    @Test fun dzialy() { sprawdz("w390dp-h844dp-xhdpi", false) }
    @Test fun szeroko() { sprawdz("w1280dp-h800dp-mdpi", true) }

    private fun sprawdz(okno: String, szeroki: Boolean) {
        System.getProperty("zi.zrzuty") ?: return; RuntimeEnvironment.setQualifiers(okno); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val s = Stan(app, Baza(File(System.getProperty("zi.dane")?.ifEmpty { null } ?: "/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) })
        c.setContent { Styl(false) { Powloka(s) } }; c.mainClock.autoAdvance = false
        fun czekaj(ms: Long = 700) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(100); Thread.sleep(20) } }
        fun az(n: String, w: () -> Boolean) { val t0 = System.currentTimeMillis(); while (!w()) { if (System.currentTimeMillis() - t0 > 30000) error(n); czekaj(100) } }
        fun wstecz() { c.activity.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; czekaj() }
        fun wiersz(t: String) = c.onNode(hasText(t) and hasClickAction())
        fun ile(t: String) = c.onAllNodes(hasText(t) and hasClickAction()).fetchSemanticsNodes().size
        az("miasto") { s.miasto != null }; s.nav.ustawienia(); czekaj(); assertEquals("bez konta działu nie ma", 0, ile("Dla nerdów"))
        val q = proba(); s.zakres.launch { s.konta.zaloguj(q("login"), q("tymczasowe")) }; az("konto") { s.konta.konto != null }; s.konta.okno = false; s.nav.ustawienia(); czekaj()
        // podstrony wracają do swojego działu
        if (szeroki) { wiersz("Wygląd").performClick(); czekaj(); wiersz("Pasek z sekcjami").performClick(); czekaj(); assertEquals(Ekran.Ustawienia(Dzial.PASEK), s.nav.okno); assertEquals("lista działów i podstrona mają przycisk cofania", 2, c.onAllNodesWithContentDescription("Wstecz").fetchSemanticsNodes().size); wstecz(); assertEquals(Ekran.Ustawienia(Dzial.WYGLAD), s.nav.okno); wstecz(); assertEquals(null, s.nav.okno); s.nav.ustawienia(); czekaj() }
        s.nav.ustawienia(Dzial.MAPA); czekaj(); assertTrue(!s.opoznieniaMin); c.onNodeWithContentDescription("Pokazuj opóźnienie, wyłączone").performClick(); czekaj(); assertTrue("opóźnienia", s.opoznieniaMin); c.onNodeWithContentDescription("Pokazuj opóźnienie, włączone").assertIsEnabled(); s.nav.ustawienia(); czekaj()
        assertTrue(!s.nerdy); wiersz("Dla nerdów").performClick(); czekaj(); val opcje = listOf("Numer brygady przy numerze linii", "Autozapis tablic kierunkowych"); fun p(t: String, on: Boolean) = c.onNodeWithContentDescription(t + if (on) ", włączone" else ", wyłączone")
        opcje.forEach { p(it, false).assertIsNotEnabled().performClick() }; czekaj(); assertTrue("wyszarzone nie działają", !s.brygadyZ && !s.tablicaAuto)
        p("Dla nerdów", false).performClick(); czekaj(); assertTrue(s.nerdy); opcje.forEach { p(it, false).assertIsEnabled().performClick(); czekaj(300) }; assertTrue(s.brygady && s.tablicaAuto)
        p("Dla nerdów", true).performClick(); czekaj(); assertTrue("wybór zostaje, ale nie działa", s.brygadyZ && !s.brygady); opcje.forEach { p(it, true).assertIsNotEnabled() }; println("  ok ustawienia $okno")
    }
}

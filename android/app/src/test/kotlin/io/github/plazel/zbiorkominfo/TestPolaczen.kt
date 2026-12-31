package io.github.plazel.zbiorkominfo

import android.Manifest
import android.location.Location
import android.location.LocationManager
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.plazel.zbiorkominfo.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId

/** Połączenia: początek z położenia telefonu, skasowany punkt kasuje wyniki i trasę, cofnięcie z wyników i z mapy wraca do wyboru punktów. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TestPolaczen {
    @get:Rule val c = createAndroidComposeRule<ComponentActivity>()
    private val zegar0 = ZEGAR; @org.junit.After fun przywroc() { ZEGAR = zegar0 }

    @Test fun polaczenia() {
        val kat = System.getProperty("zi.zrzuty") ?: return; val okno = System.getProperty("zi.okno")?.ifEmpty { null } ?: "w390dp-h844dp-xhdpi"; RuntimeEnvironment.setQualifiers(okno); BEZ_MAPY = true; Slowa.telefon = "pl"; ADRES_KAFELKOW = "http://127.0.0.1:9"; Feeds.RELAY = false
        val od = java.time.LocalDate.now(ZoneId.of("Europe/Warsaw")).atTime(14, 20, 10).atZone(ZoneId.of("Europe/Warsaw")).toInstant().toEpochMilli(); ZEGAR = { Clock(ms = { od }) }
        val app = RuntimeEnvironment.getApplication()!!; app.getSharedPreferences("zi", 0).edit().putString("miasto", "gda").commit(); val lm = app.getSystemService(LocationManager::class.java)!!; val sl = shadowOf(lm)
        fun tu(la: Double, lo: Double, d: Float = 20f) = sl.simulateLocation(Location(LocationManager.GPS_PROVIDER).apply { latitude = la; longitude = lo; accuracy = d; time = System.currentTimeMillis(); elapsedRealtimeNanos = System.nanoTime() })
        val s = Stan(app, Baza(File("/tmp/zi-dane"), "http://localhost:8765/data/"), konta0 = { kontaTestowe(it) }); s.miastoAuto = InneMiasto.NIE
        c.setContent { Styl(System.getProperty("zi.motyw") == "ciemny") { Powloka(s) } }; c.mainClock.autoAdvance = false; val p = s.pol
        fun czekaj(ms: Long = 500) { val k = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < k) { org.robolectric.shadows.ShadowLooper.idleMainLooper(); c.mainClock.advanceTimeBy(50); Thread.sleep(10) } }
        fun az(co: String, ms: Long = 40000, f: () -> Boolean) { val k = System.currentTimeMillis() + ms; while (!f()) { assertTrue("za długo: $co", System.currentTimeMillis() < k); czekaj(60) } }
        fun zrzut(n: String) { czekaj(700); c.onRoot().captureRoboImage(File(kat, "pol_${okno.take(6)}_$n.png").path) }
        fun wstecz() { c.activity.runOnUiThread { c.activity.onBackPressedDispatcher.onBackPressed() }; czekaj(600) }
        fun sekcja(x: Sekcja) { s.nav.wybierz(x); czekaj(700) }
        fun wyczysc(i: Int) { val l = c.onAllNodesWithContentDescription("Wyczyść"); l[if (i == 0) 0 else l.fetchSemanticsNodes().size - 1].performClick(); czekaj(500) }
        val telefon = okno.startsWith("w3")
        az("miasto") { s.miasto != null }; czekaj(); val m = s.miasto!!; val dom = m.miejscePrzystanku("Brama Wyżynna"); val cel = m.miejscePrzystanku("Oliwa")

        // bez zgody na położenie: puste pole, bez pytania i bez kółka
        sekcja(Sekcja.POLACZENIA); czekaj(600); assertNull(p.a); assertFalse(p.czeka); c.onNode(hasContentDescription("Moje położenie")).assertExists(); sekcja(Sekcja.HOME)
        // ze zgodą: kółko w polu, potem „Moje położenie”
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION); sl.setProviderEnabled(LocationManager.GPS_PROVIDER, true); sl.setLocationEnabled(true)
        sekcja(Sekcja.POLACZENIA); assertTrue("czeka na położenie", p.czeka); zrzut("czeka"); tu(dom.lat, dom.lon); az("położenie") { p.a != null }; assertEquals("Moje położenie", p.a!!.label); assertEquals("Moje położenie", p.ta.text); assertEquals(dom.lat, p.a!!.lat, 1e-6); assertNull(p.b); zrzut("polozenie")
        czekaj(4200); tu(dom.lat + .002, dom.lon); az("położenie poprawione") { p.a!!.lat > dom.lat + .001 }; assertSame(p.moje, p.a); println("  ok początek z położenia")

        // wyniki; cofnięcie – do wyboru punktów, dopiero następne do poprzedniej sekcji
        p.miejsce(1, cel); s.szukajPolaczen(m); az("wyniki") { p.wynik?.journeys?.isNotEmpty() == true }; czekaj(900); zrzut("wyniki"); assertTrue(p.on >= 0); if (telefon) { p.panel.ustaw(0); czekaj(500); zrzut("mapa") }
        wstecz(); assertEquals(Sekcja.POLACZENIA, s.nav.sekcja); assertNull("bez wyników", p.wynik); assertEquals("punkt A zostaje", "Moje położenie", p.a?.label); assertEquals("punkt B zostaje", "Oliwa", p.b?.label); assertEquals(1, p.panel.stopien); c.onAllNodes(hasText("Wyszukaj połączenie") and hasClickAction()).onLast().assertIsDisplayed(); zrzut("poCofnieciu")
        if (telefon) { p.panel.ustaw(0); czekaj(500); wstecz(); assertEquals("z samej mapy – formularz", Sekcja.POLACZENIA, s.nav.sekcja); assertEquals(1, p.panel.stopien) }
        wstecz(); assertEquals(Sekcja.HOME, s.nav.sekcja); println("  ok cofanie")
        // kurs z wyników na mapie: cofnięcie wraca do wyników
        sekcja(Sekcja.POLACZENIA); s.szukajPolaczen(m); az("wyniki") { p.wynik?.journeys?.isNotEmpty() == true }; s.nav.idzW(Sekcja.MAPA, Ekran.Kurs(p.wynik!!.journeys[p.on].rides[0].run, null)); czekaj(700); wstecz(); assertEquals(Sekcja.POLACZENIA, s.nav.sekcja); assertNotNull("wyniki zostają", p.wynik); println("  ok kurs i powrót")

        if (telefon) przewinDo(c, hasContentDescription("Wyczyść"), ::czekaj)
        // skasowany punkt: znikają wyniki i trasa (jej źródłem jest wybrany wynik), drugi punkt zostaje
        wyczysc(1); assertNull(p.b); assertNull(p.wynik); assertEquals(-1, p.on); assertNotNull(p.a); wyczysc(0); assertNull(p.a); assertEquals("", p.ta.text); czekaj(1500); assertNull("skasowane położenie nie wraca samo", p.a); zrzut("puste")
        // skasowanie w trakcie wyszukiwania: spóźniony wynik nie wraca
        p.miejsce(0, dom); p.miejsce(1, cel); czekaj(200); s.szukajPolaczen(m); assertTrue(p.trwa); p.tekst(0, androidx.compose.ui.text.input.TextFieldValue("Bram")); czekaj(2500); assertNull(p.wynik); assertFalse(p.trwa); assertNull(p.a); assertEquals("Bram", p.ta.text); println("  ok kasowanie punktów")

        // wybrany ręcznie początek zostaje; po skasowaniu i ponownym wejściu – znów położenie
        p.miejsce(0, dom); sekcja(Sekcja.HOME); sekcja(Sekcja.POLACZENIA); tu(dom.lat + .003, dom.lon); czekaj(600); assertEquals("Brama Wyżynna", p.a?.label); p.miejsce(0, null); p.miejsce(1, null); sekcja(Sekcja.HOME); sekcja(Sekcja.POLACZENIA); tu(dom.lat, dom.lon); az("znów położenie") { p.a?.label == "Moje położenie" }
        // zamiana: położenie jest celem, więc początek się nie wypełnia
        c.onNode(hasContentDescription("Zamień miejscami")).performClick(); czekaj(300); assertNull(p.a); assertSame(p.moje, p.b); sekcja(Sekcja.HOME); sekcja(Sekcja.POLACZENIA); czekaj(500); assertNull(p.a); assertFalse(p.czeka)
        // daleko od miasta – puste pole
        p.miejsce(1, null); sekcja(Sekcja.HOME); Thread.sleep(50); tu(50.06, 19.94); sekcja(Sekcja.POLACZENIA); tu(50.0614, 19.9366); czekaj(1500); assertNull("inne miasto", p.a); assertFalse(p.czeka); println("  ok ponowne wejście, zamiana, inne miasto")
    }
}
